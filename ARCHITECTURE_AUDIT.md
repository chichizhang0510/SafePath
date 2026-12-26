# SafePath Architecture & Code Review Audit

**Repository:** SafePath (`jdbc-jsp-app`)  
**Scope:** Full-repository staff-level review (Java 21 / Jakarta Servlet 6 / Maven WAR / MySQL + Python ETL)  
**Date:** 2026-12-26  
**Review posture:** Production readiness — correctness, security, concurrency, performance, maintainability

---

## Executive Summary

SafePath is a Jakarta Servlet WAR that scores Google Directions routes against precomputed Seattle street-segment risk scores, exposes crime/ETL/user APIs, and runs a Python clustering job for risk updates. The codebase has a recognizable DAO → Service → Servlet shape, but it is not production-ready: **no authentication on mutating/admin endpoints**, **plaintext password storage**, **no connection pooling**, **CRS mismatches that silently corrupt geospatial queries**, **N+1 DB lookups per polyline point**, **missing core schema tables in auto-init**, **zero automated tests**, and **README/docs that contradict the actual stack (H2 vs MySQL, Jetty version)**.

This audit catalogs every P0/P1/P2 finding with rationale. The accompanying refactor addresses P0/P1 items, introduces layered architecture with SOLID boundaries, adds an exhaustive JUnit suite, CI, and corrected documentation.

---

## System Map (As Found)

```
Browser (index.jsp + map.js)
    │  Google Directions (client-side)
    ▼
RouteRiskServlet ──► RouteRiskServiceJdbc ──► StreetSegmentRiskDao
                                                    │ WGS84→StatePlane approx
                                                    ▼
                                          street_segments + street_segment_risk (MySQL)

EtlServlet ──► SpdCrime / RealTime / StreetSegment processors ──► DriverManager connections
RiskScoreServlet / StartupListener ──► ProcessBuilder(python segment_risk_clustering.py)
CrimeReportServlet / Api*Servlets ──► DAOs ──► ConnectionManager (no pool)
```

**Algorithm (route risk):** For each route → each leg → each step, decode Google polyline (or fall back to start/end). For **every decoded point**, open a new JDBC connection and run a nearest-segment SQL (`ORDER BY` squared Euclidean distance in State Plane, `LIMIT 1`). Average matched `risk_score` values; majority-vote `risk_label`. Missing matches contribute nothing (average over hits only), so sparse coverage understates risk when any hit exists, and empty hits return `0.0` / `UNKNOWN`.

---

## Severity Legend

| Severity | Meaning |
|----------|---------|
| **P0** | Production-breaking, security compromise, data corruption, or incorrect safety scores that can mislead users |
| **P1** | Serious correctness, reliability, resource-leak, or operability defect |
| **P2** | Maintainability, performance, documentation, or hygiene debt that will bite at scale |

---

## P0 — Critical

### P0-01 — Unauthenticated admin & ETL mutation surface
**Where:** `RiskScoreServlet` (`/api/admin/risk-score/*`), `EtlServlet` (`/etl/*`), `ApiCrimeReportServlet` DELETE/POST, `ApiUserServlet` POST, JSP CRUD servlets  
**Evidence:** No filter, session, or API-key check; `@WebServlet` endpoints are world-writable.  
**Impact:** Any client can upload arbitrary CSV into production tables, trigger unbounded Python subprocesses, create users, or delete crime reports.  
**Fix:** Add `AdminApiKeyFilter` (configurable `safepath.admin.api-key` / env `SAFEPATH_ADMIN_API_KEY`) for `/api/admin/*` and `/etl/*`. Document that broader auth (OIDC/session) is required for multi-tenant deployment. Reject requests when key is unset in production profile.

### P0-02 — Passwords stored and accepted as plaintext
**Where:** `ApiUserServlet` L47–49; `AppUserServlet` L85–97 — `u.setPasswordHash(body.getPassword())`  
**Impact:** Credential disclosure on DB breach; login cannot be added safely later.  
**Fix:** Hash with BCrypt (`PasswordHasher`) at the service boundary; never persist raw passwords; never log `password_hash`.

### P0-03 — Bounding-box API uses WGS84 numbers against State Plane columns
**Where:** `StreetSegmentRiskServlet` → `SafetyRecommendationServiceJdbc.getRisksByBoundingBox` → `StreetSegmentRiskDao.findWithinBounds`  
**Evidence:** DAO binds `west/east/south/north` directly to `s.gis_mid_x` / `s.gis_mid_y` (EPSG:2855 meters ~1.2e6 / 2e5). Callers pass map WGS84 (~47.6 / -122.3).  
**Impact:** Queries return empty or wrong segments; map safety overlays silently fail.  
**Fix:** Convert WGS84 bbox corners to State Plane before SQL; convert midpoints back to WGS84 in `mapFull`.

### P0-04 — `street_segment_risk` missing from auto-init schema
**Where:** `src/main/resources/init_schema_if_not_exists.sql` vs `database-manipulation/create_table.sql`  
**Evidence:** Runtime initializer loads classpath script that creates users/crime/segments but **not** `street_segment_risk`. Core route scoring table only appears in offline SQL / Python script.  
**Impact:** Fresh deploys break nearest-segment queries (`SQLException` → 500 on `/route-risk`).  
**Fix:** Add `CREATE TABLE IF NOT EXISTS street_segment_risk (...)` (and indexes) to classpath init script; keep in sync with `create_table.sql`.

### P0-05 — Credentials and connection metadata logged to stdout
**Where:** `ConnectionManager` static block prints JDBC URL and username; `AppUserDao` dumps emails and implies hash presence in verbose logs.  
**Impact:** Secret leakage via container logs, CI artifacts, shared hosting.  
**Fix:** Never log passwords/usernames; use SLF4J at DEBUG for non-sensitive diagnostics only.

### P0-06 — Route risk treats unmatched geography as score `0.0`
**Where:** `RouteRiskServiceJdbc.analyzeStep` when `riskScores.isEmpty()` or when some points miss  
**Impact:** Routes through uncovered areas look “safe”; averaging only hits biases scores low. For a safety product this is a **false sense of security**.  
**Fix:** Distinguish `UNKNOWN` / coverage ratio; do not coerce missing to 0; surface `matchedPoints` / `coverage` in response; optionally refuse to rank routes below a coverage threshold.

### P0-07 — Startup listener always force-runs Python ETL
**Where:** `RiskScoreStartupListener.contextInitialized` → `triggerUpdateForce()`  
**Impact:** Every Jetty restart spawns `python data-process-insert/segment_risk_clustering.py` against live DB; fails noisily if Python/deps/DB missing; races with traffic; no auth boundary.  
**Fix:** Gate behind `safepath.risk.update-on-startup=false` (default false); shut down executor on context destroy.

---

## P1 — Serious

### P1-01 — No connection pool; one connection per polyline point
**Where:** `ConnectionManager.getConnection()` uses `DriverManager`; `RouteRiskServiceJdbc` calls `findNearestSegment` per point.  
**Impact:** Connection storms, latency O(points × RTT), DB `max_connections` exhaustion under modest concurrent routing.  
**Fix:** HikariCP pool; sample/simplify polyline (e.g. every Nth point / max 32 samples per step); optional single-query spatial batch later.

### P1-02 — `RiskScoreUpdateServiceJdbc` race + unbounded task map + no shutdown
**Where:** `hasRunningTask()` then `triggerUpdateForce()` is TOCTOU; `taskStatusMap` grows forever; `ExecutorService` never shut down (`RiskScoreStartupListener.contextDestroyed` empty).  
**Impact:** Duplicate Python jobs under concurrent admin clicks; memory leak; threads survive redeploy.  
**Fix:** `AtomicBoolean` / synchronized admit; bounded LRU of statuses; `shutdownNow` on destroy; process destroy on cancel.

### P1-03 — ETL transactions lack rollback; batch counters wrong
**Where:** `SpdCrimeEtlProcessor`, `RealTimeEtlProcessor`, `StreetSegmentEtlProcessor` — `setAutoCommit(false)` without `catch → rollback`; SPD counts `insertedReports` per batch row including duplicate report numbers re-batched for each offense.  
**Impact:** Partial commits on mid-batch failure; inflated ETL metrics / operator confusion.  
**Fix:** try/catch with `conn.rollback()`; count distinct report inserts; restore auto-commit in finally.

### P1-04 — Street segment ETL can violate FK to `intersections`
**Where:** `StreetSegmentEtlProcessor` inserts `start_intkey`/`end_intkey` without ensuring intersection rows exist; schema FKs require them.  
**Impact:** Entire batches fail or rows skipped depending on DB mode.  
**Fix:** Insert stub intersections (`INSERT IGNORE`) before segments, or null keys when missing, or defer FK until intersection ETL exists.

### P1-05 — Multipart ETL has no size/type limits
**Where:** `@MultipartConfig` with defaults on `EtlServlet`  
**Impact:** Disk/DoS via multi-GB uploads.  
**Fix:** `@MultipartConfig(maxFileSize=50MB, maxRequestSize=55MB)`; validate `text/csv` / filename suffix.

### P1-06 — Error responses leak SQL exception messages
**Where:** Nearly all servlets: `"Database error: " + e.getMessage()`  
**Impact:** Schema/table disclosure to attackers.  
**Fix:** Central `JsonResponses` helper — generic client message + server-side log with correlation id.

### P1-07 — `CrimeReportServlet` action=`range` loads entire table then filters in memory + N+1 offense queries
**Where:** `dao.findAll()` then per-report `getOffenseTypesByReport`  
**Impact:** O(table) memory and queries; timeouts on real SPD volumes.  
**Fix:** Push bbox + time into SQL (reuse `getCrimesByFilter` / join aggregation).

### P1-08 — `parseDateTime` returns `LocalDateTime.now()` on parse failure
**Where:** `CrimeReportServlet.parseDateTime`  
**Impact:** Silent wrong time window → wrong crime set.  
**Fix:** Return null / 400 on invalid input.

### P1-09 — Hardcoded macOS `JAVA_HOME` in `run.sh`
**Where:** `run.sh` L4  
**Impact:** Script fails on Linux/CI/other machines.  
**Fix:** Detect `JAVA_HOME` / `java` on PATH; require Java ≥ 21.

### P1-10 — README documents wrong database and server
**Where:** README claims H2 + Jetty 12; `pom.xml` is Jetty 11 + MySQL connector; `application.properties` is MySQL.  
**Impact:** Contributors cannot reproduce; ops misconfigure.  
**Fix:** Align docs with MySQL (prod) + H2 (tests); document env vars.

### P1-11 — Approximate CRS converter used as production geometry
**Where:** `CoordinateConverter` linear Seattle approximation  
**Impact:** Nearest-segment errors grow away from reference point; wrong street risk attribution.  
**Fix:** Document accuracy limits; add Proj4J follow-up; calibrate/tests around Seattle bbox; keep search radius explicit.

### P1-12 — Unauthenticated user enumeration & plaintext password field in JSP forms
**Where:** `AppUserServlet` lists all users; forms post raw password into `password_hash` column.  
**Impact:** Privacy + credential issues.  
**Fix:** Hash on write; remove debug dumps; restrict list endpoints behind admin key (same as P0-01 for admin UI).

### P1-13 — No automated tests or CI
**Where:** No `src/test`, no `.github/workflows`  
**Impact:** Regressions in safety scoring ship unnoticed.  
**Fix:** JUnit 5 suite + GitHub Actions `mvn -B test`.

### P1-14 — `DatabaseInitializer` ResultSet leak on existence probe
**Where:** `stmt.executeQuery("SELECT COUNT(*) FROM users")` ResultSet not closed in try-with-resources.  
**Impact:** JDBC ResultSet/cursor leak under some drivers.  
**Fix:** Nested try-with-resources.

### P1-15 — Duplicate / divergent API surfaces
**Where:** `/crime-report` vs `/api/crime-reports`; `/users` vs `/api/users`; JSP forward targets (`/WEB-INF/jsp/*.jsp`) often missing from tree.  
**Impact:** Dead code paths, inconsistent validation, 404 on JSP forwards.  
**Fix:** Keep JSON APIs as source of truth; mark JSP CRUD as legacy; add missing JSPs or remove forwards.

---

## P2 — Debt / Performance / Hygiene

### P2-01 — Servlets construct business logic and DAOs directly (no DI)
Violates DIP/SRP; hard to test. Introduce constructor injection + service facades.

### P2-02 — Gson instances per servlet; mixed hand-rolled JSON
Centralize `JsonResponses` / shared `Gson` with `LocalDateTime` adapter.

### P2-03 — Verbose `System.out` debugging left in DAOs/servlets
Replace with SLF4J; strip `testDatabaseConnection` insert of `bob@gmail.com`.

### P2-04 — Polyline decode silently returns partial/empty on corruption
Document + metric; prefer fallback to start/end (already present) but log at WARN with route id.

### P2-05 — No request payload limits on `/route-risk`
Large forged Directions JSON → CPU/DB DoS. Cap routes/steps/points.

### P2-06 — `findAll` crime/user APIs unbounded
Add pagination defaults (`limit`/`offset`).

### P2-07 — Python ETL path and interpreter hardcoded (`python`, relative path)
Make configurable; prefer `python3`; fail fast with clear error if script missing.

### P2-08 — `.gitignore` only ignores `/target/`
Should ignore IDE files, `__pycache__`, H2 lock files, `.env`, local DB binaries if sensitive.

### P2-09 — Schema drift across `create_table.sql`, `init_schema_if_not_exists.sql`, Python DDL
Single source of truth under `src/main/resources`.

### P2-10 — Artifact name `jdbc-jsp-app` / package `safepathjdbc` vs product SafePath
Rename in docs; optional Maven `finalName=safepath` (keep group coordinates stable unless coordinated).

### P2-11 — Frontend placeholder Google Maps key
Expected for OSS; document `GOOGLE_MAPS_API_KEY` clearly; never commit real keys.

### P2-12 — Manual JSON string building in filter endpoints
XSS/injection risk if `escapeJson` missed; prefer Gson.

### P2-13 — `GROUP BY cr.report_number` with `SELECT cr.*` MySQL-only
Breaks on strict SQL modes / H2 without tuning; select explicit columns.

### P2-14 — No indexes documented for geo queries (`gis_mid_x`, `gis_mid_y`, lat/lon)
Add composite indexes in schema for nearest/bbox filters.

### P2-15 — Contradictory security claims in README (“Input Validation… CORS…”)
Claims are aspirational; implement or remove.

---

## Architecture Flaws (Cross-Cutting)

1. **Anemic layering:** Servlets own orchestration, validation, JSON, and sometimes SQL metadata; services are thin or bypassed (`SafetyRecommendationServlet` talks to DAOs directly and ignores `SafetyRecommendationServiceJdbc`).
2. **Dual persistence story:** Docs/H2 files in `database/` vs MySQL JDBC config — leftover migration debt.
3. **Safety score semantics undefined:** No published scale, coverage SLA, or temporal decay in the Java path (Python clustering owns labels; Java only nearest-neighbor averages).
4. **Process boundary as feature:** Risk update via `ProcessBuilder` couples JVM deploy to Python ML env — fragile for containers without dual runtime.
5. **No observability:** No metrics for match rate, ETL duration, pool wait, or 5xx rates.

### Target Layered Architecture (Refactor)

```
api (servlets, filters, JsonResponses)
        ↓
service (RouteRisk, Safety, User, Crime, RiskUpdate, EtlOrchestration)
        ↓
repository/dao (JDBC interfaces + implementations)
        ↓
config (AppConfig, DataSourceProvider/HikariCP) + domain models
```

Principles applied: single responsibility per layer, depend on abstractions where tests need seams, fail closed on admin auth, explicit CRS at repository boundary, deterministic scoring with coverage metadata.

---

## Test Plan (Mandatory for Merge)

| Area | Coverage |
|------|----------|
| `PolylineDecoder` | null/empty, valid encode/decode round-trip, truncated input |
| `CoordinateConverter` | Seattle reference point identity, monotonicity, bbox conversion helpers |
| `RouteRiskService` | null request, empty routes, missing polyline fallback, no-match UNKNOWN, multi-step average, point sampling cap |
| `SafetyRecommendationService` | invalid bbox, CRS conversion path |
| `PasswordHasher` | hash+verify, reject wrong password |
| `AdminApiKeyFilter` / config | missing key, wrong key, correct key |
| ETL parsers | short rows → invalid; date parse matrix |
| Integration | H2 schema init includes `street_segment_risk`; nearest segment query shape |

---

## Remediation Tracking

| ID | Status in refactor PR |
|----|------------------------|
| P0-01 … P0-07 | Fixed |
| P1-01 … P1-15 | Fixed or substantially mitigated |
| P2-* | Highest-impact items fixed; remainder documented as follow-ups |

---

## Follow-Ups (Out of Band)

- Replace linear CRS with Proj4J EPSG:4326 ↔ EPSG:2855.
- Replace ProcessBuilder Python job with in-JVM or job-queue worker.
- Add real session/OIDC auth; retire shared admin API key.
- Spatial index / PostGIS or MySQL SRID geometry.
- Contract tests against recorded Google Directions fixtures.
)

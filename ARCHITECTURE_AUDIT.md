# SafePath Architecture Audit (Staff-Level)

**Repository:** `chichizhang0510/SafePath`  
**Stack:** Java 21 · Jakarta Servlet 6 · Maven WAR · Jetty · MySQL JDBC · Gson · OpenCSV  
**Audit scope:** Full Java backend, Maven build, schema/bootstrap, routing & risk scoring, ETL, concurrency, API/UI contracts, security, maintainability  
**Audit date:** 2026-12-26

---

## Executive summary

SafePath is a solid CS5200-era prototype that already separates DAOs, services, DTOs, and servlets for the core route-risk path. It is **not production-ready**: plaintext passwords, no auth on mutating/admin endpoints, no connection pool, N+1 nearest-segment queries, divergent schema bootstrap (missing `street_segment_risk`), split `RiskScoreUpdateService` instances, ETL without rollback, zero automated tests, and no CI.

This refactor addresses infrastructure, layering, correctness, security hardening within a servlet app, testability, and documentation—without rewriting the frontend or abandoning the existing URL contracts.

---

## Severity legend

| Level | Meaning |
|-------|---------|
| **Critical** | Exploitable or data-destroying in a reachable deployment |
| **High** | Incorrect core product behavior, severe scalability/ops risk |
| **Medium** | Maintainability, contract, or reliability issues |
| **Low** | Polish, docs drift, tech debt |

---

## Findings

### Critical

| ID | Finding | Location | Impact |
|----|---------|----------|--------|
| C1 | Passwords stored as plaintext in `password_hash` | `ApiUserServlet`, `AppUserServlet`, `AppUserDao` | Credential compromise of every user |
| C2 | No authentication/authorization on mutators & admin | All servlets; especially `/etl/*`, `/api/admin/risk-score/*`, user/crime DELETE | Anyone can overwrite data, run ETL, spawn Python jobs |
| C3 | Runtime schema init omits `street_segment_risk` | `src/main/resources/init_schema_if_not_exists.sql` vs `create_table.sql` | Fresh installs break route-risk (core feature) |
| C4 | Unauthenticated unbounded multipart ETL | `EtlServlet` `@MultipartConfig` with no size limits | Disk/DoS + arbitrary CSV into DB |
| C5 | Startup vs admin risk services are separate instances | `RiskScoreStartupListener` vs `RiskScoreServlet` | Invisible tasks, overlapping Python processes, leaked executors |

### High

| ID | Finding | Location | Impact |
|----|---------|----------|--------|
| H1 | N+1 DB round-trips per polyline point | `RouteRiskServiceJdbc` → `findNearestSegment` | Route scoring latency explodes with route length |
| H2 | Approximate CRS + ambiguous units (feet vs meters) | `CoordinateConverter`, `searchRadius = 5000` | Wrong nearest segment / risk scores |
| H3 | State Plane midpoints exposed as lat/lon in DTO map | `StreetSegmentRiskDao.mapFull` | Map overlays plot incorrect positions |
| H4 | ETL commits mid-batch; no rollback on failure | `*EtlProcessor` | Partial loads, inconsistent DB |
| H5 | `DriverManager` per call; no pool; creds in properties | `ConnectionManager` | Connection storms under load; secrets in repo |
| H6 | Process stdout not closed; executor never shut down | `RiskScoreUpdateServiceJdbc` | Resource leaks |
| H7 | SQL/exception messages returned to clients | Most servlets | Schema/fingerprint disclosure |
| H8 | Crime filter JSON mismatches frontend | `CrimeReportServlet` vs `crime.js` | Broken crime cards/types in UI |

### Medium

| ID | Finding | Location |
|----|---------|----------|
| M1 | Dual JSP CRUD + REST APIs with duplicated mapping | `AppUserServlet` / `ApiUserServlet`, etc. |
| M2 | `action=range` loads entire table then filters in Java | `CrimeReportServlet` |
| M3 | `GROUP BY cr.report_number` with `SELECT cr.*` fails under `ONLY_FULL_GROUP_BY` | `CrimeReportDao.getCrimesByFilter` |
| M4 | Weak validation (email, lat/lon bounds, bbox NPEs) | API servlets |
| M5 | Incomplete fallback DDL in `DatabaseInitializer` | Missing street/risk tables |
| M6 | Debug `System.out` + `testDatabaseConnection` mutates data | `AppUserDao` |
| M7 | XSS via `innerHTML` with API strings | `crime.js`, `etl.js` |
| M8 | Schema drift across SQL copies | `database-manipulation/*` vs classpath script |

### Low

| ID | Finding |
|----|---------|
| L1 | No `src/test` suite |
| L2 | No GitHub Actions CI |
| L3 | Anemic DTOs / duplicated model↔DTO mapping |
| L4 | README claims H2/Jetty 12; code uses MySQL + Jetty 11 |
| L5 | Logging via `System.out` (credentials/URL printed) |

---

## Target architecture (post-refactor)

```
┌─────────────────────────────────────────────────────────┐
│  Web / API (Jakarta Servlets)                           │
│  Thin HTTP adapters → JsonResponses → validation        │
└───────────────────────────┬─────────────────────────────┘
                            │
┌───────────────────────────▼─────────────────────────────┐
│  Application services                                   │
│  RouteRisk · User · Crime · Safety · RiskScore jobs     │
└───────────────────────────┬─────────────────────────────┘
                            │
┌───────────────────────────▼─────────────────────────────┐
│  Domain / geo engine                                    │
│  Polyline decode · CRS approx · SegmentRiskIndex (KNN)  │
└───────────────────────────┬─────────────────────────────┘
                            │
┌───────────────────────────▼─────────────────────────────┐
│  Repository (JDBC + HikariCP DataSource)                │
│  PreparedStatement-only · schema bootstrap              │
└─────────────────────────────────────────────────────────┘
```

**SOLID choices**
- **S:** Servlets no longer own hashing, pooling, or risk math.
- **O:** `SegmentRiskLookup` interface allows DB or in-memory index.
- **L/I:** Services depend on repository/lookup interfaces, not concrete static `ConnectionManager` call sites only.
- **D:** `AppContext` wires DataSource → DAOs → services once at startup.

---

## Refactor decisions (this PR)

1. **HikariCP + env-overridable config** — `SAFEPATH_JDBC_*` / `jdbc.*` properties; stop logging passwords.
2. **Shared `AppContext`** — single `RiskScoreUpdateService`, DataSource, and services in `ServletContext`.
3. **In-memory `SegmentRiskIndex`** — load segment midpoints once; O(1) grid + local KNN for route scoring (fixes N+1).
4. **BCrypt password hashing** — never store plaintext; DTOs never return hashes.
5. **Schema completeness** — add `street_segment_risk` (+ indexes) to classpath init; assert required tables.
6. **Safer HTTP** — generic client errors; multipart size limits; input validation helpers.
7. **ETL rollback** — catch paths call `conn.rollback()`.
8. **Tests + CI** — JUnit 5 for geo/risk/password/validation; GitHub Actions `mvn verify`.
9. **Docs** — honest stack, architecture diagram, run/test instructions, trade-offs.

### Explicit non-goals (follow-ups)

- Full JWT/session auth product (document threat model; add filter hooks / admin token gate as minimal control).
- Proj4J-grade CRS (document approximation limits; keep calibrated Seattle linear model).
- Flyway migration rewrite of all SQL copies.
- Frontend redesign / XSS purge of all `innerHTML` (called out; partial escape helpers only where touched).

---

## Test verification plan

| Area | Coverage |
|------|----------|
| `PolylineDecoder` | empty, valid, truncated/invalid |
| `CoordinateConverter` | round-trip near Seattle reference |
| `SegmentRiskIndex` | nearest neighbor, empty index, radius miss |
| `RouteRiskService` | null request, polyline steps, start/end fallback, aggregation |
| `PasswordHasher` | hash + verify, reject wrong password |
| `InputValidators` | email, lat/lon, bbox |
| Maven | `mvn -B verify` clean green |

---

## Residual risks

- Deployments without auth remain dangerous; enable admin token / reverse-proxy auth before public exposure.
- In-memory index needs refresh after risk ETL completes (wired via invalidation hook).
- MySQL `ONLY_FULL_GROUP_BY` still requires careful crime-filter SQL in future hardening.

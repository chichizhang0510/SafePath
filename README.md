# SafePath

Intelligent route safety scoring for Seattle: combine Google Directions routes with street-segment crime-risk scores.

![Java](https://img.shields.io/badge/Java-21-orange?style=flat-square)
![Maven](https://img.shields.io/badge/Maven-3.8+-red?style=flat-square)
![Servlet](https://img.shields.io/badge/Jakarta%20Servlet-6-blue?style=flat-square)
![CI](https://img.shields.io/badge/CI-GitHub%20Actions-green?style=flat-square)

## What it does

- Accepts Google Directions JSON routes (`POST /route-risk`)
- Decodes polylines, samples points, finds nearest street segments
- Aggregates risk scores / labels per step and per route
- Supports crime browsing, ETL CSV upload, and admin risk-model refresh

## Architecture

```
┌─────────────────────────────────────────────────────────┐
│  Web / API (Jakarta Servlets)                           │
│  Thin HTTP adapters → JsonResponses → validation        │
└───────────────────────────┬─────────────────────────────┘
                            │
┌───────────────────────────▼─────────────────────────────┐
│  Application services                                   │
│  RouteRisk · User · Safety · RiskScore jobs             │
└───────────────────────────┬─────────────────────────────┘
                            │
┌───────────────────────────▼─────────────────────────────┐
│  Domain / geo engine                                    │
│  Polyline decode · CRS approx · SegmentRiskIndex (KNN)  │
└───────────────────────────┬─────────────────────────────┘
                            │
┌───────────────────────────▼─────────────────────────────┐
│  Repository (JDBC + HikariCP)                           │
│  PreparedStatement-only · schema bootstrap              │
└─────────────────────────────────────────────────────────┘
```

**Design trade-offs**

| Choice | Why | Cost |
|--------|-----|------|
| In-memory grid index for nearest segment | Eliminates N+1 SQL on every polyline point | Must refresh after risk ETL; memory grows with segment count |
| Linear Seattle CRS approximation | No Proj4 dependency; good enough for local KNN | Not survey-grade; document limits |
| Servlet + HikariCP (not Spring) | Keeps existing WAR / Jetty deploy model | Manual DI via `AppContext` |
| Optional `SAFEPATH_ADMIN_TOKEN` | Soft gate for ETL/admin without full auth product | Empty token = open (dev); set in production |
| BCrypt at service boundary | Stops plaintext password storage | Existing plaintext rows need re-hash on next password set |

See [ARCHITECTURE_AUDIT.md](./ARCHITECTURE_AUDIT.md) for the full staff-level review and residual risks.

## Stack (accurate)

| Layer | Technology |
|-------|------------|
| Language | Java 21 |
| Web | Jakarta Servlet 6 / JSP, Jetty 11 (`mvn jetty:run`) |
| DB | MySQL 8 (JDBC + HikariCP) |
| JSON | Gson |
| CSV ETL | OpenCSV |
| Build | Maven 3.8+ |
| Tests | JUnit 5, Mockito |

> Note: Older README copies mentioned H2 / Jetty 12. The runtime path is **MySQL + Jetty 11**.

## Project layout

```
src/main/java/com/safepathjdbc/
  config/       AppConfig, DataSourceFactory, AppContext, bootstrap listener
  geo/          PolylineDecoder, CoordinateConverter, SegmentRiskIndex
  dao/          JDBC repositories (DataSource-injected)
  service/      Route risk, user, safety, risk-score job
  servlet/      HTTP adapters (URL contracts preserved)
  security/     BCrypt PasswordHasher
  web/          JsonResponses, InputValidators, AdminAuth
  etl/          CSV processors with transactional rollback
  model/ dto/   Domain + API types
src/test/java/  Unit tests for geo, risk scoring, security, validation
.github/workflows/ci.yml
```

## Prerequisites

- Java 21
- Maven 3.8+
- MySQL 8 with a `SafePath` database (or override JDBC URL)

## Configuration

`src/main/resources/application.properties` (override with env):

| Property / Env | Purpose |
|----------------|---------|
| `jdbc.url` / `SAFEPATH_JDBC_URL` | JDBC URL |
| `jdbc.username` / `SAFEPATH_JDBC_USER` | DB user |
| `jdbc.password` / `SAFEPATH_JDBC_PASSWORD` | DB password |
| `safepath.admin.token` / `SAFEPATH_ADMIN_TOKEN` | Required header `X-SafePath-Admin-Token` for ETL/admin/user create when set |
| `safepath.risk.startup.enabled` | Auto-run Python risk job on boot (default `false`) |

Google Maps API key: set in `src/main/webapp/index.jsp`.

## Run

```bash
# Configure DB credentials (example)
export SAFEPATH_JDBC_URL='jdbc:mysql://localhost:3306/SafePath?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true'
export SAFEPATH_JDBC_USER=safepath
export SAFEPATH_JDBC_PASSWORD=secret
export SAFEPATH_ADMIN_TOKEN=dev-admin-token   # recommended

chmod +x run.sh
./run.sh
# or: mvn -q jetty:run
```

App: [http://localhost:9090](http://localhost:9090)

## Test

```bash
mvn -B verify
```

Coverage focuses on polyline decoding, CRS conversion, spatial index KNN, route-risk aggregation, password hashing, and input validation — the pure domain paths that must stay correct without a live MySQL.

## Key APIs

| Method | Path | Notes |
|--------|------|-------|
| `POST` | `/route-risk` | Body: Google Directions-shaped JSON |
| `GET` | `/crime-report?action=filter&...` | Crime map feed |
| `POST` | `/etl/spd-crime` | CSV upload (admin token if configured) |
| `POST` | `/etl/realtime-911` | CSV upload |
| `POST` | `/api/admin/risk-score/update` | Trigger Python risk model |
| `POST` | `/api/users` | Create user (BCrypt hash) |

Admin-protected calls send:

```http
X-SafePath-Admin-Token: <token>
```

## License

MIT — see project authors / CS5200 origins in git history.

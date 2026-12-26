# SafePath

SafePath scores candidate travel routes against historical Seattle crime and street-segment risk data so users can compare safer alternatives.

## Stack

| Layer | Choice |
|-------|--------|
| Language | Java 21 |
| Web | Jakarta Servlet 6 / JSP, Jetty 11 (`jetty-maven-plugin`) |
| Build | Maven 3.8+ |
| Runtime DB | MySQL 8 |
| Tests | JUnit 5 + Mockito + H2 (MySQL compatibility mode) |
| Risk model job | Python script (`data-process-insert/segment_risk_clustering.py`) |

## Architecture

```mermaid
flowchart TB
  UI[Browser map.js / index.jsp]
  API[Servlets + AdminApiKeyFilter]
  SVC[Services: RouteRisk / Safety / User / RiskUpdate]
  DAO[JDBC DAOs + HikariCP]
  DB[(MySQL)]
  PY[Python segment risk clustering]

  UI -->|Directions JSON| API
  API --> SVC
  SVC --> DAO
  DAO --> DB
  API -->|POST /api/admin/risk-score| SVC
  SVC -->|ProcessBuilder| PY
  PY --> DB
```

**Layering**

- `api` / `servlet` — HTTP only (JSON helpers, admin API-key filter)
- `service` — scoring, user password hashing, job orchestration
- `dao` — SQL + CRS conversion at the repository boundary
- `config` — `AppConfig` + HikariCP `DataSourceProvider`
- `etl` — CSV ingest with batched transactions and rollback

## Design trade-offs

1. **Approximate CRS** — Street midpoints are stored in Washington State Plane metres. The Java path uses a Seattle-calibrated linear converter (`CoordinateConverter`). Good enough for nearest-segment demos; Proj4J is the follow-up for production precision.
2. **Nearest-segment scoring** — Each sampled polyline point looks up the closest `street_segment_risk` row. Coverage (matched / sampled) is returned; unmatched geography is `UNKNOWN` with a **null** score, never coerced to `0.0`.
3. **Python risk job** — Clustering stays outside the JVM for model flexibility; the admin API gates execution and refuses concurrent runs.
4. **Admin API key** — Shared secret protects `/api/admin/*` and `/etl/*`. Suitable for a single-operator deploy; replace with real auth for multi-tenant use.
5. **Connection pooling** — HikariCP replaces per-call `DriverManager` connections. Route scoring still samples points (configurable cap) to bound query count.

See [ARCHITECTURE_AUDIT.md](./ARCHITECTURE_AUDIT.md) for the full P0/P1/P2 review and remediation notes.

## Prerequisites

- JDK 21+
- Maven 3.8+
- MySQL 8 with a `SafePath` database (schema auto-creates core tables on first start)
- Optional: Python 3 + deps for the segment risk job

## Configuration

`src/main/resources/application.properties` (override with env vars):

| Property / Env | Purpose |
|----------------|---------|
| `jdbc.url` / `JDBC_URL` | JDBC URL |
| `jdbc.username` / `JDBC_USERNAME` | DB user |
| `jdbc.password` / `JDBC_PASSWORD` | DB password |
| `safepath.admin.api-key` / `SAFEPATH_ADMIN_API_KEY` | Required for admin/ETL in `production` profile |
| `safepath.profile` / `SAFEPATH_PROFILE` | `local` (default) or `production` |
| `safepath.risk.update-on-startup` | Default `false` — do not run Python ETL on every boot |
| `safepath.route.max-samples-per-step` | Polyline sample cap (default 32) |

Set the Google Maps browser key in `src/main/webapp/index.jsp` (`YOUR_API_KEY`).

## Run

```bash
# Configure DB credentials first, then:
chmod +x run.sh
./run.sh
# or
mvn jetty:run
```

App: http://localhost:9090

Admin / ETL calls need header `X-API-Key: <safepath.admin.api-key>` when a key is configured.

## Test

```bash
mvn -B test
```

CI runs the same command on every push/PR (`.github/workflows/ci.yml`).

## Key APIs

| Method | Path | Notes |
|--------|------|-------|
| POST | `/route-risk` | Score Google Directions routes |
| GET | `/api/safety/segments?west&south&east&north` | WGS84 bbox |
| GET | `/crime-report?action=filter&lat&lon&radius=...` | Crime filter for the map |
| POST | `/etl/spd-crime` | CSV upload (admin key) |
| POST | `/api/admin/risk-score/update` | Trigger Python risk job (admin key) |

Detailed request shapes: [ROUTE_RISK_API.md](./ROUTE_RISK_API.md‎) (if present in tree).

## License

MIT (see repository license file when present).

#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT"

resolve_java() {
  if [[ -n "${JAVA_HOME:-}" && -x "${JAVA_HOME}/bin/java" ]]; then
    return 0
  fi
  if command -v /usr/libexec/java_home >/dev/null 2>&1; then
    JAVA_HOME="$(/usr/libexec/java_home -v 21 2>/dev/null || true)"
    if [[ -n "${JAVA_HOME}" ]]; then
      export JAVA_HOME
      return 0
    fi
  fi
  if command -v java >/dev/null 2>&1; then
    JAVA_BIN="$(command -v java)"
    # Derive JAVA_HOME when possible
    if [[ -L "$JAVA_BIN" ]]; then
      JAVA_BIN="$(readlink -f "$JAVA_BIN" 2>/dev/null || readlink "$JAVA_BIN")"
    fi
    export JAVA_HOME="$(dirname "$(dirname "$JAVA_BIN")")"
    return 0
  fi
  echo "Java 21+ is required but was not found. Install OpenJDK 21 and retry." >&2
  exit 1
}

resolve_java

JAVA_VER="$("$JAVA_HOME/bin/java" -version 2>&1 | head -1 || true)"
echo "Using JAVA_HOME=$JAVA_HOME ($JAVA_VER)"

if ! command -v mvn >/dev/null 2>&1; then
  echo "Maven is required but was not found. Install Maven 3.8+ and retry." >&2
  exit 1
fi

echo "=========================================="
echo "Starting SafePath"
echo "=========================================="
echo "Maven: $(mvn -version | head -1)"
echo "Port: 9090"
echo ""
echo "Configure JDBC via src/main/resources/application.properties"
echo "or env JDBC_URL / JDBC_USERNAME / JDBC_PASSWORD."
echo "Set SAFEPATH_ADMIN_API_KEY for /api/admin/* and /etl/*."
echo ""
echo "Open http://localhost:9090 after startup. Ctrl+C to stop."
echo "=========================================="

exec mvn jetty:run

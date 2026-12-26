#!/usr/bin/env bash
set -euo pipefail

# Prefer JAVA_HOME if set; otherwise discover a JDK 21+ binary.
if [ -z "${JAVA_HOME:-}" ]; then
  if command -v /usr/libexec/java_home >/dev/null 2>&1; then
    JAVA_HOME="$(/usr/libexec/java_home -v 21 2>/dev/null || true)"
  fi
fi
if [ -n "${JAVA_HOME:-}" ]; then
  export JAVA_HOME
  export PATH="$JAVA_HOME/bin:$PATH"
fi

if ! command -v java >/dev/null 2>&1; then
  echo "Java not found. Install JDK 21+." >&2
  exit 1
fi

if ! command -v mvn >/dev/null 2>&1; then
  echo "Maven not found. Install Maven 3.8+." >&2
  exit 1
fi

echo "=========================================="
echo "Starting SafePath"
echo "=========================================="
echo "Java:  $(java -version 2>&1 | head -1)"
echo "Maven: $(mvn -version | head -1)"
echo "Port:  9090"
echo ""
echo "Open http://localhost:9090"
echo "Ctrl+C to stop"
echo "=========================================="

exec mvn jetty:run

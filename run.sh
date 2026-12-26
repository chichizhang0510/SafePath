#!/bin/bash

# Load local secrets if present. Never commit .env.
if [ -f .env ]; then
    set -a
    # shellcheck disable=SC1091
    . ./.env
    set +a
fi

# Prefer an existing JAVA_HOME, then common install locations.
if [ -z "$JAVA_HOME" ] || [ ! -d "$JAVA_HOME" ]; then
    if [ -d /opt/homebrew/Cellar/openjdk@21/21.0.7/libexec/openjdk.jdk/Contents/Home ]; then
        export JAVA_HOME=/opt/homebrew/Cellar/openjdk@21/21.0.7/libexec/openjdk.jdk/Contents/Home
    elif [ -d /usr/lib/jvm/java-21-openjdk-amd64 ]; then
        export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
    elif command -v /usr/libexec/java_home >/dev/null 2>&1; then
        JAVA_HOME=$(/usr/libexec/java_home -v 21 2>/dev/null || true)
        export JAVA_HOME
    fi
fi

if [ -z "$JAVA_HOME" ] || [ ! -d "$JAVA_HOME" ]; then
    echo "Java 21 was not found. Set JAVA_HOME and retry."
    exit 1
fi

# 检查 Maven
if ! command -v mvn &> /dev/null; then
    echo "❌ Maven 未找到，请先安装 Maven"
    exit 1
fi

echo "=========================================="
echo "🚀 启动 SafePath JDBC 应用"
echo "=========================================="
echo "Java Home: $JAVA_HOME"
echo "Maven: $(mvn -version | head -1)"
echo "端口: 9090"
echo ""
echo "启动后访问:"
echo "  - 主页: http://localhost:9090"
echo "  - API:  http://localhost:9090/crime-report?action=list"
echo ""
echo "按 Ctrl+C 停止服务器"
echo "=========================================="
echo ""

# 启动 Jetty
mvn jetty:run


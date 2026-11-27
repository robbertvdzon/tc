#!/bin/sh
# Start tc met gewone java, zonder tc.app te installeren. Nodig: Java 21 of nieuwer en Maven.
# Gebruik: ./run.sh [map]
set -e
cd "$(dirname "$0")"
if [ ! -f target/app/tc.jar ] || [ -n "$(find src pom.xml -newer target/app/tc.jar 2>/dev/null | head -1)" ]; then
    mvn -q package -DskipTests
fi
dir=""
if [ -n "$1" ]; then
    dir=$(cd "$OLDPWD" && cd "$1" 2>/dev/null && pwd) || { echo "tc: geen map: $1" >&2; exit 1; }
fi
exec java -Xmx1g -cp "target/app/*" com.vdzon.tc.Launcher $dir

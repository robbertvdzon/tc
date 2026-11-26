#!/bin/sh
# Bouwt target/dist/tc.app (met eigen Java-runtime erin).
set -e
cd "$(dirname "$0")"
JAVA_HOME=$(/usr/libexec/java_home -v 21)
export JAVA_HOME

mvn -q package "$@"

if [ ! -f packaging/tc.icns ]; then
    tmp=$(mktemp -d)
    "$JAVA_HOME/bin/java" packaging/MakeIcon.java "$tmp/icon.png"
    mkdir "$tmp/tc.iconset"
    for size in 16 32 128 256 512; do
        sips -z $size $size "$tmp/icon.png" --out "$tmp/tc.iconset/icon_${size}x${size}.png" >/dev/null
        sips -z $((size * 2)) $((size * 2)) "$tmp/icon.png" --out "$tmp/tc.iconset/icon_${size}x${size}@2x.png" >/dev/null
    done
    iconutil -c icns "$tmp/tc.iconset" -o packaging/tc.icns
    rm -rf "$tmp"
fi

rm -rf target/dist
"$JAVA_HOME/bin/jpackage" \
    --type app-image \
    --name tc \
    --app-version 1.0.0 \
    --mac-package-identifier com.vdzon.tc \
    --input target/app \
    --main-jar tc.jar \
    --main-class com.vdzon.tc.Launcher \
    --icon packaging/tc.icns \
    --add-modules java.base,java.desktop,java.logging,java.xml,java.sql,java.naming,jdk.unsupported,jdk.zipfs,jdk.charsets,jdk.crypto.ec \
    --java-options "-Xmx1g" \
    --dest target/dist

echo "Gebouwd: target/dist/tc.app"

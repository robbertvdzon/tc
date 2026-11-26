#!/bin/sh
# Bouwt tc, zet tc.app in /Applications en maakt het commando `tc` in ~/.local/bin.
set -e
cd "$(dirname "$0")"
./build-app.sh "$@"

rm -rf /Applications/tc.app
cp -R target/dist/tc.app /Applications/tc.app

mkdir -p "$HOME/.local/bin"
cat > "$HOME/.local/bin/tc" <<'EOF'
#!/bin/sh
# Start tc. Met een map als argument opent het actieve paneel daar: tc ~/git
if [ -n "$1" ]; then
    dir=$(cd "$1" 2>/dev/null && pwd) || { echo "tc: geen map: $1" >&2; exit 1; }
    exec open -a /Applications/tc.app --args "$dir"
fi
exec open -a /Applications/tc.app
EOF
chmod +x "$HOME/.local/bin/tc"

echo "Geinstalleerd: /Applications/tc.app, start met: tc"

#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p build bin
out=$(mktemp -d build/classes.XXXXXX)
javac --release 17 -encoding UTF-8 -d "$out/main" src/sb/*.java
javac --release 17 -encoding UTF-8 -cp "$out/main" -d "$out/test" test/sb/*.java
java -cp "$out/main:$out/test" sb.Tests
jar --create --file bin/sb.jar --main-class sb.Main -C "$out/main" .
if command -v sha256sum >/dev/null; then sha256sum bin/sb.jar > SHA256SUMS
else shasum -a 256 bin/sb.jar > SHA256SUMS; fi

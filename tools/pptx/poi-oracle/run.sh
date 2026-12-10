#!/usr/bin/env bash
# Regenerates oracle.json from Apache POI's preset geometry.
# Standalone: needs only a JDK and network access on first run.
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
version="5.2.5"
cache="${XDG_CACHE_HOME:-$HOME/.cache}/papyrus-poi/$version"
base="https://repo1.maven.org/maven2"

jars=(
  "org/apache/poi/poi/$version/poi-$version.jar"
  "org/apache/poi/poi-ooxml/$version/poi-ooxml-$version.jar"
  "org/apache/poi/poi-ooxml-lite/$version/poi-ooxml-lite-$version.jar"
  "org/apache/xmlbeans/xmlbeans/5.2.0/xmlbeans-5.2.0.jar"
  "org/apache/commons/commons-compress/1.25.0/commons-compress-1.25.0.jar"
  "org/apache/commons/commons-collections4/4.4/commons-collections4-4.4.jar"
  "commons-io/commons-io/2.15.1/commons-io-2.15.1.jar"
  "org/apache/logging/log4j/log4j-api/2.22.1/log4j-api-2.22.1.jar"
  "org/apache/commons/commons-math3/3.6.1/commons-math3-3.6.1.jar"
  "com/zaxxer/SparseBitSet/1.3/SparseBitSet-1.3.jar"
)

hashes=(
  "352e1b44a5777af2df3d7dc408cda9f75f932d0e0125fa1a7d336a13c0a663a7"
  "c6ad01a10cefa1d2a9c1b552bd4293a3eca29b513353f1ec814041d38da9ec5b"
  "6d4ce6736c422c52e47ffbfa08c784e1b8c188efb69583ac001a0ab16022d774"
  "5a344f323c049b7024edd39bbd58a38e77eb44218aad2794879e7f4ac3ca1de1"
  "d0ec8014ebbb0749f471803122b21796afddf2e98e194e4374622e5fbaf69f49"
  "1df8b9430b5c8ed143d7815e403e33ef5371b2400aadbe9bda0883762e0846d1"
  "a58af12ee1b68cfd2ebb0c27caef164f084381a00ec81a48cc275fd7ea54e154"
  "5d7beae7ff15d8516d6517121d7f12a79a6ac180df64b5fcec55d5be21056e53"
  "1e56d7b058d28b65abd256b8458e3885b674c1d588fa43cd7d1cbb9c7ef2b308"
  "f76b85adb0c00721ae267b7cfde4da7f71d3121cc2160c9fc00c0c89f8c53c8a"
)

sha256() {
  if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$1" | cut -d' ' -f1
  else
    shasum -a 256 "$1" | cut -d' ' -f1
  fi
}

mkdir -p "$cache"
classpath=""
for i in "${!jars[@]}"; do
  jar="${jars[$i]}"
  file="$cache/$(basename "$jar")"
  if [ ! -f "$file" ]; then
    echo "downloading $(basename "$jar")" >&2
    curl -fsSL "$base/$jar" -o "$file"
  fi
  if [ "$(sha256 "$file")" != "${hashes[$i]}" ]; then
    rm -f "$file"
    echo "checksum mismatch for $(basename "$jar"); rerun to download it again" >&2
    exit 1
  fi
  classpath="$classpath:$file"
done
classpath="${classpath#:}"

rm -rf "$here/build"
mkdir -p "$here/build"
javac -cp "$classpath" -d "$here/build" "$here/OracleDump.java"
java -cp "$here/build:$classpath" OracleDump "${1:-$here/oracle.json}"

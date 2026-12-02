#!/usr/bin/env bash
# Rebuilds mermaid/src/main/kotlin from a pinned mermaid-native commit. Never edit those files by hand.
set -euo pipefail

REPO="${MERMAID_NATIVE_REPO:-https://github.com/botiverse/mermaid-native.git}"
PIN=cc81ae2233edb5b5de325642825b93d09e1984f9
VERSION=0.1.21

root="$(cd "$(dirname "$0")/.." && pwd)"
dest="$root/mermaid/src/main/kotlin"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

git clone --quiet --no-checkout "$REPO" "$work/src"
git -C "$work/src" checkout --quiet --detach "$PIN"
test "$(git -C "$work/src" rev-parse HEAD)" = "$PIN"

rm -rf "$dest"
mkdir -p "$dest"
for module in mermaid-core mermaid-layout-api mermaid-layout-simple; do
    cp -R "$work/src/$module/src/commonMain/kotlin/." "$dest/"
done
cp "$work/src/LICENSE" "$work/src/NOTICE" "$root/mermaid/"

# Edit 1: replace the one multiplatform expect declaration with the JVM body.
clock="$dest/build/raft/mermaid/core/GanttClock.kt"
expect='internal expect fun ganttCurrentEpochMillis(): Long'
grep -qxF "$expect" "$clock" || { echo "expect line not found in $clock" >&2; exit 1; }
sed -i.bak "s/^$expect\$/internal fun ganttCurrentEpochMillis(): Long = System.currentTimeMillis()/" "$clock"
rm "$clock.bak"

# Edit 2: upstream generates this file during its Gradle build.
printf 'package build.raft.mermaid.core\n\npublic const val MERMAID_NATIVE_VERSION: String = "%s"\n' "$VERSION" \
    > "$dest/build/raft/mermaid/core/NativeVersion.kt"

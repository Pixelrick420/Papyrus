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

# Edit 3: Kotlin 2.5 requires whitespace between a string literal and `else`.
space_else() {
    local file="$dest/$1" from="$2" to="$3"
    grep -qF "$from" "$file" || { echo "pattern not found in $file: $from" >&2; exit 1; }
    FROM="$from" TO="$to" perl -pi -e 's/\Q$ENV{FROM}\E/$ENV{TO}/g' "$file"
    grep -qF "$to" "$file" || { echo "replacement did not apply in $file: $to" >&2; exit 1; }
}
space_else build/raft/mermaid/core/FlowParser.kt '"markdown"else"text"' '"markdown" else "text"'
space_else build/raft/mermaid/core/FlowParser.kt '"string"else"text"' '"string" else "text"'
space_else build/raft/mermaid/core/StateParser.kt 'if(colon<0)""else target' 'if(colon<0) "" else target'
space_else build/raft/mermaid/core/StateParser.kt '"Error: State name must be a single word."else"Expected single state identifier"' '"Error: State name must be a single word." else "Expected single state identifier"'
space_else build/raft/mermaid/layout/simple/FlowStyle.kt '"3"else"1.5"' '"3" else "1.5"'

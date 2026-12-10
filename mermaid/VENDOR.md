# Vendored Mermaid engine

This directory holds a JVM copy of three Apache-2.0 modules from
[mermaid-native](https://github.com/botiverse/mermaid-native.git): `mermaid-core`,
`mermaid-layout-api` and `mermaid-layout-simple`. Do not edit the Kotlin sources here.
Regenerate them with `tools/vendor-mermaid.sh`.

## Pin

- Tag: `v0.1.21`
- Commit: `cc81ae2233edb5b5de325642825b93d09e1984f9`
- Modules copied: 140 upstream Kotlin files plus one generated version file.
- Not copied: `mermaid-render-svg`, AndroidSVG and all compatibility corpora.

## Upstream-to-JVM edits

The vendor script makes exactly two edits after copying the sources:

1. `build/raft/mermaid/core/GanttClock.kt`: replace the single multiplatform
   `internal expect fun ganttCurrentEpochMillis(): Long` declaration with
   `internal fun ganttCurrentEpochMillis(): Long = System.currentTimeMillis()`.
2. Write `build/raft/mermaid/core/NativeVersion.kt`, which upstream generates during
   its own Gradle build, with `MERMAID_NATIVE_VERSION = "0.1.21"`.

No other source is changed. The upstream `LICENSE` and `NOTICE` are copied verbatim,
and their relevant notices are also included in the repository root `NOTICE`.

## Updating

Run `tools/vendor-mermaid.sh` from a clean checkout, review the diff, update the pin
and version in the script and this file, then commit the regenerated sources together
with the script. The CI step 'Verify vendored Mermaid sources' reruns the script and
fails if it changes anything under `mermaid/src`.

The package is `build.raft.mermaid`, so the sources live under a directory named
`build`. `.gitignore` has a bare `build` rule; the exception at the end of that file
keeps these 141 sources visible to git while leaving module build output ignored.

## Measured size

Release APKs before this module, from `assembleRelease` on the commit before the engine was vendored:

| APK | Bytes |
|---|---:|
| arm64-v8a | 9,581,611 |
| armeabi-v7a | 8,708,163 |
| universal | 15,557,321 |

After vendoring, before any renderer used the engine, all three unsigned release APKs
grew by 932 bytes. R8 strips the unused engine at this stage.

Once the engine is wired into the Markdown renderer, the unsigned release APKs
measured with `assembleRelease` are:

| APK | Bytes | Change from baseline |
|---|---:|---:|
| arm64-v8a | 10,090,447 | +508,836 |
| armeabi-v7a | 9,216,999 | +508,836 |
| universal | 16,066,157 | +508,836 |

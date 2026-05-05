# Clikt 5 + GraalVM native-image: GC segfault when run in a TTY

Minimal reproduction for a segfault that manifests in a GraalVM native-image
build of a clikt 5.x CLI **when the binary is run from a real terminal (TTY)
and any GC happens**. The same code with clikt 4.4.0 runs fine; only clikt 5
triggers it.

The crash is detected inside the GC heap walker:

```
PC ... points into AOT compiled code
   com.oracle.svm.core.genscavenge.remset.AlignedChunkRememberedSet.walkObjects
siginfo: si_signo: 10, si_code: 1, si_addr: 0x0000000280000060 (heapBase + 96)
```

A full crash dump is in `sample-crash-output.txt`.

This is the same family of issue as the user-visible message
`Fatal error: Object with invalid hub type.` — both originate from GC
encountering an object whose DynamicHub is invalid.

## Trigger conditions

All of these must hold:

1. clikt 5.1.0 (mordant 3.0.2).
2. Built as a GraalVM native image.
3. The binary is run in a **TTY** (real terminal, or pseudo-tty via `script`).
   Piping stdout to a file or another process — no crash.
4. The CliktCommand body allocates enough to trigger a GC (~100 MB churn here).

`TERM` value does not matter — `xterm-256color`, `iTerm.app`, and `dumb` all
crash equally. The discriminator is `isatty(stdout) == true`, not terminal
type.

There is no HTTP, no coroutines, no extra dependencies — just
`com.github.ajalt.clikt:clikt:5.1.0` and a `CliktCommand` whose `run()`
allocates `ByteArray`s.

## Layout

```
build.gradle.kts              # clikt + graalvm-buildtools plugin only
settings.gradle.kts
src/main/kotlin/Main.kt       # ~20 lines: Root + Allocate
src/main4/kotlin/RunCli.kt    # clikt 4.x entry shim (member main)
src/main5/kotlin/RunCli.kt    # clikt 5.x entry shim (extension main)
sample-crash-output.txt       # captured segfault dump
```

The build uses a Gradle toolchain spec (`languageVersion = 21,
nativeImageCapable = true`), so any installed GraalVM 21 (Oracle GraalVM
or GraalVM CE) discoverable by Gradle (SDKMAN, asdf, IntelliJ JDKs, etc.)
will be picked up automatically. No environment variables required.

`Main.kt` in full:

```kotlin
class Allocate : CliktCommand(name = "allocate") {
    override fun run() {
        echo("Allocating...")
        var sink: List<ByteArray> = emptyList()
        repeat(2000) {
            sink = sink + ByteArray(64 * 1024)
            if (sink.size > 100) sink = sink.takeLast(100)
        }
        echo("Allocated, sink size = ${sink.size}")
    }
}
```

## Reproduce

Requires GraalVM 21 installed somewhere Gradle can auto-detect (SDKMAN,
`~/Library/Java/JavaVirtualMachines/`, etc.).

```bash
./gradlew clean nativeCompile -PcliktVersion=5.1.0

# In a real terminal — or via `script` for a pseudo-tty:
script -q /tmp/out.txt ./build/native/nativeCompile/repro allocate
# -> "[ [ SegfaultHandler caught a segfault ... ] ]"
#    "PC ... AlignedChunkRememberedSet.walkObjects"

# Same binary, no TTY: works
./build/native/nativeCompile/repro allocate
# -> "Allocated, sink size = 100"
```

To verify clikt 4.4.0 does NOT crash with the same code, rebuild with
`-PcliktVersion=4.4.0` and run the same `script` invocation.

## Toolchain that reproduces

- macOS 13.5 aarch64
- GraalVM CE 21.0.9 (Oracle, build 21.0.9+7-LTS-jvmci-23.1-b79)
- Kotlin 2.3.20
- Gradle 9.2.1
- clikt 5.1.0  →  mordant 3.0.2  →  colormath 3.6.0
- (clikt 4.4.0 →  mordant 2.5.0  →  colormath 3.5.0   — works)

## Notes

- The segfault PC is consistently inside `AlignedChunkRememberedSet.walkObjects`
  with `si_addr = heapBase + 96`, which strongly suggests an object in the
  image heap (or a writable young-gen object reachable from it) holds a
  corrupted DynamicHub reference. GC walks it during young-gen collection
  and dereferences the bad hub.
- Build-time-initialised mordant Terminal/Mpp state likely captures something
  whose hub is later invalidated. The crash surfaces only when the TTY code
  path runs (i.e. mordant decides the output is a real terminal), which is
  consistent with mordant 3.x's expanded native substitutions for terminal
  detection.
- clikt 4.4.0 / mordant 2.5.0 with the same source does not show the crash,
  so something between mordant 2.5.0 and 3.0.2 is the regression.

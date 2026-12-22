# Dependency admission | M00.01

This is a candidate allowlist by purpose. No package version or compatibility combination has been verified here. Default deny any new family, plugin, repository or transitive change until its ticket documents the need.

|Layer|Eligible families|Limit|
|---|---|---|
|Android runtime|Kotlin standard library, coroutines, AndroidX Core, Activity Compose, Compose UI/Foundation/Material 3, lifecycle ViewModel and navigation|Use platform APIs where sufficient. Navigation only when destinations require it.|
|Local persistence|Room runtime and compiler via compatible KSP, SQLite support|No destructive migration fallback. Export reviewed schemas.|
|Optional local jobs|AndroidX WorkManager|Admit only for durable deferred work with cancellation tests.|
|Build|JDK, Android SDK tools, Gradle wrapper, Android Gradle plugin, Kotlin Android and Compose compiler tooling|Pin a tested combination together. Separate compiler dependencies from runtime.|
|Tests|JUnit, Kotlin coroutine tests, AndroidX Test runner, Compose UI tests, Room migration testing|Keep fixtures and debug tooling out of release. Prefer fakes over additional mocking libraries.|
|Cloud only|Worker tooling, TypeScript compiler, platform binding types and isolated test runner if ADR04 proceeds|Separate cloud directory, manifest, lock, CI and identity. D1 and R2 bindings never enter Android.|

No npm installation for Android or this documentation. No analytics, advertising, social SDK, transcript scraper, remote model client, unreviewed cryptography or general-purpose dependency injector by default. A transport adapter needs its own justification.

## Verification recipe
1. Identify the exact capability, simpler alternative, footprint, license, maintenance evidence and ticket. Verify coordinates from publisher documentation and artifact metadata. Start with developer.android.com for Android compatibility, kotlinlang.org for Kotlin and gradle.org for wrapper releases.
2. Restrict Google Maven to Android publisher artifacts, Maven Central to verified JVM coordinates and Gradle Plugin Portal to reviewed plugin IDs. Verify group, artifact, exact release, plugin marker, repository origin, signing evidence or independent published digest. Reject guessed coordinates, snapshots, floating ranges, local mirrors and untrusted redirects.
3. Propose exact pins in the catalog, plugin management and wrapper distribution checksum. If using a Compose BOM pin the BOM and record resolved modules. Document JDK, SDK, Gradle, plugin, Kotlin, compiler, KSP and Room compatibility. No fictional version examples.
4. In an authorized isolated resolution run, inspect dependency trees and every lock or verification metadata change. Compare checksums to trusted evidence before accepting generated values. Preserve previous files for rollback.md. Never disable verification on mismatch.
5. After scaffold inspect `.\gradlew.bat --offline :app:dependencies --configuration debugRuntimeClasspath` and release equivalent. Use dependencyInsight for a surprising edge. Run Q01 and impacted gates with warm cache. Hold if resolution requires an unexpected download.
6. Only after cloud approval verify exact package scope and provenance against publisher docs and registry.npmjs.org. Review install scripts and lock integrity before an isolated deterministic install. Never run a global installer or download-on-demand command from the app root.

Record each candidate, requested and resolved versions, source, digest evidence, reviewer, reason and removal path in DIFFS.md. R01 in bugs.md covers invented packages.
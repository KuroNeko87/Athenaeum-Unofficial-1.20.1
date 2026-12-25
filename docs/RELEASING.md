# Building and releasing Athenaeum Unofficial

Applies from 1.20.1-1.0.0 (A7.2, D-A57, D-A59). Versioning and compatibility: COMPATIBILITY.md.

## 1. Toolchain (the documented build conditions)
| Item | Value |
|---|---|
| JDK | 17; Gradle itself runs on the JDK in `JAVA_HOME`. **Development** (D-A63): Eclipse Temurin 17.0.21.1+2 (Eclipse Adoptium, 2026-11-17) in `C:\Dev\Modding\Minecraft\jdk-17-dev`, the verification script's default. Both projects pin Gradle's Java toolchain to `JAVA_HOME` (gradle.properties: no auto-detection, no downloads), so compilation, javadoc and every game run use that one JDK. **Release 1.0.0** was built with OpenJDK 17.0.5 (Oracle build, 2022-10-18) in `C:\Dev\Modding\Minecraft\jdk`; that installation is kept unchanged to reproduce 1.0.0 (`verify-a1.ps1 -JavaHome C:\Dev\Modding\Minecraft\jdk`). Rebuilding 1.0.0 with 17.0.21.1 gives different bytes (classified in TEST_MATRIX, run 20261206-221324: javac string-concatenation bytecode and javadoc tool resources only); the published artifacts are reproduced with 17.0.5. Each later release records the JDK it was built with in §5 |
| Gradle | the wrapper in the repository (`gradle/wrapper/gradle-wrapper.properties`), never a local install |
| ForgeGradle | `[6.0.24,6.2)` (settings.gradle) |
| Minecraft / Forge / mappings | 1.20.1 / 47.3.0 / official 1.20.1 (gradle.properties) |
| Network | Forge, Mojang, Maven Central (ASM for the build tooling only) and the optional-integration repositories listed in build.gradle; the first build downloads them into the Gradle cache |

Nothing machine-specific is committed. To use a particular JDK without changing `JAVA_HOME`, put
`org.gradle.java.home=<path to JDK 17>` in `%USERPROFILE%\.gradle\gradle.properties` (Windows) or
`~/.gradle/gradle.properties`. The verification script sets `JAVA_HOME` from `-JavaHome`.

## 2. Building
```
gradlew clean build              # library jar, sources and javadoc jars, every release check
gradlew releaseArtifacts         # + build/release (distributables, SHA256SUMS, SHA512SUMS) and build/repo (Maven)
```
`build` runs: compilation of every source set, reobfuscation, `verifyReleaseJar` (no test mod, fixtures, scripts,
optional-mod classes or nested jars; only Forge and Minecraft mandatory; licence files; SRG names),
`verifyReleaseArtifacts` (sources jar, javadoc jar of the public tiers only, POM without dependencies, licence files),
`licenseHeaderCheck` (Apache-2.0 modification notice on every distributed source file), `apiDocCheck` and
`apiCompatCheck`.

### 2.1 Release outputs
| File | Content |
|---|---|
| `build/release/athenaeum-<version>.jar` | the distributable mod (reobfuscated) |
| `build/release/athenaeum-<version>-sources.jar` | sources of the library (main source set only) |
| `build/release/athenaeum-<version>-javadoc.jar` | javadoc of `api` and `integration` |
| `build/release/athenaeum-<version>.pom` | Maven POM (no dependencies: Forge and Minecraft are provided by the platform) |
| `build/release/SHA256SUMS`, `SHA512SUMS` | checksums of the four files above, computed from the files themselves |
| `build/repo/com/kuroneko87/athenaeum/<version>/` | file-based Maven repository with the same artifacts and Gradle's per-file checksums |

## 3. Reproducibility
Every archive Gradle writes uses `preserveFileTimestamps = false` and `reproducibleFileOrder = true`, and the javadoc is
generated with `-notimestamp`. The verify step `release` builds the bundle twice from `clean` and compares the files:
- **byte-identical**: same SHA-256;
- **normalized-equivalent**: different bytes, but the same entries with the same contents (only zip metadata such as
  timestamps differs).

Only byte-identical artifacts are described as reproducible. Results are recorded in TEST_MATRIX (step `release`) and
in §5 below for the released version.

## 4. Release procedure
1. Version: `mod_version` in gradle.properties (`1.20.1-X.Y.Z`, candidates `-rc.N`). CHANGELOG section for the version.
2. API: `gradlew apiCompatCheck` passes against every kept baseline (`api/athenaeum-<release>.api`, never deleted;
   D-A67). At the **final** build of a release with additions, `gradlew apiBaseline` writes that release's own file
   (`api/athenaeum-1.1.0.api` for 1.1.0); commit it with the release. Candidates do not write a baseline.
3. Run the verification (`tools/verify/verify-a1.ps1`; a release candidate gets the full regression including `rc` and
   `clean-server`, plus the production client check (docs/release/PRODUCTION_CLIENT_CHECK.md); a version-only change
   from a validated candidate gets `-Steps build,clean-server,final -CandidateDir <the candidate's build\release copy>`:
   the production smoke test plus the comparison that the final artifacts differ from the candidate only by the version).
4. `gradlew clean releaseArtifacts`; the files under `build/release` are the release.
5. Follow docs/release/RELEASE_CHECKLIST.md (tagging and publication are the maintainer's actions).

## 5. Release record
| Version | Byte-identical | Normalized-equivalent only | Notes |
|---|---|---|---|
| 1.20.1-1.0.0-rc.1 (first build) | **all four files** (run 20261206-131656) | none | JDK 17.0.5, Gradle 8.8 wrapper. Checksums superseded: NOTICE and `mod_credits` changed afterwards (D-A61), so the rc.1 artifacts are rebuilt and re-recorded at the regression |
| 1.20.1-1.0.0-rc.1 (after D-A61 metadata) | not re-measured | | Superseded before A7.6: the repository URL, issue tracker and mod description were updated (gradle.properties). Checksums from run 20261206-144511, for the record: jar `e92997880762152002e4109832f685b3903c8619117c8f5d74daea43babfcc7d`, sources `0d09b112952998bac5a943f2b0913c8fb2db79e4d1207179f7179f7a7932c89a`, javadoc `d21e8e268ab2ea98a827bd0b8d27db74fc6174e4a22fc60a0bea59b9e798b2b1`, POM `36c9f8def9b008c2fdf3d4cc5c54d2a0656f38cad7c508020cc41dd8de8d2d16` |
| 1.20.1-1.0.0-rc.1 (A7.6 candidate: repository URLs, current description) | byte-identical twice (R-release, run 20261206-165643) | jar `5564380a274a131bfa73e847ce6ac371a6fc53cf418c087839bfae7e41e7326d`, sources `0d09b112952998bac5a943f2b0913c8fb2db79e4d1207179f7179f7a7932c89a`, javadoc `d21e8e268ab2ea98a827bd0b8d27db74fc6174e4a22fc60a0bea59b9e798b2b1`, POM `2641f95c7b72c1043984797b1594929921408572b9b6a6cad933ba0263123ca5` | **Validated** (runs 20261206-165643 + rerun 20261206-201511). Reference for the final comparison: `verification\20261206-165643\release-2` |
| **1.20.1-1.0.0** (release) | F-diff against the validated rc.1: version-only (489 identical, 145 version-string, 0 other) | jar `bf9d6b369a7c74e9e492ba58aa71b9c23a35ca3ac75156aba3342fbfc528e97c`, sources `0d09b112952998bac5a943f2b0913c8fb2db79e4d1207179f7179f7a7932c89a`, javadoc `d19aa788d33445bce4e45799bab6894b5ce100bcb6f70b855f2c9b7afd28d8b1`, POM `8eaedb4a5456018cd5c64b5e5866824821578c5ca0a6948fab766420798cae2d` (SHA-512 in audits/A7_AUDIT.md §4 and `SHA512SUMS`) | Run 20261206-211133: V1, V1X, CS-* smoke test, F-version, F-diff, F-pyrotech PASS. Toolchain: JDK 17.0.5, Gradle 8.8. **Published 2026-12-06** (tag `v1.20.1-1.0.0` on 0ad4b10; GitHub release https://github.com/KuroNeko87/Athenaeum-Unofficial-1.20.1/releases/tag/v1.20.1-1.0.0) |
| 1.20.1-1.1.0-rc.1 | byte-identical twice (R-release, run 20261207-103913; CS-install same sums) | none | jar `f2ec05531cb9451c6a7058bbd80c44f56ee35b0cd44ee97a45b34fe3e863ed01`, sources `735610b3460bbc9100c8cce25b5e5c5172e8fa3c52af8a17b6328b834708261e`, javadoc `0d90018eac3592049f8f33a676fbb72d62798354c8c09fcfce0213c7fdb8d8f7`, POM `13d660637a2a35840bc5b8008202f09e2a3df188ac560c4d93bc3c213eeb4202` (SHA-256). Candidate prepared 2026-12-07 (D-A67). Development JDK Temurin 17.0.21.1+2 (D-A63), Gradle 8.8 wrapper. API: 0 breaking changes against 1.0.0, `LifoItemHandler` added (stable), `ZoneRenderers#ghost` (experimental) |
| **1.20.1-1.1.0** (release build) | F-diff against the validated rc.1: version-only (492 identical, 146 version-string, 0 other; run 20261207-150148) | none | jar `bfcb5a3c9efb1a13b29215b44a70dd213e772120a0f441dcabff08cc689a0640`, sources `735610b3460bbc9100c8cce25b5e5c5172e8fa3c52af8a17b6328b834708261e` (identical to rc.1: no version string in the sources), javadoc `663d03a85a5bdd9057d9dd5177559e87680d9b9e0c2ab230d1a019cc648e2bf1`, POM `399ad350e67f0e4ccbab4c94ac6e65d0e7050ea802bd53ecedcafa944cde302b` (SHA-256). API baselines 1.0.0 and 1.1.0, 0 breaking. Files: `verification\20261207-150148\release-final`. Not tagged or published |
| 1.20.1-1.2.0-rc.1 | byte-identical twice (R-release, run 20261213-021610; CS-install same sums) | none | jar `512c2caa3f2af46490477e6dca5ddf50169bf9bcfa5ec9602e7e82cf325674a0`, sources `28d46bf8887999df5823976d787988936070ed9857cb8ff57bb054ef0f3e2b45`, javadoc `0c66e65eafc62ba0c9ca1325ddb373d7b38014a6105c03bc9cc68d144d0c101c`, POM `f09ef2671007678e3474d7e519bb58dc31eeefd8d2ff3eeb9eb62b78b8d7431b` (SHA-256). Candidate prepared 2026-12-13 (D-A72). JDK Temurin 17.0.21.1+2, Gradle 8.8 wrapper. API: 0 breaking changes against 1.0.0 and 1.1.0; fluid API, `LargeItemHandler`, `DynamicItemHandler`, `ZoneRenderer(s)` promoted; `FluidContainerInteraction` added. Reference: `verification\20261213-021610\release-2` |
| **1.20.1-1.2.0** (release build) | F-diff against the validated rc.1: version-only (500 identical, 151 version-string, 0 other; run 20261225-121117); clean-server rerun 20261225-123210 rebuilt the same bytes | none | jar `ff7a4b6c9a67dec3c7f90b66f7ce1ededaa8dd39c83b915b40bcf24fe7078a0c`, sources `28d46bf8887999df5823976d787988936070ed9857cb8ff57bb054ef0f3e2b45` (identical to rc.1), javadoc `8b6ea6a0c83b4fe35a3156627b145f951c6efaf886b387975abc6dfc481de764`, POM `9de435d17269f053f7e69f77bf7fee3ccdf5683dd8ff9893ba0f10c0b5517d9f` (SHA-256; SHA-512 in `SHA512SUMS`). API baselines 1.0.0, 1.1.0, 1.2.0, 0 breaking. Production client check waived by the maintainer. Built on the new workstation (same JDK 17.0.21.1, Gradle 8.8 wrapper). Files: `verification\20261225-121117\release-final`. **Published 2026-12-25** (tag `v1.20.1-1.2.0` on 7a9ece8; GitHub release https://github.com/KuroNeko87/Athenaeum-Unofficial-1.20.1/releases/tag/v1.20.1-1.2.0, marked Latest) |


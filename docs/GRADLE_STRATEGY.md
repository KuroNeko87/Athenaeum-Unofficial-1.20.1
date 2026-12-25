# Gradle Integration Strategy (Athenaeum ⇄ Pyrotech)

Status: **Option B approved (D-A03) and implemented.** the maintainer's first run (2026-12-04) built Athenaeum standalone and ran Pyrotech with the sibling project. It exposed the classpath defect F9, which is now fixed. The full spike is automated by `tools/verify/verify-a1.ps1` (A1_AUDIT_ADDENDUM_1 §5).

## 1. Requirements (brief §1)
- `C:\Dev\Modding\Minecraft\Athenaeum` and `C:\Dev\Modding\Minecraft\Pyrotech` (sibling folders; moved from `C:\Modding\Minecraft` on 2026-12-25) build, version and release **independently** (each has its own `gradlew`, settings and release task).
- Same Minecraft, Forge, Java and mappings in both.
- During development, Pyrotech sees Athenaeum source changes **without copying jars**, and `runClient` / `runServer` / `runGameTestServer` load both mods.
- Athenaeum never depends on Pyrotech.

## 2. Options evaluated

| Option | How | Pros | Cons / risks |
|---|---|---|---|
| **A. Gradle composite build (`includeBuild`)** with dependency substitution | Pyrotech `settings.gradle`: `includeBuild('../Athenaeum')` only if the folder exists (`dependencySubstitution { substitute module('com.kuroneko87:athenaeum') using project(':') }`). Pyrotech `build.gradle`: `implementation fg.deobf("com.kuroneko87:athenaeum:${athenaeum_version}")` | Projects stay fully independent (no edits in Athenaeum). It falls back to the published artifact when the folder is absent, and is the standard Gradle mechanism | ForgeGradle 6 + composite builds: `fg.deobf` on a substituted project and getting the included mod's classes into FG's `mods{}` run config (needed so Forge recognises the mod in dev without a jar) are known rough edges. **Must be spiked.** |
| **B. Multi-project ("include flat")**, as the original 1.12 Pyrotech did | Pyrotech `settings.gradle`: `include ':athenaeum'; project(':athenaeum').projectDir = file('../Athenaeum')`. `implementation project(':athenaeum')`. Runs: `mods { athenaeum { source project(':athenaeum').sourceSets.main } }` | Proven pattern (codetaylor used it for Pyrotech + Athenaeum + Dropt in 1.12). Both mods load in dev runs with hot-swap, and the IDE sees both as one workspace | Athenaeum's `build.gradle` must work both standalone and as a subproject (FG6 applied in both). It is a little less isolated, and Pyrotech's settings reference a sibling folder (guarded by `if (file('../Athenaeum').exists())`, falling back to the Maven artifact) |
| C. `publishToMavenLocal` | Athenaeum `gradlew publishToMavenLocal` → Pyrotech `fg.deobf("com.kuroneko87:athenaeum:x.y.z-SNAPSHOT")` from `mavenLocal()` | Simplest and fully isolated | Needs a manual publish after every Athenaeum change, which is exactly what the brief wants to avoid. Kept as **release/CI path** and fallback |

## 3. Recommendation
1. **Primary for development: Option B (flat multi-project), guarded:**
   ```groovy
   // Pyrotech/settings.gradle
   def ath = file('../Athenaeum')
   if (ath.exists() && !Boolean.getBoolean('pyrotech.useMavenAthenaeum')) {
       include ':athenaeum'
       project(':athenaeum').projectDir = ath
   }
   ```
   ```groovy
   // Pyrotech/build.gradle (excerpt)
   def localAth = findProject(':athenaeum') != null
   dependencies {
       if (localAth) implementation project(':athenaeum')
       else implementation fg.deobf("com.kuroneko87:athenaeum:${athenaeum_version}")
   }
   minecraft { runs { configureEach {
       mods {
           pyrotech { source sourceSets.main }
           if (localAth) athenaeum { source project(':athenaeum').sourceSets.main }
       }
   } } }
   ```
2. **The A1 spike also tries Option A.** If composite + FG6 run configs work cleanly, switch to A (better isolation). The spike result is recorded in DECISION_LOG.
3. **Release builds** always use Option C semantics: Pyrotech's CI/release task runs with `-Dpyrotech.useMavenAthenaeum=true` against a published Athenaeum version (local Maven repo or GitHub Packages), so release jars never embed or accidentally depend on unpublished code.

## 4. Keeping toolchains identical
- Both projects' `gradle.properties` carry identical keys (as built): `minecraft_version=1.20.1`, `minecraft_version_range=[1.20.1,1.20.2)`, `forge_version=47.3.0`, `forge_version_range=[47.3,)`, `loader_version_range=[47,)`, `mapping_channel=official`, `mapping_version=1.20.1`. Neither project commits a JDK path (Athenaeum since A7.2, Pyrotech since the A7 cleanup): Gradle runs on `JAVA_HOME` or the user's own `org.gradle.java.home`; the verify script sets `JAVA_HOME` (RELEASING.md). The ForgeGradle version `[6.0.24,6.2)` and foojay 0.8.0 sit in each `settings.gradle` (`pluginManagement`), and Java 17 comes from `java.toolchain`.
- Pyrotech's `checkToolchain` Gradle task (implemented in `build.gradle`, no Python needed; wired before `compileJava`) compares the seven toolchain keys with `../Athenaeum/gradle.properties` and fails the build on mismatch. It skips itself when `../Athenaeum` is absent.
- **Implementation notes (as built):**
  - The FG plugin is applied *unversioned* in both `build.gradle` files. Its version lives in each project's `settings.gradle`, because a subproject can't re-declare a plugin version that the root build already resolved.
  - Athenaeum's `build.gradle` reads **its own** `gradle.properties` explicitly. As a subproject, Gradle would otherwise hand it the root's (Pyrotech's) properties.
  - Pyrotech calls `evaluationDependsOn(':athenaeum')` before its run configurations reference `project(':athenaeum').sourceSets.main`.
  - **Dev classpath (fixed 2026-12-04, D-A19 / Pyrotech D-25):** Pyrotech uses `compileOnly project(':athenaeum')` + `runtimeOnly files(project(':athenaeum').sourceSets.main.output)`. A plain `implementation project(':athenaeum')` put Athenaeum's *reobfuscated* jar (FG's `reobfJar` rewrites the jar in place) on the dev runtime classpath twice (A1 finding F9).
  - **Release checks:** `verifyReleaseJar` runs in both projects as part of `build`.
  - **Recipe-lifecycle scenarios:** `-Pathenaeum.lifecycle=…` adds runtime-only test mods and a per-scenario run folder (RECIPE_LIFECYCLE_TESTS.md). All runs set the mixin refmap remap properties that KubeJS and CraftTweaker need under FG.
  - Athenaeum's `testmod` source set is never added to Pyrotech's runs, so `athenaeum_testmod` only loads in Athenaeum's own runs.
- Same Gradle wrapper version in both (`gradle/wrapper/gradle-wrapper.properties`, Gradle 8.x as required by FG6).
- Exact Forge build: **47.3.0**, the same as the maintainer's other 1.20.1 ports (Metallurgy toolchain); Gradle wrapper 8.8 copied from that project.

## 5. Version contract
- Athenaeum publishes `com.kuroneko87:athenaeum:1.20.1-<semver>` (`-SNAPSHOT` during development).
- Pyrotech `mods.toml`: `[[dependencies.pyrotech]] modId="athenaeum" mandatory=true versionRange="${athenaeum_version_range}" ordering="AFTER" side="BOTH"`. During 0.x development the range is `[1.20.1-0.1.0-SNAPSHOT,)`; it becomes `[1.20.1-1.0.0,1.20.1-2.0.0)` at Athenaeum 1.0.0.
- API breaks in Athenaeum bump the major version; Pyrotech updates in the same change set (coordinated, see ROADMAP).

## 6. Spike acceptance criteria (A1)
The step-by-step commands, expected output and the results table are in `audits/A1_AUDIT.md` §5. That table is the only place where these items get ticked, with the date and evidence.
- `Athenaeum> gradlew build` passes standalone.
- `Athenaeum> gradlew runGameTestServer` passes all `athenaeum_testmod` GameTests.
- `Pyrotech> gradlew build` passes with the local Athenaeum (Option B). It also passes with `-Dpyrotech.useMavenAthenaeum=true` after running `Athenaeum> gradlew publishToMavenLocal`.
- `Pyrotech> gradlew runClient` shows both mods in the mod list. After editing an Athenaeum class, re-running picks up the change with no manual jar copy.
- `runServer` (dedicated) boots with both mods.
- IntelliJ import of Pyrotech shows Athenaeum sources and lets you navigate them.

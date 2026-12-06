# A1 Audit, Addendum 1: first Gradle run, verification tooling, lifecycle suite, API tiers

Date: 2026-12-04 · Audit for KuroNeko87 · Triggered by the maintainer's A1 review and authorization

**Verdict:** A1 is **not closed yet**.
- **Verified so far on the maintainer's machine:**
  - ForgeGradle build of Athenaeum, including the reobfuscated release jar;
  - all 10 A1 GameTests;
  - Pyrotech + Athenaeum loading together on a GameTest server in sibling mode.
- **Still open:** dedicated servers, clients, the jar-based Pyrotech path, and the recipe-lifecycle suite. These run through `tools/verify/verify-a1.ps1`.
- **Fixed, needs a re-run:** a real classpath defect found in the maintainer's run (F9).

## 1. Decisions recorded
- **Approved:** D-A12, D-A13, D-A15 (Athenaeum) and D-24 (Pyrotech).
- **Provisional:** D-A14, until the lifecycle suite passes.
- **New:**
  - D-A16 API tiers;
  - D-A17 lifecycle harness;
  - D-A18 upstream sync fixes for A2;
  - D-A19 packaging and dev classpath;
  - Pyrotech D-25 classpath fix.
- **Toolchain unchanged:** Forge 47.3.0, JDK at `C:\Modding\Minecraft\jdk`.

## 2. Evidence from the maintainer's machine (staged and reviewed, not re-run)

Evidence types are kept apart, as required:

| Kind | What it proves | Status |
|---|---|---|
| Direct Java compilation (javac, cloud) | Sources compile against the real Forge 47.3.0 API | ✅ (A1_AUDIT §3, re-done in §4 below) |
| ForgeGradle compilation (KuroNeko87, 00:26) | FG6 resolves Forge, mappings and JEI, and compiles `main` + `testmod` | ✅ (inferred from `build/classes/java/{main,testmod}` and the jar; console not captured) |
| Reobfuscation (KuroNeko87) | `reobfJar` ran with Forge Renamer 2.0.4 and wrote SRG names | ✅ (`build/reobfJar/log.txt`; the jar contains `m_…_` names and no Mojmap names of Minecraft members) |
| Packaging (the maintainer's jar, checked in the cloud) | Release jar contents | ✅ 38 zip entries (incl. folders):<br>• no `testmod` entries or `data/athenaeum_testmod`;<br>• `mods.toml` fully expanded (`version="1.20.1-0.1.0-SNAPSHOT"`, display name "Athenaeum Unofficial", credits KuroNeko87 + codetaylor + AI disclosure);<br>• `META-INF/LICENSE` + `NOTICE` present;<br>• manifest vendor KuroNeko87 |
| Runtime: GameTests (KuroNeko87, 00:27) | Library and test mod run on Forge | ✅ **"All 10 required tests passed :)"**. The post-processor reported 8 added and 1 skipped (the explicit-override test working). The two logged integration ERRORs are the expected negative cases of `integrationLoaderLoadsOnlyPresentMods` |
| Runtime: Pyrotech sibling mode (KuroNeko87, 00:29) | Both mods construct on a server | ✅ "Pyrotech (Unofficial Port) constructed with 12 modules" + "Athenaeum Unofficial initialized"; `config/pyrotech/modules.toml` has all 12 keys with descriptions. ⚠ **F9 found** (§3) |
| Pyrotech jar (KuroNeko87, checked in the cloud) | Pyrotech packaging | ✅ only Pyrotech classes; `athenaeum` declared `mandatory=true` with range `[1.20.1-0.1.0-SNAPSHOT,)`; nothing unexpanded |
| Dedicated server, integrated client, Pyrotech against the jar, lifecycle | — | ⛔ not run (§5) |

## 3. Findings

| # | Finding | Severity | Fix | Verified by |
|---|---|---|---|---|
| F9 | Pyrotech's dev runtime classpath held Athenaeum **three times**: the class/resource folders (correct) and the **reobfuscated** `build/libs` jar twice. Forge logged "Found 3 mods for first modid athenaeum, selecting most recent" and picked the folders by tie-break. Had it picked the jar, dev runs would crash on SRG names | High (latent) | Pyrotech `build.gradle`: `compileOnly project(':athenaeum')` + `runtimeOnly files(project(':athenaeum').sourceSets.main.output)` (Pyrotech D-25) | verify V6 (fails if any `Athenaeum\build\libs` jar is a mod candidate). The detector was tested against the maintainer's current log and flags it |
| F10 | A failing post-processor's partial changes were kept, which could leave derived recipes in an intermediate state | Medium | Per-processor checkpoint/rollback in the internal context. CoreHarness covers rollback, bookkeeping and add+remove netting out; GameTest `lifecycleFailingProcessorIsRolledBack` covers it in game | CoreHarness 23/23; GameTest pending |
| F11 | `RecipePostProcessContext` was a public class with a public constructor (an implementation detail in the API) | Low | Now an `@ApiStatus.NonExtendable` interface; `RecipePostProcessContextImpl` is internal | ApiBoundaryHarness R1 |
| F12 | The JEI test category used `getBackground()`, which is deprecated for removal in JEI 15.20 | Low | Uses `getWidth()`/`getHeight()` | javac `-Xlint:all` clean |
| F13 | AKI-06 assumption ("Advanced Mortars has no Athenaeum usage") was incomplete: it embeds a proto-Athenaeum in `lib/` | Info | Mapped in DOWNSTREAM_COVERAGE.md §2.3 | — |

## 4. Cloud pre-check on the final code (2026-12-04)

| Check | Result |
|---|---|
| javac `--release 17 -Xlint:all`: Athenaeum main (29 files), testmod (11 files), Pyrotech main | rc=0, 0 warnings ×3 |
| ModuleHarness | 16/16 |
| CoreHarness (now includes rollback, the add/remove no-op case and `ModuleConditions`) | 23/23 |
| ApiBoundaryHarness: main | PASS, 207 rule checks over 28 classes / 9 packages |
| ApiBoundaryHarness: testmod | PASS, 26 rule checks (JEI only in `client.jei`, no client refs in common lifecycle code) |
| ApiBoundaryHarness negative test (one class breaking R1–R4) | all 4 rules fire |
| PyrotechModulesHarness | 4/4 |
| JSON fixtures (13) | parse |
| `verify-a1.ps1` | parses (PowerShell 7 parser). Its 10 log-matching patterns were tested against the maintainer's real logs: all behave as intended, including the F9 detector |
| `verifyReleaseJar` logic | re-implemented in Python and run against the maintainer's real jar: passes |

javac does not cover Gradle script execution, FG run configuration, mixin refmaps for KubeJS/CraftTweaker, or anything at runtime.

## 5. Remaining verification (KuroNeko87): one command

From `C:\Modding\Minecraft\Athenaeum`:
```
powershell -ExecutionPolicy Bypass -File tools\verify\verify-a1.ps1
```
Dedicated-server steps need `eula=true` in each `run\eula.txt`. Accept the Minecraft EULA yourself, or add `-AcceptEula` to let the script write it. Results go to `build\verification\<timestamp>\summary.md` with all logs; I read them back from there.

| Id | Check (your list) | How |
|---|---|---|
| V1 | Athenaeum Gradle build; standalone; reobf; packaging; test mod excluded | `clean build` → `verifyReleaseJar: OK` |
| V2 | All Athenaeum GameTests (10 A1 + 4 lifecycle, scenario none) | `runGameTestServer` → "All 14 required tests passed" |
| V3 | Athenaeum standalone dedicated server | `runServer` until "Done (" |
| V4 | Athenaeum standalone client | `runClient` until "Sound engine started", mod lines present |
| V5 | Pyrotech Gradle build with sibling dependency resolution | `clean build`: sibling log line, `checkToolchain`, both `verifyReleaseJar`s |
| V6 | Pyrotech dev runtime: both mods, no reobf jar on the classpath (F9) | `runGameTestServer` + debug.log scan |
| V7 | Pyrotech + Athenaeum dedicated server | `runServer` until "Done (" |
| V8 | Integrated client startup with both mods | `runClient` until "Sound engine started", both mod lines |
| V9 | Pyrotech against a compiled Athenaeum jar | `publishToMavenLocal`, then Pyrotech `-Dpyrotech.useMavenAthenaeum=true clean build` + `runGameTestServer`; loaded from the jar, not from the folders |
| L-* | Recipe lifecycle ×4 scenarios, server + client/JEI | RECIPE_LIFECYCLE_TESTS.md |

A1 closes when V1–V9 pass. D-A14 becomes fully approved when all L-* pass. A2 implementation starts after V1–V9 (A2_PLAN.md).

## 6. Other work in this round (no gameplay)
- **API tiers** (D-A16):
  - `package-info.java` for all 9 packages, plus `@ApiStatus` markers;
  - `ModuleConditions` (stable datagen factory);
  - API_CONTRACTS.md (side, lifecycle, thread, extension points per type).
- **Downstream:** DOWNSTREAM_COVERAGE.md (generated). It covers the design constraints for the 10 flexibility requirements, the Artisan Worktables 1.12 (45 classes) and 1.16 (28 classes) usage with milestones, and the Advanced Mortars embedded-lib mapping. The GUI library is kept as an "A8 candidate" in ROADMAP.
- **A2 plan:** priorities, upstream fixes (#8 leak = 26e8d87, plus 7 more), and the crude drying rack slice with tests.

## 7. Verification run 20261204-093012 (the maintainer's machine, 09:30–09:44)

| Id | Result | Notes |
|---|---|---|
| V1 Athenaeum `clean build` | ❌ script defect | `clean` could not delete the log file the script was writing inside `build\verification\`. No build was attempted, and the V1–V4 logs were deleted. **Fix:** output moved to `Athenaeum\verification\` (git-ignored) |
| V2 GameTests | ✅ "All 14 required tests passed :)" | 10 A1 + 4 lifecycle (scenario none) |
| V3 Athenaeum dedicated server | ✅ "Done (2.905s)!" | |
| V4 Athenaeum client | ✅ title screen; athenaeum + testmod loaded | |
| V5 Pyrotech `clean build` | ❌ same script defect (`:athenaeum:clean` failed) | Pyrotech compile/reobf/`verifyReleaseJar` were, however, shown working in V9's build |
| V6 Pyrotech dev runtime | ✅ both mods constructed; **0** reobf-jar candidates | **F9 fix verified** |
| V7 Pyrotech + Athenaeum dedicated server | ✅ "Done (3.059s)!" | |
| V8 Pyrotech client | ✅ title screen; pyrotech + athenaeum loaded | |
| V9 Pyrotech against the published jar | ✅ `publishToMavenLocal`, artifact-mode `clean build` (checkToolchain, reobfJar, `verifyReleaseJar: OK`), runtime loaded Athenaeum from the jar, no sibling folders | |
| L-none-server | ✅ 14/14 | Final-state mirror, explicit override, rollback probe, reload round trip |
| L-none-client | ✅ RESULT PASS | Initial, reload with pack, reload without pack; JEI visibility each time |
| L-crafttweaker/kubejs/both (server + client) | ❌ dependency resolution, no test executed | CraftTweaker: ZenCode 0.3.8 not on the filtered repo. KubeJS/Rhino: not on maven.saps.dev. **Fix:** CraftTweaker non-transitive; KubeJS via Curse Maven (file 5853326); Rhino via Modrinth (uNALdylI) |

**Still needed to close A1:** V1 and V5 (the `clean build` paths).
**Still needed to fully approve D-A14:** the six CraftTweaker/KubeJS checks.

Re-run:
```
powershell -ExecutionPolicy Bypass -File tools\verify\verify-a1.ps1 -Steps build,pyrotech,client,lifecycle -Scenarios crafttweaker,kubejs,both
```
That leaves out the already-passed server checks and the scenario none.

## 8. Verification run 20261204-094629 (09:46–09:55)
- **A1 foundational checks:** V1–V9 all PASS, including both `clean build`s (`verifyReleaseJar` OK in both projects), the F9 fix, servers, clients and jar mode. **A1 is complete**, so A2 implementation is unblocked (A2_PLAN.md).
- **Lifecycle:** none and KubeJS PASS on server and client (initial state, reload with pack, reload without pack, JEI visibility).
- **Still failing, CraftTweaker and both:** dependency resolution again. `fg.deobf` resolves the original blamejared artifact in its own configuration, ignoring `transitive = false`, so ZenCode 0.3.8 is still requested. **Fix:** CraftTweaker 14.0.59 from Curse Maven (file 6914010). Pending re-run:
  `tools\verify\verify-a1.ps1 -Steps lifecycle,client -Scenarios crafttweaker,both`

## 9. Verification run 20261204-103338 (10:33–10:45): A1 CLOSED, D-A14 VERIFIED
`summary.md`: **No failures.**
- **A1 foundational checks:** V1–V9 all PASS.
- **Lifecycle:** none, CraftTweaker, KubeJS and both all PASS, on the server (14/14 GameTests each) and on the client (initial / reload with pack / reload without pack, JEI visibility in each phase).
- **Evidence the scripting mods really acted** (both-mods run):
  - KubeJS: "Added 2 recipes, removed 1 recipes, modified 1 recipes".
  - Athenaeum: "2 processor(s) (1 failed), 6 added, 0 removed, 2 skipped". The failure is the intentional rollback probe; the two skips are the explicit overrides.

**Follow-up actions:**
- D-A14 is approved, and `api.recipe` is promoted from experimental to stable (javac and ApiBoundaryHarness re-run: PASS).
- **Lesson recorded:** a file sent to the maintainer's machine can arrive as a stale copy if it is sent right after being written. Every write is now read back and compared byte for byte (run 20261204-095749 tested an outdated `build.gradle`).
- A2 implementation is now unblocked (A2_PLAN.md).


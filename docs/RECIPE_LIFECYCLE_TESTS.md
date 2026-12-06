# Recipe lifecycle tests (D-A14 verification)

**Status: all pass (2026-12-04, run 20261204-103338):** none, CraftTweaker, KubeJS and both, each on the server (14/14 GameTests) and on the client (3 phases + JEI visibility). In the both-mods run, KubeJS reported 2 added, 1 removed and 1 modified recipe, CraftTweaker ran afterwards, and Athenaeum derived 6 recipes and skipped 2 explicit overrides. Re-run this suite whenever the post-processing code, Forge, CraftTweaker or KubeJS changes.

Goal: prove that recipes derived by Athenaeum's post-processing hook reflect the **final, effective** recipe set,
after datapacks, KubeJS and CraftTweaker, and never an intermediate state. This must hold on first load and on every
reload. D-A14 is only "verified" when every check below passes in all four scenarios.

## 1. How the pipeline works (verified from source, 2026-12-04)

| Order | Stage | Evidence |
|---|---|---|
| 1 | Datapack JSON, Forge conditions (incl. `athenaeum:module_enabled`) | vanilla `RecipeManager#apply` |
| 2 | KubeJS `ServerEvents.recipes`: runs **inside** `RecipeManager#apply` (mixin at HEAD, cancels vanilla) and honours Forge conditions | KubeJS 2001 @ ba14254 `RecipeManagerMixin`, `RecipeForgeHelper` |
| 3 | CraftTweaker scripts: `ScriptReloadListener` added on `AddReloadListenerEvent` at `EventPriority.LOW`. It makes the manager's maps mutable and applies actions in `apply` | CraftTweaker 1.20.1 @ f632019 `CTCommonEventHandler#resourceReload`, `ScriptReloadListener` |
| 4 | Athenaeum post-processors: listener added at `EventPriority.LOWEST`. Reload listeners apply sequentially in list order | `RecipePostProcessingListener` |
| 5 | Recipe sync to clients, then JEI restarts on the client | vanilla `PlayerList#reloadResources`, JEI |

`/reload` rebuilds everything: new `ReloadableServerResources`, a new RecipeManager, KubeJS and CraftTweaker scripts re-run, then the post-processors. There is no partial-reload path for recipes in either scripting mod.

## 2. Fixtures (dev test mod only, never shipped)

Since A5.4 the scenario scripts also use Athenaeum's bindings: CraftTweaker `RecipeInheritance.exclude` / `setEnabled` and `StageRequirements.setRequirement`, KubeJS high-priority switch and requirement files; `InheritanceFixtures` expects their effects per installed mod (GameTest `inheritanceScriptBindings`). Pyrotech's own scripting checks run in Pyrotech (`-Ppyrotech.lifecycle`, verify step `pyrotech-lifecycle`). Since A5.3 the echo recipes come from the inheritance engine (rule `athenaeum_testmod:campfire_to_echo`, same ids as the A1 spike), and every lifecycle check also verifies the A5.3 inheritance fixtures (`InheritanceFixtures.check`: order, transitive chains, explicit overrides, collisions, exclusions, flags, switches, cycles and the exact recipe set of each test type), after the first load and after each reload of the round trip. The test rule derives one `athenaeum_testmod:echo` recipe per campfire recipe, at
`athenaeum_testmod:derived/<namespace>/<path>`.

| Case | Datapack (always on) | Opt-in pack `athenaeum_testmod:lifecycle_extra` | CraftTweaker script | KubeJS script |
|---|---|---|---|---|
| Removal | `minecraft:cooked_cod_…` (`forge:false`) | `minecraft:cooked_salmon_…` | `cooked_chicken_…` | `cooked_porkchop_…` |
| Replacement | `baked_potato_…` → poisonous potato (same id) | — | `cooked_rabbit_…` → `crafttweaker:ct_replaced_rabbit` (gold ingot) | `cooked_mutton_…` output → golden carrot (same id) |
| Addition | `athenaeum_testmod:lifecycle/dp_added` (stick → charcoal) | `lifecycle/extra_added` (bone → bone meal) | `crafttweaker:ct_added` (coal → diamond) | `athenaeum_lifecycle:kjs_added` (slime ball → emerald) |
| Explicit override of a derived id | `derived/minecraft/cooked_beef_…` → diamond | — | — | `derived/minecraft/dried_kelp_…` → feather |
| Cross-mod ordering | — | — | removes `cooked_mutton_…` **after** KubeJS rewrote it | rewrites `cooked_mutton_…` |

Files:
- data: `src/testmod/resources/data/...` and `src/testmod/resources/lifecycle_extra/`
- scripts: `src/lifecycle/crafttweaker/athenaeum_lifecycle.zs` and `src/lifecycle/kubejs/server_scripts/athenaeum_lifecycle.js`

The scripts are copied into the scenario's run folder by the `prepareLifecycleRun` task.

## 3. Checks (`LifecycleChecks`, shared by server and client)
1. **Mirror:** every campfire recipe has exactly one derived recipe whose input and result equal the source's *current* ones, unless an explicit recipe holds that id.
2. **No stale entries or duplicates:** every derived recipe's source still exists, and derived count = sources − explicit overrides.
3. **Scenario table:** the expectations in §2 for the installed mods (expected values follow the mods actually loaded). The declared scenario is cross-checked, so a misconfigured run fails.

Server GameTests (`LifecycleGameTests`, namespace `athenaeum_testmod`, also part of the plain `runGameTestServer`):

| Test | Covers |
|---|---|
| `lifecycleScenarioMatchesInstalledMods` | Run configuration |
| `lifecycleDerivedRecipesMirrorFinalState` | Checks 1–3 on the initial load |
| `lifecycleFailingProcessorIsRolledBack` | A processor that adds a recipe and then throws leaves no trace (`zz_rollback_probe`, which logs one expected ERROR per load) |
| `lifecycleReloadRecomputesDerivedRecipes` | Reload with the opt-in pack, then checks; reload without it, then checks. The recipe fingerprint must equal the starting one (no duplicates, nothing stale after a round trip; scripts re-applied) |

Client check (`LifecycleClientDriver` + test JEI plugin): the client creates a flat test world, then three phases run:
1. initial state;
2. after a reload **with** the opt-in pack;
3. after a reload **without** it.

In each phase it checks the synced client recipes with the same rules, and checks that JEI shows exactly the client's echo recipes (visibility). It writes `run/lifecycle-<s>/athenaeum-lifecycle/client-<s>.txt` and closes itself.

## 4. Running

```
gradlew runGameTestServer -Pathenaeum.lifecycle=none|crafttweaker|kubejs|both
gradlew runClient         -Pathenaeum.lifecycle=none|crafttweaker|kubejs|both   (automatic; add -Pathenaeum.lifecycle.manual=true to drive it yourself)
```
Or run everything with `tools\verify\verify-a1.ps1 -Steps lifecycle` (it also runs the client phase unless `client` is left out of `-Steps`).

Runtime-only test dependencies, versions in `gradle.properties`, never in the jar:

| Mod | Version | Maven |
|---|---|---|
| CraftTweaker Forge 1.20.1 | 14.0.59 (`curse.maven:crafttweaker-239197:6914010`) | cursemaven.com |
| KubeJS Forge | 2001.6.5-build.16 (`curse.maven:kubejs-238086:5853326`) | cursemaven.com |
| Rhino Forge | 2001.2.3-build.10 (`maven.modrinth:sk9knFPE:uNALdylI`) | api.modrinth.com/maven |
| architectury-forge | 9.2.14 | maven.architectury.dev |

The first run (2026-12-04) could not resolve KubeJS and Rhino from maven.saps.dev, or CraftTweaker's ZenCode build dependencies; `transitive = false` does not help, because fg.deobf resolves the original artifact separately. All three now come from artifacts without dependency metadata (Curse Maven / Modrinth).
| JEI | 15.20.0.130 (forge) | maven.blamejared.com |

## 5. Not covered here (by design)
- `/kubejs reload server_scripts` does not re-run the recipe event in KubeJS 2001, so recipes only change on `/reload`, which is covered.
- CraftTweaker has no recipe-only reload command; `/reload` is covered.
- The order relative to *other* mods that also post-process recipes at `LOWEST` is undefined (Forge orders same-priority listeners by registration). Athenaeum's own processors are ordered by id.

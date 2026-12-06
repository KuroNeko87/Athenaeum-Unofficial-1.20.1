# A5 plan: recipe infrastructure, progression and optional integrations

Status: **COMPLETE** (A5 closed 2026-12-05, audits/A5_AUDIT.md). **APPROVED** by KuroNeko87 on 2026-12-05 with D-A39–D-A45 and Pyrotech D-07, D-33, D-34 (drying rack port explicitly approved) and D-35, plus the refinements in §9. Progress: §10.
Roadmap row: ROADMAP §1 A5. Inputs: ARCHITECTURE §4.8–4.11, Pyrotech RECIPE_ARCHITECTURE, CRAFTTWEAKER_REFERENCE,
KUBEJS_REFERENCE, Pyrotech D-07 and D-22, Athenaeum D-A07, D-A14, D-A15, DOWNSTREAM_COVERAGE, and the 1.12 sources
(athenaeum-1.12 `integration.gamestages`, `util.RecipeHelper`, `recipe`, `integration.jei`; pyrotech-1.12 `tech.basic`).

## 0. Summary
A5 completes what the roadmap assigned to it, but builds only what a real consumer uses now:

| Area | Already done and verified (reused, not rebuilt) | New in A5 | First consumer |
|---|---|---|---|
| Lifecycle ordering | Post-processing hook after datapacks, KubeJS and CraftTweaker; rollback; reload round trip; 4 scenarios × server + client (D-A14, RECIPE_LIFECYCLE_TESTS) | Nothing new; the inheritance engine runs on this hook | — |
| Module gating | `athenaeum:module_enabled` conditions (A1) | — | — |
| Reload-safe caches | `DataReloads` generation counter and the ingredient-cache fix (A2.2) | `RecipeLookup` (input index per recipe type) built on it | crude rack recipe lookup |
| Optional mods | `IntegrationLoader` (A1) | GameStages adapter loaded through it | rack gating |
| Gating hook | `Interactable#canInteract` (server, A3), `canInteractClientHint` (A4) | `StageRequirement`, `StageProvider`, data-driven requirements, client sync | crude rack (`setGameStages` parity) |
| Data registries | — | `DataRegistry<T>`, minimal | stage requirements, inheritance rules |
| Derived recipes | Test-mod echo processor (fixture only) | Inheritance engine: rules, DAG, transitive, 1.12 ids | Pyrotech drying rack ← crude drying rack (D-34) |
| Scripting | Lifecycle fixtures for CraftTweaker and KubeJS | CraftTweaker: one generic stage binding in Athenaeum (D-A43); Pyrotech managers and typed 1.12 methods; KubeJS through data | crude rack 1.12 script surface |
| JEI | Test plugin and the JEI visibility check (lifecycle client) | Pyrotech categories; no Athenaeum JEI base yet (D-A44) | crude rack (and drying rack) categories |
| Codecs | Pyrotech's crude serializer | `RecipeJson` readers with errors naming recipe, field and value | Pyrotech serializers |

After A5 the **crude drying rack reaches full feature parity** with 1.12: gating, the complete script surface, JEI, and its recipes inheriting into the drying rack.

## 1. Upstream behaviour (1.12) and how A5 maps it
| 1.12 | Behaviour | A5 |
|---|---|---|
| `athenaeum.integration.gamestages.Stages` | Nested AND / OR / NOT over stage names; names lower-cased; `null` requirement = allowed | `StageRequirement`: same semantics and lower-casing; JSON codec; harness ports upstream `StagesTest` cases |
| `GameStages.allowed(player, stages)` and `ITileInteractable#allowInteractionWithPlayer` | Checked only `if (Loader.isModLoaded("gamestages"))`; without GameStages every player may interact | `Stages.allowed(player, requirement)`: no requirement, or no stage provider installed → **allowed** (1.12 behaviour). Server decides in `canInteract`; the client hint uses synced data |
| `ModuleTechBasicConfig.STAGES_DRYING_RACK_CRUDE` (`@Config.Ignore`) | Set **only** from CraftTweaker: `mods.pyrotech.CrudeDryingRack.setGameStages(ZenStages)` | Requirement keyed `pyrotech:crude_drying_rack`, from datapack JSON (new; also usable from KubeJS) **and** the same CraftTweaker call (kept for old scripts). Script settings are reset on every reload, so deleting the line takes effect on `/reload` (1.12 needed a restart) |
| `RecipeHelper.inherit(parent, from, to, transformer[, filter])` | Copies every recipe of one registry into another under `<source ns>:<parent>/<source path>`; chains (crude rack → drying rack → stone oven → brick oven) by inheriting from registries that already hold inherited recipes | Inheritance engine on the D-A14 hook: rules in code (transformer), switches and exclusions in data; **same id scheme**; chains through `transitive`; computed from the **final** recipe set on every load and reload (1.12 computed once, before CraftTweaker, a known quirk) |
| `DryingRackRecipesAdd.registerInheritedRecipes` + `INHERIT_CRUDE_DRYING_RACK_RECIPES`, `INHERITED_CRUDE_DRYING_RACK_RECIPE_DURATION_MODIFIER` | Crude rack recipes become drying-rack recipes, time × modifier | Pyrotech rule `crude_drying_rack → drying`, same two options in `pyrotech-server.toml` |
| `ZenCrudeDryingRack.addRecipe(name, output, input, time, [inherited=false])` | Script recipes are inherited only when asked | Typed method writes the same JSON the serializer reads, with `"inherit": false` unless `inherited` is true (D-35) |
| `removeRecipes(output)`, `removeAllRecipes()` | Remove by output / all | CraftTweaker 14 `IRecipeManager` provides `remove(output)`, `removeAll()`, `removeByName`, `removeByRegex`; typed aliases keep old scripts working |
| `setBiomeSpeed(speed, biome[s])` | Mutates the config map at script time | Script-time override layered over `BIOME_SPEEDS`, cleared on every reload (D-33) |
| JEI `JEIRecipeCategoryCrudeDryingRack` + `PyrotechRecipeCategory` base (Pyrotech's own) | Input, animated arrow, output; texture `jei9.png` | Pyrotech category on JEI 15; the base stays in Pyrotech as in 1.12 (D-A44); texture from the pinned upstream archive (KI-16 rule) |
| ZenDoc annotations and exporter (athenaeum-1.12 `tools`) | Generated CraftTweaker docs | Replaced by CraftTweaker 14's own `@Document` annotations on the consumer's classes; Athenaeum ships none |
| MTLib-era helpers (`RemoveAllRecipesAction` etc.) | Script actions on custom registries | Replaced natively by CraftTweaker 14 `IRecipeManager` / `IRuntimeAction` |
| `IRecipeSingleOutput`, `IRecipeSingleFluidOutput`, `CompoundIngredientPublic`, `IngredientFluidStack` | Remove-by-output and fluid ingredients | Not ported now: vanilla `getResultItem` serves remove-by-output; fluid ingredients come with their first consumer (soaking pot) |

## 2. Architecture
### 2.1 Athenaeum packages (new)
```
api.data          DataRegistry<T>: codec-validated JSON reload listener, one per type
api.stage         StageRequirement, Stages (allowed checks), StageProvider (SPI), StageRequirements (keyed data registry)
api.recipe        (exists) + RecipeLookup, RecipeJson
api.recipe.inherit InheritanceRule, RecipeInheritance (registration), InheritanceRules data
internal.stage    requirement sync packet (login + reload), provider selection
internal.recipe   (exists) + the inheritance processor (one IRecipePostProcessor)
integration.gamestages   GameStages adapter (loaded by IntegrationLoader only when GameStages is present)
integration.crafttweaker one Zen type + setter for stage requirements (D-A43), loaded only with CraftTweaker
```
Athenaeum still contains no Pyrotech, Artisan or Mortars gameplay; the A6 grep and API tiers stay in force.

### 2.2 `DataRegistry<T>` (minimal, D-A40)
- `DataRegistry.create(ownerModId, type, codec)` → a `SimpleJsonResourceReloadListener` under `data/<ns>/<owner>/<type>/`; entries keyed `<ns>:<path>`.
- Supported now: replace by id (normal datapack override), `"disabled": true`, errors naming file, id, field and value (bad entries are skipped and logged; the rest loads), a reload hook, and optional client sync.
- Script overrides: a per-reload overlay that scripting integrations write into; it is cleared at the start of every reload and applied over the data (data < scripts, like recipes).
- Deferred until a consumer needs them: merge semantics, removal lists, per-entry conditions beyond Forge's own.

### 2.3 Stages (D-A41, D-A42)
- **`StageRequirement`:** a stage name, or `{"all_of": [...]}`, `{"any_of": [...]}`, `{"not": ...}`, nested. The 1.12 AND / OR / NOT modes, with lower-casing.
- **`StageProvider`** (one active): `Set<String> stages(Player)`. Only the GameStages adapter ships. Without a provider, `Stages.allowed` returns true, so play is unchanged.
- **`StageRequirements`**: a `DataRegistry<StageRequirement>` at `data/<ns>/athenaeum/stage_requirements/<path>.json`, keyed by any id the consumer chooses (Pyrotech: device ids).
- **Server authority:** consumers call `Stages.allowed(player, StageRequirements.get(id))` inside `canInteract`, which runs on the server for every click and scroll (A3).
- **Client hint:** requirements are synced in one packet at login and after each reload. GameStages already syncs a player's stages to that player. With both, `canInteractClientHint` reproduces 1.12, where the ghost was hidden from players without the stage. Without GameStages nothing is sent.

### 2.4 Inheritance engine (D-A45)
- **Rule (code):** `RecipeInheritance.register(id, fromType, toType, transformer, options)`.
  - The transformer builds the target recipe from a source recipe, reading the consumer's own config, for example the duration modifier.
  - Options: `transitive` (also inherit recipes that are themselves inherited), `parent` (the 1.12 path segment), and a filter.
- **Switches (data):** `data/<ns>/athenaeum/recipe_inheritance/<rule path>.json` with `enabled` and `exclude` (source recipe ids). Defaults ship in the consumer's datapack. This is a `DataRegistry`.
- **Execution:** one post-processor on the D-A14 hook, after datapacks, KubeJS and CraftTweaker.
  - Rules are sorted topologically by type; a cycle rejects the rules involved, with an error.
  - Each derived recipe gets the 1.12 id `<source ns>:<parent>/<source path>`.
  - An existing id always wins (explicit recipes override derived ones; this is the A1 `add` contract).
  - A source recipe can opt out with a field its serializer reads (`"inherit": false`, D-35). The engine asks through the rule's filter; it does not parse JSON itself.
  - Rollback per processor (A1) also covers a failing rule.
- The test mod's echo processor moves onto the engine, so the existing lifecycle suite (4 scenarios × server + client) verifies the engine against final state, explicit overrides, reload round trips and JEI without new fixtures.

### 2.5 Recipe helpers (D-A39)
- **`RecipeLookup<R>`:** an index from item to candidate recipes for one recipe type. It is rebuilt lazily when `DataReloads` changes, on either side. The crude rack's recipe search moves onto it.
- **`RecipeJson`:** readers for ingredient, item result, positive/non-negative int and optional boolean. Their exceptions name the recipe id, the field and the value (Pyrotech brief §7.2).
- **Deferred with their first consumers** (DOWNSTREAM_COVERAGE design inputs stay valid): `FluidIngredient`, `CountedIngredient`, `WeightedResult`, `ChanceResult`, `TieredValues`, and recipe-side tool requirement + damage helper.
  - Their likely first consumers: soaking pot, compacting bin, pit kiln, chopping block / anvils, and Artisan Worktables / Advanced Mortars if authorized.

### 2.6 Scripting
- **CraftTweaker:** recipe types are already scriptable through CraftTweaker 14's generic `<recipetype:...>` managers once the consumer registers an `IRecipeManager`; Pyrotech does that.
  - **Athenaeum (D-A43):** one Zen type `mods.athenaeum.StageRequirement` (builders `all` / `any` / `not`), plus `mods.athenaeum.StageRequirements.set(id, requirement)` (implemented as `setRequirement`: `set` is a ZenCode keyword, D-A48) writing into the script overlay.
  - **Why in Athenaeum:** this is identical glue for every consumer (Pyrotech's 13 gated devices, Artisan Workstumps), the D-A07 exception condition.
  - **Pyrotech:** keeps its 1.12 names as thin aliases (`mods.pyrotech.CrudeDryingRack.setGameStages(...)`).
- **KubeJS:** no plugin.
  - Recipes: `event.custom({...})` / `event.remove({type: ...})`.
  - Stage requirements and inheritance switches: data files added with `ServerEvents.highPriorityData`.
  - Documented in KUBEJS_REFERENCE; covered by the lifecycle KubeJS scenario.
- **Reload:** every scripted override is rebuilt on `/reload`. The lifecycle suite checks this.

### 2.7 JEI (D-A44)
- Athenaeum adds no JEI classes in A5.
  - 1.12 Athenaeum's JEI code was plugin delegation only; JEI 15's `@JeiPlugin` makes that unnecessary.
  - 1.12's category base lived in Pyrotech.
- Pyrotech gets its own small category base (`PyrotechRecipeCategory`) and the crude rack and drying rack categories.
- A shared Athenaeum base is reconsidered when a second mod (Advanced Mortars or Artisan) needs the same thing.
- Inherited recipes appear automatically, because JEI reads the synced RecipeManager (already verified by the lifecycle client).

## 3. Pyrotech in A5
| Item | Detail |
|---|---|
| Crude rack gating (parity) | `canInteract` = module enabled **and** `Stages.allowed(player, pyrotech:crude_drying_rack)`; client hint from synced data. No requirement ships by default (1.12 default: none) |
| Script surface (parity) | `<recipetype:pyrotech:crude_drying>` manager; `mods.pyrotech.CrudeDryingRack`: `addRecipe(name, output, input, time[, inherited])`, `removeRecipes(output)`, `removeAllRecipes()`, `setGameStages(stages)`, `setBiomeSpeed(speed, biome)`, `setBiomeSpeed(speed, biomes[])` |
| JEI (parity) | Crude rack category: input, animated arrow, output, time tooltip, rack as catalyst; drying rack category likewise |
| Drying rack (D-34) | The 4-slot `pyrotech:drying_rack` on the existing `DryingRackBlockEntityBase`, its 1.12 config (speed 1.35, ladder, duration modifier, inheritance switches), A3 zones, A4 rendering, stages `pyrotech:drying_rack`, JEI. It is the inheritance engine's first real consumer |
| Recipe helpers | Crude serializer moves onto `RecipeJson`; lookup onto `RecipeLookup` |

## 4. Milestones
| # | Scope | Exit evidence |
|---|---|---|
| A5.1 | `DataRegistry<T>`, `RecipeJson`, `RecipeLookup`; Pyrotech crude rack moves onto them | Cloud harness (codec errors, lookup index, reload invalidation); GameTests: data replace, disabled, bad entry skipped with a named error, reload; Pyrotech 19 GameTests unchanged |
| A5.2 | `StageRequirement`, `Stages`, `StageProvider`, `StageRequirements` + sync; GameStages adapter; crude rack gating | Harness: upstream `StagesTest` cases + JSON round trip; GameTests through the vanilla click path with a test provider (allowed, refused with nothing changed, no provider = allowed, reload); one GameStages scenario (GameStages + Bookshelf at runtime only): adapter loads and reads real stages; every other scenario runs without GameStages |
| A5.3 | Inheritance engine; test-mod echo moved onto it; Pyrotech drying rack + rule crude → drying (D-34) | GameTests: DAG order, cycle rejected, transitive chain, explicit id wins, exclusion, `inherit: false`, disable switch, duration modifier; full lifecycle suite (4 scenarios × server + client) unchanged in outcome |
| A5.4 | CraftTweaker stage binding (Athenaeum); Pyrotech CraftTweaker managers and typed methods; KubeJS docs | Lifecycle scenarios extended: CraftTweaker sets a requirement, adds an inherited and a non-inherited recipe, removes by output, overrides a biome speed; KubeJS adds the same through data and `event.custom`; checks after load and after a reload round trip |
| A5.5 | Pyrotech JEI categories | Implemented as Pyrotech D-40. GameTests `JeiViewGameTests` (V6) check the displayed durations against an independent formula and a real rack's timer with non-default modifiers. The automatic JEI client check (verify step `pyrotech-jei`, 4 scenarios, the same title-screen world and `Screenshot.grab` approach as the Athenaeum lifecycle and scripted clients) compares JEI's content with the exact expected recipes through a config change, scripts, a test datapack, module off/on and reloads, and writes 4 screenshots per scenario. **Effective durations** (KuroNeko87, D-37): the label is the recipe's own `durationTicks()` with the current SERVER config modifiers; the environment (speed) is kept apart in the tooltip |
| A5.6 | Audit, full regression | `verify-a1.ps1` all steps (plus the new stage scenario); A5 audit; Pyrotech crude rack declared **full feature parity** |

Order rationale: data and lookup first (everything else uses them); stages next (they complete the rack's parity with the least risk); the engine before scripting (the `inherited` flag needs it); JEI last (it only displays what exists).

## 5. Testing strategy (verification policy)
- **Automated first:**
  - cloud harnesses for pure logic (requirements, codecs, rule ordering);
  - GameTests for server behaviour through the vanilla click path;
  - the existing lifecycle suite, extended rather than duplicated, for reload and scripting;
  - V8 for JEI counts.
- **Reused infrastructure:** verify-a1.ps1 steps, the lifecycle scenarios and their runtime-only dependency mechanism, the A3 GameTest helpers, the Pyrotech gametest source set.
- **New environment:** one scenario with GameStages (and its required Bookshelf) at runtime only, following the CraftTweaker and KubeJS pattern; never in the jar (verifyReleaseJar).
- **Manual:** none planned. A5 changes no rendering, and multiplayer behaviour is covered by the server-authority GameTests plus the sync packet test. A manual check happens only if an automated result is ambiguous.
- **Targeted runs during A5.1–A5.5; full regression only at A5.6.**

## 6. Deferred (recorded, not dropped)
- Codecs without a consumer yet: fluid ingredients, counted ingredients, weighted and chance results, tiered values, tool damage helper.
- Per-recipe stage requirements (1.12 worktable, pit burn, and others) arrive with those devices. `StageRequirement` is already the value type they will use.
- Stage gating for the other 12 gated Pyrotech devices: each lands with its device, as data plus one `canInteract` line.
- Cross-mod inheritance rules (vanilla smelting food → campfire, Farmer's Delight cutting → chopping) arrive with those devices.
- A shared JEI base in Athenaeum (D-A44), and providers other than GameStages (e.g. AStages): only on demand.
- `DataRegistry` merge and removal lists; consumer data types such as materials and fuels arrive with their content.

## 7. Decisions for approval
| ID | Decision | Recommendation |
|---|---|---|
| D-A39 | A5 builds helpers only for current consumers: `RecipeLookup`, `RecipeJson`; the other codecs are deferred (§2.5) | Approve |
| D-A40 | Minimal `DataRegistry<T>` (replace, disabled, named errors, reload hook, optional sync, script overlay) | Approve |
| D-A41 | `StageRequirement` JSON format (`all_of` / `any_of` / `not`, names lower-cased); missing requirement or missing provider = allowed (1.12) | Approve |
| D-A42 | Requirements are synced to clients (one packet at login and reload) so the hint matches 1.12; the server stays authoritative | Approve (the alternative is no sync: hints would show to players who will be refused) |
| D-A43 | Revisit D-A07: Athenaeum ships one generic CraftTweaker binding for stage requirements; recipe scripting stays with consumers; KubeJS through data | Approve |
| D-A44 | No Athenaeum JEI base in A5; Pyrotech owns its category base as in 1.12 | Approve |
| D-A45 | Inheritance: code rules plus data switches, the 1.12 id scheme `<source ns>:<parent>/<source path>`, existing id wins, transitive opt-in, final-state computation | Approve |
| Pyrotech D-07 | GameStages optional; device requirements as data plus the 1.12 CraftTweaker call (now concrete, §2.3) | Approve |
| Pyrotech D-33 | Crude rack script surface: typed 1.12 methods over the JSON serializer; `setBiomeSpeed` as a per-reload overlay on `BIOME_SPEEDS` | Approve |
| Pyrotech D-34 | Port the 4-slot drying rack in A5 as the inheritance engine's first consumer | Approve (the alternative is to defer the engine until the pit kiln / stone kiln pair, leaving A5 without a real consumer for it) |
| Pyrotech D-35 | Recipe field `"inherit"` (default true); 1.12-style script `addRecipe` writes `false` unless `inherited` is true | Approve |

## 8. Compatibility with A1–A4
- **A1:** the post-processing hook, rollback and ordering are unchanged; the engine is one more processor. The lifecycle suite is the regression guard.
- **A2:** `DataReloads` drives every cache; no new block-entity sync. The requirement packet uses the existing channel (protocol bump).
- **A3:** gating uses the existing `canInteract` path (clicks and scrolls, server re-check), so no interaction code changes.
- **A4:** the client hint (D-A38) gains real data; renderers are unchanged.
- **Downstream:** stages (Workstumps' AND/OR use), inheritance and `DataRegistry` are consumer-neutral. Advanced Mortars' per-tier recipe lists fit "station identity is data" (recipes or tags), which needs nothing new now.

## 9. Approval refinements (KuroNeko87, 2026-12-05)
| # | Refinement | How it is met |
|---|---|---|
| R1 | DataRegistry integrity: complete snapshots, deterministic precedence, missing vs disabled vs malformed, no silent unlock by malformed progression data, generic | A reload builds a pending state; scripts write into it; **one** immutable snapshot is published at LOWEST priority (before recipe post-processing), so readers never see a mix and a failed reload keeps the previous snapshot. Precedence: top-most pack file (whole file) < script overrides in call order; scripts reset every reload. States: no entry (absent), `DISABLED`, `MALFORMED` (unreadable JSON or codec failure, **kept** with an error naming registry, pack, file, id and value, logged at ERROR). **Error policy:** the registry never drops a malformed entry; consumers decide per type and document it. Progression data (A5.2) fails **closed**: a malformed requirement denies the device to everyone and is logged on every load |
| R2 | RecipeLookup: candidates only, all ingredient kinds, fallback, deterministic, final recipe set | Index keys only plain vanilla ingredients (items and tags, NBT-blind by design); compound, NBT and custom Forge ingredients and unlistable ones go to a fallback checked on every lookup; every candidate is matched with the real test; lowest recipe id wins; rebuilt after every data reload on either side (the counter moves after the whole reload, post-processing included) |
| R3 | Inheritance: 1.12 ids, explicit precedence, transitive, modifiers, per-recipe flags; same-id collisions; no stale or self-feeding results; removals; precedence of config, data and scripts | Implemented A5.3 (D-A46). **Final state:** the engine is the post-processor `athenaeum:recipe_inheritance`; it runs after datapacks, KubeJS, CraftTweaker and the publication of the switch registry, on a RecipeManager that is rebuilt from scratch on every load, so nothing derived survives a reload (no stale recipes) and a source changed or removed by a script changes or removes its derived recipes. **Order:** topological by type, ties by rule id; Tarjan SCC rejects cycles and self-loops (CYCLE), the rest still runs. Sources are visited by ascending id from a list fixed before the rule adds anything (no self-feeding). **Collisions:** an existing id always wins (explicit recipes, whatever their source); between rules the earlier rule in the order wins, the later one reports a collision; a rule whose own id function maps two sources to one id keeps the lowest source id. **Transitive** by default (1.12 chains), opt-out per rule. **Modifiers:** in the consumer's transformer (Pyrotech applies them at use, D-37). **Per-recipe flags:** the rule's filter (Pyrotech `"inherit"`, D-35). **Switch precedence:** consumer config switch (master off) > script override > datapack file; `{"disabled": true}` and `"enabled": false` switch off; a malformed switch fails closed (rule does not run). **Removal routes:** remove or change the source; `exclude` a source id or a derived id (datapack, KubeJS `highPriorityData`, script override of `RecipeInheritance.SWITCHES`); switch the rule off; give a recipe the derived id. **CraftTweaker / KubeJS removals:** both run before derivation (D-A14 order, verified A1), so removing a *derived* id from a script finds nothing; the routes above replace it. The 1.12-style output removal for derived recipes (`removeRecipes(output)` on the target device) is a consumer filter in A5.4, with lifecycle evidence then. **Report:** `RecipeInheritance.lastReport()` per rule (state, derived, kept explicit, collisions, excluded) for logs, tests and JEI. Evidence: InheritanceHarness 37/37 (cloud); test-mod fixtures (12 rules over 6 test types) checked by 4 GameTests and inside every lifecycle check (after load and after each reload of the round trip, all 4 scenarios). |
| R4 | Gating: optional GameStages, 1.12 default, server authority, sync after the final state, client cache cleared on disconnect, acquisition/removal/reload/adapter tests | `Stages.check` policy: no requirement or disabled → allowed; no provider → allowed (1.12); valid → the player's stages; malformed → **denied** while a provider is installed (fail closed), allowed without one (nothing is gated then). Server decides in `canInteract`. Sync on `OnDatapackSyncEvent` (join, and after `/reload` completes, so after publication); malformed travels as malformed; the client copy is replaced whole and cleared on `LoggingOut`. GameStages adapter bound by method handle to `GameStageHelper#hasStage(Player, String)` (no compile dependency), loaded via `IntegrationLoader` only when GameStages is present. Tests: harness, GameTests with an in-memory provider (acquire, remove, states, reload), Pyrotech rack GameTest, and verify step `stages` (V12) with real GameStages: `/gamestage add/remove`, hints, `/reload` sync |
| R5 | Scripting: method names and functions kept where practical; parity vs literal ZenScript compatibility; datapacks as the common representation with the same validation; reload; examples | Implemented A5.4 (D-A48, Pyrotech D-39). CraftTweaker: Athenaeum `mods.athenaeum.StageRequirement / StageRequirements / RecipeInheritance`; Pyrotech `mods.pyrotech.CrudeDryingRack`, `DryingRack`, `Stages` with the 1.12 names and arguments, plus `<recipetype:pyrotech:crude_drying|drying>` managers. Typed `addRecipe` builds the datapack JSON and reads it with the serializer (same validation). API parity, not literal ZenScript: ZenCode syntax, and stage arrays are typed (names or requirements). KubeJS: no plugin (`event.custom`, `highPriorityData`). Examples: Athenaeum docs/SCRIPTING.md, Pyrotech docs/SCRIPTING.md, RECIPE_ID_MIGRATION.md. Verified in lifecycle runs: Athenaeum (bindings on the test fixtures, 4 scenarios) and Pyrotech `pyrotech-lifecycle` (4 scenarios × full / reduced / none / full again through reloads). |
| R6 | JEI: Pyrotech-owned; identity and contents, not only counts; scripted screenshot if convenient; module visibility; inherited recipes after reload | Implemented A5.5 (Pyrotech D-40): `integration.jei` in Pyrotech (plugin, one category class for both racks, JEI-free `DryingRackJeiView`); no Athenaeum JEI code (D-A44). Optional JEI, checked by `JeiBoundaryHarness`. Content checked by identity (ids, order, input and output slots as JEI lays them out, durations, sources, tooltips, catalysts, no transfer) after each reload, with module `tech.basic` off and on; 4 screenshots per scenario. Device run 20261205-201655: PASS |
| R7 | Drying rack through shared infrastructure; independent slots; config, ladder, gating, inheritance, scripting; explicit parity gaps | Implemented A5.3 (Pyrotech D-34, D-37, D-38): `DryingRackBlockEntity` on the shared `DryingRackBlockEntityBase` (4 slots, per-slot timers), A3 zones (4 quadrants, top only), A4 display (1.12 transforms), stages `pyrotech:drying_rack`, 1.12 config, ladder, rule `pyrotech:crude_drying_rack_to_drying_rack`. No device code entered Athenaeum. Script surface: A5.4; JEI: A5.5; parity gaps: Pyrotech KNOWN_ISSUES KI-18. |
| R8 | Targeted tests, full regression at A5.6, no extra manual sessions, deferred items stay deferred, A1–A4 not reopened | Followed |

## 10. Progress
| # | State | Evidence |
|---|---|---|
| A5.1 | **complete** (accepted 2026-12-05; device run 20261205-142013) | `DataRegistry`/`DataEntry` (api.data), `DataRegistryImpl`/`DataRegistries` (internal.data), `RecipeJson`, `RecipeLookup` (api.recipe), `RecipeIndex` (internal.recipe); Pyrotech crude serializer on `RecipeJson`, lookup on `RecipeLookup`. Cloud: DataRecipeHarness 53/53, InteractionHarness 102/102, RenderHarness 45/45, ApiBoundary main 1343 + testmod 80. In-game fixtures added to the lifecycle checks (test registry with good / disabled / two malformed / pack override / stand-in script at LOW; echo `RecipeLookup` across the reload round trip). Device run pending |
| A5.2 | **complete** (accepted 2026-12-05; device runs 20261205-152648, -153137, -154226: V2 59/59, V6 20/20, V12 9/9 + 46/46) | Athenaeum: `api.stage` (`StageRequirement` + codec, `StageProvider`, `Stages` with `REQUIREMENTS`), `internal.stage` (packet, client copy, sync), `internal.integration.gamestages`, protocol 3. Test mod: gated slot, requirement fixtures (valid, nested, disabled, malformed, script-set), `StageGameTests` (3), scripted GameStages flow. Pyrotech: rack `canInteract` + `STAGE_KEY`, `rackStageGating`. Build: `-Pathenaeum.gamestages=true` (GameStages 15.0.2 + Bookshelf 20.2.13, runtime only). Cloud: StageHarness 22/22 (upstream StagesTest cases), DataRecipeHarness 53/53, earlier harnesses unchanged, ApiBoundary main 1477 + testmod 86. Device run pending |
| A5.3 | **complete** (device runs 20261205-164333: V2 63/63, lifecycle 4 × 63/63; 20261205-171351: V6 28/28, V6R) | Athenaeum: `api.recipe.inherit` (`InheritanceRule`, `InheritanceSwitch`, `RecipeInheritance` with `SWITCHES` and `lastReport`, `InheritanceReport`), `internal.recipe.InheritanceEngine` (post-processor `athenaeum:recipe_inheritance`). Test mod: echo spike moved onto the engine (same ids), 6 `TierRecipe` types, 12 rules, switch files, `InheritanceFixtures` + `InheritanceGameTests` (4), checks added to every lifecycle check. Pyrotech: `pyrotech:drying_rack` (block, block entity, `pyrotech:drying` recipe type, models, loot, crafting recipe), rule crude → drying, `pyrotech-common.toml`, drying-rack server config, 8 GameTests. Cloud: InheritanceHarness 37/37, javac 0 code warnings, ApiBoundary main 1615 + testmod 96 |
| A5.4 | **complete** (accepted 2026-12-05; run 20261205-183649 all PASS after the two fixes of run -181216: `setRequirement`, `RecipeIds.ORDER`) | Athenaeum: `integration.crafttweaker` (D-A48), `ScriptOverrides.pending`, lifecycle scripts extended (`exclude`, `setEnabled`, `StageRequirements.setRequirement`; KubeJS high-priority switch and requirement files) with scenario-aware checks + GameTest `inheritanceScriptBindings`; verify step `pyrotech-lifecycle`. Pyrotech: CraftTweaker surface, `BiomeSpeeds` registry, `DryingRackScriptRemovals`, `-Ppyrotech.lifecycle` scenarios with `ScriptingGameTests` (namespace `pyrotech_scripting`). Cloud: DataRecipeHarness 57/57, InheritanceHarness 37/37, StageHarness 22/22, ApiBoundary main 1626 + testmod 96, javac 0 code warnings |
| A5.5 | **complete** (accepted 2026-12-05, D-40 approved; runs 20261205-201655 and -202844; tooltip colour not confirmed on screen) | Pyrotech `integration.jei` (D-40), `JeiViewGameTests` (2), JEI client check (`gametest/jei`, test datapack `pyrotech_jei_pack`), `ScriptPhases` (shared with the scripting GameTest), restore script + `jei9.png`; Athenaeum: verify step `pyrotech-jei`, API_CONTRACTS §2.1 (final selection algorithm), InheritanceHarness 40/40 |
| A5.6 | **complete** (full regression 20261205-214528: no failures; audits/A5_AUDIT.md closed) | release-jar checks extended, V13 integration boundaries, contracts and examples consistent, crude rack full parity, KI-18 milestones |


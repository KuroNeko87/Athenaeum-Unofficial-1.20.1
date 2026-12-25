# Changelog (Athenaeum 1.20.1)

## [Unreleased]

## [1.20.1-1.2.0] – 2026-12-25 (built and verified; not yet tagged or published)
Minor release: additions and promotions, binary compatible with 1.0.0 and 1.1.0 (`apiCompatCheck` against both
baselines: 0 breaking changes). Mods built against 1.0.0 or 1.1.0 run unchanged. Consumer: Pyrotech M3.

### Added
- `api.inventory.DynamicItemHandler`: an observable item handler that adds slots when one past its end is written, for
  outputs whose number of distinct stacks is not known in advance (1.12 `DynamicStackHandler` and
  `LargeDynamicStackHandler`). `insert(ItemStack, simulate)` places a stack across the slots; the size and exact counts
  are saved (D-A68). GameTests `dynamic*`.
- `ObservableFluidTank` (D-A69): `addMutationListener` (gameplay notifications: each executed fill, drain or
  `setFluid` once, after the change, with the amount moved and whether it was internal; never for loads or client sync;
  reentrant changes are queued), `outsideFillIf` / `outsideDrainIf` (rules for outside access, which may read live
  state), `internal()` (the device's own access: capacity, validator and conservation kept, outside rules ignored; refused
  by `FluidAccess`), `isInternalView`, `loadFluid` (apply loaded or received contents without a mutation).
- `FluidAccess.fillIf(TagKey)`, `drainIf(TagKey)` and `inTag(TagKey)`: per-fluid rules from fluid tags, evaluated on
  every call so datapack reloads apply (D-A69).
- `api.interaction.FluidContainerInteraction` (D-A70): a zone action that empties a held fluid container into a
  device's fluid handler or fills it from it (vanilla buckets, modded buckets, Forge fluid containers; conservation,
  remainders, creative). Consumers add eligibility with `onlyIf` and react through the tank's listeners. GameTests
  `fluid*`.

### Changed
- **Promoted to stable (D-A69, D-A71):** `ObservableFluidTank`, `SyncedFluidTank`, `FluidAccess`, the `CapabilityLayout`
  fluid members, `LargeItemHandler` (+ `Limit`), `DynamicItemHandler`, `ZoneRenderer`, `ZoneRenderers` (including
  `ghost`). `LargeStacks` and `BlockEntitySync` stay experimental; no stable signature exposes them.
- `ObservableFluidTank` (formerly experimental): listeners are no longer told about a `setFluid` with identical
  contents; `drain(FluidStack, ...)` goes through `drain(int, ...)`, so outside drain rules cover both forms;
  `readFromNBT` and `SyncedFluidTank` load through `loadFluid`. Fill and drain results are unchanged.
- `SyncedItemHandler` saves, loads and syncs the grown slots of a `DynamicItemHandler`; indices from 4096 up are ignored.
  Fixed handlers and the wire format are unchanged.

### Documentation
- API contracts, developer guide (fluids, custom zone renderers by composition, dependency range from the release whose
  API is used), compatibility, migration table and roadmap updated; the example mod gains a water basin.

## [1.20.1-1.1.0] – 2026-12-07 (built and verified; not tagged or published)
Validated as release candidate `1.20.1-1.1.0-rc.1` (release regression 20261207-103913, production client check rows
1–18); the final artifacts differ from it only by the version (run 20261207-150148). Minor release: additions only, binary compatible with 1.0.0 (`apiCompatCheck` against the 1.0.0 baseline: 0 breaking
changes, 1 stable type added). Mods built against 1.0.0 run unchanged. First consumer: Pyrotech M2.1 (campfire).

### Added
- `api.inventory.LifoItemHandler` (**stable**): an ordered stack of single items for a campfire's logs and a slag pile's layers. `push`/`pop` for the owner; `IItemHandler` keeps Forge's per-slot contract (inserts only at the first empty slot, extracts only from the top, refuses other slots), so hoppers and pipes stack and unstack in LIFO order. Contract in the class javadoc; GameTests `lifo*` (ordering, per-slot contract and invalid indices, simulation, filter, full/empty, gaps and `compact`, notifications and sync deltas, persistence and drops, vanilla hoppers).
- `api.client.render.ZoneRenderers#ghost(MultiBufferSource)` (**experimental**, client only): wraps a buffer source so a custom `ZoneRenderer` draws its ghost preview in the same translucent style as the built-in item-slot ghost (`ghostStyle` client config). First use: Pyrotech's campfire log preview (D-A65).

### Build and verification (not shipped in the jar)
- API baselines: one file per release in `api/` (1.0.0 kept); `apiCompatCheck` checks against **every** kept baseline, so compatibility with 1.0.0 stays checked after later baselines are added (D-A67); `apiBaseline` writes the current release's file and refuses SNAPSHOT versions.
- Development JDK Temurin 17.0.21.1 (D-A63); targeted verification after 1.0.0 (D-A64); dependency-boundary rule for Forge's common-side client extension interfaces (D-A66); the final-release check derives Pyrotech's expected Athenaeum range from the version (D-A67).
- Version `1.20.1-1.1.0`.


## [1.20.1-1.0.0] – 2026-12-06 (published on GitHub, tag `v1.20.1-1.0.0`)
First stable release of Athenaeum Unofficial for Minecraft 1.20.1 / Forge 47.3+. Library for Forge mods: module toggles,
registration helpers, synced block entities, guarded capabilities and inventories, in-world interaction zones with
server-validated clicks and scrolls, item display rendering, recipe lookup, post-processing and inheritance, data
registries, progression stages, optional integrations (CraftTweaker, KubeJS, GameStages, JEI ordering, FTB Chunks,
Open Parties and Claims). Stable API frozen in `api/athenaeum-1.0.0.api`; experimental types marked (COMPATIBILITY.md).
Identical to the validated release candidate 1.20.1-1.0.0-rc.1 except for the version (A7.6). Known limitations:
KNOWN_ISSUES.md and docs/INTEGRATIONS.md. The entries below record how the release was built.

### A7.6 – Release audit, regression and 1.0.0 (2026-12-06)
- Full regression on rc.1 (run 20261206-165643, rerun 20261206-201511): candidate validated; examples, snippet check and artifact exclusion verified in the real build; audits/A7_AUDIT.md.
- Test fixes only: scripted client re-picks before reading the crosshair target; perf alarm text. AKI-24 and AKI-25 record two development-environment incidents.
- Repository URL, issue tracker and mod description updated before the candidate regression; version set to 1.20.1-1.0.0.
### A7.4 and A7.5 – Consumer documentation and Pyrotech transition review (2026-12-06; cloud-verified)
- docs/DEVELOPER_GUIDE.md: setup and every part of the API, quoting a compiled example mod (`src/examples`, never distributed); `exampleSnippetCheck` in `check` keeps the guide equal to the sources (D-A58).
- docs/INTEGRATIONS.md (tested versions, unsupported claim mods, user-facing limitations) and docs/MIGRATING_FROM_1.12.md (concepts and all 201 classes of Athenaeum 1.12.2); README links them.
- Every Athenaeum 1.12 class has a disposition (`audit/ath_status.csv`); five gaps remain for post-1.0 minor releases, each with its first Pyrotech consumer (ROADMAP §2). No code change to the library.
- Production client check of rc.1 passed (D-A60), completing A7.3.

### A7.3 – Release-candidate validation tooling (2026-12-06)
- Verify step `rc`: every Pyrotech check against the published release-candidate jar instead of the sibling project.
- Verify step `clean-server`: production servers from the official Forge installer with only release jars (three mod sets).
- `tools/release/prepare-prism-instance.ps1` and docs/release/PRODUCTION_CLIENT_CHECK.md for the single production-client session.

### Publication preparation (2026-12-06)
- README added (installation, credits, licence). Published files name only KuroNeko87 and the upstream author; private development notes are kept out of the repository.
- No JDK path committed in either project.

### A7.2 – Release artifacts (2026-12-06; cloud-verified)
- Version `1.20.1-1.0.0-rc.1` (first release candidate line, D-A55).
- Build produces the jar, a sources jar, a javadoc jar (public tiers only) and a POM without dependencies; `releaseArtifacts` adds build/release with SHA256SUMS and SHA512SUMS and a file-based Maven repository in build/repo (D-A57).
- Archives are built with reproducible settings (no timestamps, stable order; javadoc `-notimestamp`); verify step `release` builds twice and reports byte-identical and normalized-equivalent artifacts separately (D-A59).
- LICENSE now holds the full Apache License 2.0 text (it held only the boilerplate notice); LICENSE and NOTICE in every jar; `licenseHeaderCheck` enforces the modification notice (added to `PartialBlocks`).
- `org.gradle.java.home` removed from gradle.properties (machine-specific); docs/RELEASING.md describes the toolchain.

### A7.1 – API freeze for 1.0.0 (2026-12-06; cloud-verified)
- Tiers at the freeze (D-A56): experimental: `SyncedFluidTank`, `FluidAccess`, `ObservableFluidTank`, the `CapabilityLayout` fluid members, `LargeItemHandler`, `LargeStacks`, `ZoneRenderer`, `ZoneRenderers`, `BlockEntitySync`; `DataRegistry`, `DataRegistry.Snapshot`, `DataRegistry.ScriptOverrides` are `@ApiStatus.NonExtendable`. No behaviour changed.
- docs/COMPATIBILITY.md: versioning (verified Forge and Gradle ordering), tiers, structural and behavioural obligations, deprecation (D-A55).
- `apiCompatCheck` in `check`: structural comparison with the committed baseline `api/athenaeum-1.0.0.api`, exposure check, deliberate-break self-test (`tools/apicompat`, build tooling only). `gradlew apiBaseline` rewrites the baseline at a release.

### A6.6 – A6 closed (2026-12-06)
- Full regression 20261206-031727 (every step, both projects): 44/45; C-openpac failed in the login handshake (environmental) and passed on rerun 20261206-115506. Audit: docs/audits/A6_AUDIT.md.
- Flan support dropped (D-A52 amendment): supported claim mods are FTB Chunks and Open Parties and Claims; Flan and Cadmus get the startup warning.

### A6.5 – Scroll protection for claim mods (2026-12-06; device-verified, run 20261206-024514)
- Scroll interactions are now checked against FTB Chunks and Open Parties and Claims through their own APIs before they run (D-A52); all installed ones must allow; fail closed when an adapter cannot bind or a check fails (errors logged at most once a minute per mod). Right clicks are unchanged. Startup log lists the active checks; Cadmus and Flan (not supported) get a warning recommending `interaction.allow_scroll_interactions = false`. docs/PROTECTION.md.
- Adapters are internal and bound by reflection: no compile-time dependency, nothing bundled (release-jar check extended).
- Verify step `claims` (one scripted scenario per claim mod) and `tools/harness/ScrollProtectionHarness`.
- AKI-19: the quantity text's translucent box is drawn depth-tested in front of the stored item, so the item no longer covers it (the box is no longer seen through blocks; the digit still is). Screenshot-verified (AKI-19 resolved).
- Shader-pack limitations documented (AKI-23); `interaction.ghost_style = TRANSLUCENT` is the fallback for the ghost.
### A6.4 – Performance measurement (2026-12-06; device-verified, run 20261206-014908, baseline recorded)
- Verify step `perf` (D-A51): a dedicated perf server with one client measures tick time (no synced block entities, 500 idle, 500 changing once a second), delta traffic as sent and as received, the initial-sync payload, reload and inheritance time, and `RecipeLookup` index construction and steady-state lookups over a generated datapack of 10,000 recipes (5,000 inherited along two chained rules), loaded once cold at server start before the client joins. Warm-up and three repeated windows; the report records machine, JVM and workload. The first complete run becomes the machine's baseline; later runs raise an alarm above +50 %. Frame time stays informational (vsync off, no frame cap).
- Internal measurement counters: delta packets and bytes sent per receiving player (`SyncTracker`) and received (`ClientSyncHandler`); duration of the last recipe post-processing run.
### A6.3 – Multiplayer and dedicated-server checks (2026-12-06; device-verified, runs 20261205-235618, 20261206-002027, 20261206-004942)
- Observer client (D-A54): `-Pathenaeum.scripted=observer` runs a second scripted client (`ScriptedObserverClient`, user `ScriptedObs`) that joins the scripted server late and checks what it receives itself on a synced display shelf: the full state on join, the actor's insert as a delta, the chunk unloading out of range, the current state on re-entry, and (with GameStages) its own hint decision while the actor holds the stage. Server barriers (`/athenaeum_scripted barrier`) synchronize the two clients; verify V10O and V12O.
- Verify `server` step: one dedicated server per project with CraftTweaker, KubeJS, GameStages and JEI at once (V3A, V7A); `-Pathenaeum.gamestages` now also combines with `-Pathenaeum.lifecycle`.
- Verify `pyrotech-scripted` step: Pyrotech's scripted ladder climb (P-ladder).
- The scripted client builds' project caches are brought up to date before any game starts, so no client launch recompiles while another game runs from the same class folders.
- Scripted clients turn off pause-on-lost-focus (several game windows take focus from each other); server CHECK lines are also read from the log archived at midnight.
### A6.2 – API documentation and contracts (2026-12-05; device-verified, run 20261205-233805)
- Every public and protected member of `api.*` and `integration.*` has javadoc stating its contract (side, lifecycle, mutation, ownership where relevant); framework callbacks are marked "implement, do not call".
- New Gradle task `apiDocCheck` (part of `check` and `build`; verify V1): runs the toolchain javadoc with doclint and fails on any member without a comment or any javadoc error; other doclint warnings are counted in `build/reports/apiDocCheck.txt`.
- docs/API_CONTRACTS.md §2 covers every public type, with "Ownership and mutation" and "Verified by" columns.
- New harness checks for documented contracts: `ItemFilter.any/none/of` on the empty stack, listener behaviour on NBT load (item handler silent, fluid tank notifies because Forge routes `readFromNBT` through `setFluid`), `Transform.scale` replaces factors, `DisplayTransform.constant`.
- `Stages.Decision` constants documented one per line (no behaviour change).
### A6.1 – Consumer independence and API review (2026-12-05; device-verified, run 20261205-225115)
- `tools/harness/DependencyBoundaryHarness` (verify step V14): Athenaeum's classes and release jar depend only on the platform, itself and (in integration packages) their optional mod; client types only in client packages; no consumer registry ids; consumers use no `internal` package.
- Release jar: resources only in the `athenaeum` namespace; no mandatory dependency except Forge and Minecraft.
- `tools/harness/ApiUsageReport` and docs/API_USAGE.md; review in docs/audits/A6_API_REVIEW.md. `DataEntry.present/disabled/malformed`, the `InteractionEvent` constructor and `StageRequirement.RequirementCodec` are now `@ApiStatus.Internal`.
- API javadoc and SCRIPTING.md examples use neutral ids (`examplemod:`).
### A5.6 – Closing audit (2026-12-05; full regression 20261205-214528, no failures) – A5 closed
- Release-jar checks also reject bundled optional dependencies and nested jars.
- `tools/harness/IntegrationBoundaryHarness` and verify step V13: JEI and CraftTweaker types stay in their integration packages; no GameStages or KubeJS types.
- Docs made consistent with the implemented contracts (ARCHITECTURE §4.8–5 as built, D-A40/D-A43 notes, SCRIPTING); audits/A5_AUDIT.md.
### A5.5 – JEI (2026-12-05; device-verified, run 20261205-201655; accepted)
- No Athenaeum JEI code (D-A44): Pyrotech owns its categories.
- docs/API_CONTRACTS.md §2.1: the final recipe-selection algorithm (`RecipeLookup` with `RecipeIds.ORDER`), including how `:` orders against other id characters.
- `verify-a1.ps1`: step `pyrotech-jei` (Pyrotech's automatic JEI client check, 4 scenarios, screenshots).
- Recorded: the isolated JVM crash of run 20261205-181216 (Pyrotech KI-19), not reproduced.
### A5.4 – Scripting (2026-12-05; device-verified, run 20261205-183649; accepted)
- CraftTweaker bindings (only with CraftTweaker): `mods.athenaeum.StageRequirement` (`stage`, `all`, `any`, `not`), `mods.athenaeum.StageRequirements` (`setRequirement`, `disable`, `revert`; `set` is a ZenCode keyword), `mods.athenaeum.RecipeInheritance` (`exclude`, `setEnabled`, `revert`). Rebuilt on every `/reload`.
- "Lowest recipe id" is now the full id text `namespace:path` everywhere (`RecipeIds.ORDER`: recipe selection, inheritance order); before, recipe selection used Minecraft's path-first `ResourceLocation` order (D-A47).
- `DataRegistry.ScriptOverrides.pending(id)`: the entry as it stands while data loads, for scripts that add to an entry.
- docs/SCRIPTING.md: datapack, KubeJS and CraftTweaker examples for stage requirements and inheritance control; replacement by id versus selection by id.
### A5.3 – Recipe inheritance (2026-12-05; verified in runs 20261205-164333 and -171351)
- `api.recipe.inherit`: `InheritanceRule` (from type, to type, transformer, 1.12 `parent` id segment or own id function, filter, config switch, transitive), `RecipeInheritance` (registration, `SWITCHES` data registry at `data/<ns>/athenaeum/recipe_inheritance/`, `lastReport()`), `InheritanceSwitch` (`enabled`, `exclude`; unknown keys are errors), `InheritanceReport`.
- Engine (post-processor `athenaeum:recipe_inheritance`): runs on the final recipe set after datapacks, KubeJS and CraftTweaker; topological order with cycles rejected; existing ids win; earlier rule wins a collision; a failing rule adds nothing and the others still run; rebuilt from scratch on every reload.
- `RecipeLookup`: the lowest-id rule for overlapping recipes is documented (D-A47).
### A5.2 – Progression gating (2026-12-05; verified in runs 20261205-152648, -153137 and -154226)
- `api.stage`: `StageRequirement` (1.12 AND / OR / NOT, lower-cased names; JSON `"stage"`, `all_of`, `any_of`, `not`), `StageProvider`, `Stages` (checks and the `athenaeum:stage_requirements` data registry at `data/<ns>/athenaeum/stage_requirements/`).
- Policy: no requirement or GameStages absent → allowed (1.12); a malformed requirement denies everyone while GameStages is installed (never silently unlocks). The server decides; clients get the final requirements after login and every reload for display hints, and drop them when leaving a world.
- GameStages adapter (optional, no compile-time dependency); network protocol 3.

### A5.1 – Data registries and recipe helpers (2026-12-05; verified in run 20261205-142013)
- `api.data.DataRegistry`: datapack-driven registries (`data/<ns>/<owner>/<type>/`), validated by a codec. Each reload publishes one complete snapshot after datapacks and scripts; script overrides (set, set from JSON, disable, revert) apply over the top-most pack file and reset on every reload. Entries are present, disabled (`{"disabled": true}`) or malformed (kept with a named error, never treated as missing).
- `api.recipe.RecipeJson`: serializer readers whose errors name the recipe, the field and the value.
- `api.recipe.RecipeLookup`: indexed recipe search for one input; real ingredient matching (tags, compound, NBT and custom ingredients), lowest recipe id wins, rebuilt after every reload.

### A4 – Rendering (closed 2026-12-05; verified: full regression, scripted screenshots, manual session)
- `api.render`: immutable `Transform` (translate → rotate → scale, as 1.12), `DisplayTransform`, `ProgressParticles` (1.12 recipe-progress particles, client only). `ItemSlotInteraction` gains display data (`display(...)`, `textOffset(...)`); `ZoneSpace.renderYawDegrees`.
- `api.client.render`: one generic `InteractableRenderer` for every interactable block entity (`InteractableRenderer.register(event, type)`), per-interaction `ZoneRenderer`s looked up by `ZoneRenderers` (exact class, nearest superclass, or nothing). Built in: item slots draw their item, the 1.12 ghost of the held or stored item on the targeted block, and the stack size while sneaking.
- `Interactable#canInteractClientHint`: advisory client check for hints; the server stays authoritative.
- Client options in `athenaeum-client.toml`: `interaction.always_show_quantities`, `interaction.show_all_zone_bounds` (green outlines of every crossed zone), `interaction.ghost_style` (ADDITIVE / TRANSLUCENT).
- **Test mod:** `display_shelf` (4 synced slots drawn by the generic renderer). Scripted client: renderer and sync checks, six screenshots, render-error scan, frame-time probe (new check V11).
- **Harness:** `RenderHarness` 45 checks.
- Ghost drawn at full additive strength, as 1.12 actually did (its 0.2 colour was overridden by per-vertex alpha); at 0.2 the glow over a stored item was invisible (manual session).
- Test fix: the scroll GameTest no longer toggles the saved config value (it could leave `false` saved in a run folder).
- Fix found in the screenshot review of run 20261205-015953: the quantity text is drawn after the level, so items no longer cover it. Test arena moved to the world surface (it was unlit at y 200).

### A3 closed (2026-12-05)
- Full regression run 20261205-003310: 18/18 PASS. Audit: docs/audits/A3_AUDIT.md.

### A3.4 – Zone outlines and scripted client (2026-12-05; verified, run 20261205-001608)
- Client outline of the zone under the crosshair (the server's first candidate); option `interaction.show_zone_outlines` in `athenaeum-client.toml`.
- Verification: new step `scripted` (V10): a dedicated test server plus one scripted client exercise right clicks and sneak + scroll through the real client and network paths; the server judges the results.

### A3.3 – Scroll interactions (2026-12-04; verified in game, run 20261205-000108)
- Sneak + mouse wheel over a zone inserts or takes one item (1.12). The client sends a request and cancels the wheel only when a zone reacts to that scroll; the server re-checks everything: sneaking, rate limit (4 per tick), reach, loaded chunk, block identity, hit point, obstruction, spawn protection, `canInteract`, cooldown, `InteractionEvent`.
- Channel protocol "2". New option `interaction.allow_scroll_interactions` in `athenaeum-common.toml` (D-A32: scroll is not seen by protection mods that only listen to Forge's `RightClickBlock`).
- **Test mod:** 3 GameTests with valid and hostile requests, rate limit and cleanup, event cancellation and the switch. **Harness:** packet round trip (102 checks in total).

### A3.2 – Item-slot interaction (2026-12-04; verified in game, run 20261204-234845)
- `api.interaction.ItemSlotInteraction`: 1.12 `InteractionItemStack` behaviour (extract to inventory or drop on top, partial insertion, insertion index across handlers, validator, scroll ±1 with inventory search, sounds, callbacks) with a per-consumer `CreativePolicy`.
- Fix over 1.12: no success and no `onInsert` call when a scroll insertion moved nothing; callbacks always carry the transferred quantity.
- **Test mod:** slot and tool test blocks share one block class (factory); 7 GameTests including a 300-step conservation run and a custom tool interaction without a library class.

### A3.1 – Interaction core (2026-12-04; verified in game, run 20261204-233313)
- `api.interaction`: click zones for block entities (`Interactable`, `InteractionLayout`, `InteractionZone`, `Interaction`, `InteractionContext`, `InteractionType`), `Interactions.use` for `Block#use`, `Interactions.trace/pick`, `ZoneSpace`, and the cancellable `InteractionEvent`.
- Server-authoritative: the ray runs from the server-side eye through the validated hit point; reach, spawn protection/world border, hit point, obstruction, block identity and block-entity validity are checked before any zone runs (D-A25).
- 1.12 click behaviour kept: an interactable block consumes the right click (arm swing, no item placed against it); sneak + held item still places the item (D-A26). Optional geometric fall-through per layout.
- Deterministic zone order (priority, distance, declaration order) and defined result semantics (D-A31).
- **Test mod:** `interaction_test_block` (eight zone scenarios) and 8 GameTests through the vanilla click path. **Harness:** `InteractionHarness` (93 checks, including equivalence with the 1.12 rotation and with vanilla `AABB#clip`).

### A2.2 – Capabilities and inventories (2026-12-04; cloud-checked, in-game verification pending)
- `api.capability`:
  - `CapabilityLayout` (per-face `ItemAccess`/`FluidAccess`, relative or absolute faces, explicit unsided entry) and `ManagedCapabilities`;
  - stale references are inert after removal, chunk unload, rotation or module disable;
  - server-authoritative; oversized stacks never exposed by default.
- `api.inventory`:
  - `FilteredItemHandler`, `ItemFilter` (item, tag, ingredient, NBT, predicate, dynamic, reload-aware cache);
  - `LargeItemHandler`, `LargeStacks` (count-safe NBT/network, 1.12 `CountLarge` key);
  - `CombinedItemHandler` (fixed layout, locked dead constituents), `ItemHandlers.dropContents`.
- `ObservableItemHandler` gets a slot-limit constructor. `SyncedItemHandler` is now count-safe for any stack size.
- `api.reload.DataReloads`: a generation counter for caches derived from tags/recipes.
- Debug commands: `/athenaeum sync_stats` (server, ops: tracked block entities per level, deltas sent) and `/athenaeum_client inspect` (client: its copy of the looked-at block entity's synced data).
- Fix (run 20261204-122657): ingredients follow tag reloads. Forge 47 never invalidates them; Athenaeum now does, on every tag update.
- `SyncedBlockEntity.exposeCapabilities`.
- **Test mod:**
  - capability test block;
  - 11 capability + 5 inventory GameTests (real hopper automation, real chunk unload/reload, datapack-reload filter check, two-run restart check);
  - client large-stack sync check.
- **Verify script:** V2R/V6R restart runs, Pyrotech GameTest result in V6, registry-warning counts.

### A2.1 – Block-entity data core (2026-12-04; verified in game, run 20261204-111320)
- `api.inventory`: `ObservableItemHandler`, `ObservableFluidTank`.
- `api.blockentity`:
  - `SyncedBlockEntity`, `ISyncedDataHost`, `BlockEntitySync`;
  - per-level sync tracker with explicit release (upstream #8 leak fix);
  - `athenaeum:main` network channel.
- `api.blockentity.data`: `SyncedDataSet` with boolean, int, float (epsilon), string, enum, item stack, item handler (per-slot deltas) and fluid tank entries.
- **Test mod:** synced test block, 8 GameTests, and client delivery checks (full + delta).

### A1 closed (2026-12-04)
- Verification run 20261204-103338: all 17 checks pass. D-A14 verified, and `api.recipe` is now stable.
- Lifecycle test dependencies come from Curse Maven (CraftTweaker, KubeJS) and Modrinth (Rhino).
- Verification output moved out of `build/`.

### A1 review round (2026-12-04): verification tooling, lifecycle suite, API tiers
- **Approvals recorded:** D-A12, D-A13, D-A15 and Pyrotech D-24 approved; D-A14 provisional until the lifecycle suite passes.
- **Recipe hook (still experimental):** the context is an interface, and a failing processor's changes are rolled back.
- **API tiers** (`@ApiStatus` + `package-info.java` everywhere) and the `ModuleConditions` datagen factory; contracts in API_CONTRACTS.md; enforced by `ApiBoundaryHarness`.
- **Recipe-lifecycle suite:** fixtures for datapacks, an opt-in reload pack, CraftTweaker and KubeJS, plus 4 lifecycle GameTests and a client/JEI driver. Run with `-Pathenaeum.lifecycle=none|crafttweaker|kubejs|both`.
- **Release checks:** `verifyReleaseJar` in `build`; `tools/verify/verify-a1.ps1` (one-command verification with a summary report).
- **Docs:** DOWNSTREAM_COVERAGE.md (Artisan Worktables 1.12/1.16, Advanced Mortars embedded lib; generated) and A2_PLAN.md. The GUI library is kept as the A8 candidate.

### A1 – Foundation & module infrastructure (2026-12-04; code complete, awaiting Gradle/GameTest run)
- ForgeGradle 6 project (Forge 47.3.0, official mappings, Gradle 8.8, JDK 17). Works standalone and as Pyrotech's `:athenaeum` subproject.
- Identity: mod id `athenaeum`, display name "Athenaeum Unofficial", package `com.kuroneko87.athenaeum`.
- Modules: `IModule`, `ModuleSpec`, `ModuleManager` (config section, dependency validation, cycle detection) and the `athenaeum:module_enabled` recipe and loot conditions.
- `RegistryBundle`, `IntegrationLoader`, and `PartialBlocks` (replaces 1.12 `BlockPartialBase`).
- Recipe post-processing hook (`RecipePostProcessors`). It runs after datapacks, KubeJS and CraftTweaker; explicit recipes win over derived ones.
- `athenaeum_testmod` source set with 10 GameTests; plain-Java harnesses in `tools/harness`.
- Audit fixes: `Module`→`ModuleSpec` rename, NPE-safe module lookup, JEI version range, GameTest template size, neutral javadoc ids, NOTICE title.

### A0 – Upstream comparison, licensing, API audit & architecture (2026-12-03)
- Pinned upstream 1.12.2 (`7b7ab6a`), 1.14-dev (`a9f46c4`), 1.16.4 (`34442ed`, tag 2.0.1); all Apache-2.0.
- Class-level (201) and method-level (657) inventory with Pyrotech and downstream usage, 1.14/1.16 counterparts, and classification.
- Architecture, Gradle strategy, roadmap (A0–A7, coordinated with Pyrotech), decision log.
- No code yet.

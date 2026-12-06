# Athenaeum 1.20.1: Modern Architecture

Status: A0 design; **A1 implemented** (2026-12-04). The A1 sections (§0, §4.0–§4.2a) describe what is built; later sections are still the plan. Decisions are D-Axx in DECISION_LOG.md.

## 0. As built (A1)
```
com.kuroneko87.athenaeum
├── Athenaeum, AthenaeumConfig                  @Mod entry; COMMON config ([diagnostics])
├── api/module/    IModule, ModuleSpec, ModuleManager, ModuleConditions
├── api/registry/  RegistryBundle
├── api/integration/ IIntegrationPlugin, IntegrationContext, IntegrationLoader
├── api/recipe/    IRecipePostProcessor, RecipePostProcessors, RecipePostProcessContext (interface)   [experimental]
├── api/block/     PartialBlocks
└── internal/      AthenaeumRegistries, module/ModuleEnabledCondition (+LootCondition),
                   recipe/RecipePostProcessingListener + RecipePostProcessContextImpl (checkpoint/rollback)   [internal]
src/testmod (dev only, never published): athenaeum_testmod = echo recipe type, campfire→echo post-processor,
  rollback probe, gated data, lifecycle fixtures + opt-in pack, 14 GameTests, client/JEI lifecycle driver
Tiers and contracts: API_CONTRACTS.md (D-A16). Downstream design constraints: DOWNSTREAM_COVERAGE.md §1.
```

## 1. Targets & identity
| Item | Value |
|---|---|
| Minecraft / Forge / Java | 1.20.1 / 47.3.0 / 17, identical to Pyrotech (shared `gradle.properties` values, see GRADLE_STRATEGY.md) |
| Mappings | Official Mojang (Parchment optional, same for both projects) |
| Mod ID | `athenaeum` (D-A01, approved) · display name "Athenaeum Unofficial" |
| Root package | `com.kuroneko87.athenaeum` (D-A02) |
| Mandatory deps | Forge only |
| Optional deps | JEI, GameStages (thin adapters only, see §5) |
| Dependency direction | Athenaeum → Forge. **Never** Athenaeum → Pyrotech. Enforced by build (Athenaeum's Gradle project has no Pyrotech dependency) and by a CI grep for `com.kuroneko87.pyrotech` imports and `"pyrotech"` string literals in Athenaeum sources (A6; provenance comments that cite 1.12 Pyrotech usage are allowed) |

## 2. Design principles
1. **Capability over signature:** keep every *capability* Pyrotech and the surveyed downstream mods use, but let 1.20.1 idioms win when an old signature conflicts with sound design (brief §4).
2. **Transitional API where it is cheap:** for subsystems upstream already ported to 1.16 (tile sync, inventory, packets), keep the 1.16 class names and method shapes so 1.12/1.16-era downstream code ports by moving imports and making small edits. Elsewhere there are no compatibility shims for removed Minecraft concepts (metadata, ore dictionary, registry strategies).
3. **Generic only:** nothing gameplay-specific. Pyrotech concepts (kilns, bellows, slag…) never appear in Athenaeum. Validated by A6 review plus the "second consumer" test (§7).
4. **Server authority:** every interaction is resolved and validated on the logical server. Clients only predict visuals.
5. **Side safety:** all client code under `client` sub-packages, registered through `@Mod.EventBusSubscriber(value = Dist.CLIENT)` / `DistExecutor`. A dedicated-server boot is part of every milestone gate.

## 3. Package layout (single mod jar)

```
com.kuroneko87.athenaeum
├── Athenaeum                         @Mod entry; config; network channel; internal services
├── api/                              stable public API (semver-governed)
│   ├── interaction/                  IInteraction, InteractionZone, InteractionContext, InteractionType, IInteractable*, results
│   ├── sync/                         ITileData, ITileDataService (1.16 shape), SyncedField helpers
│   ├── inventory/                    IObservableStackHandler, IObservableFluidTank (1.16 shape)
│   ├── network/                      IPacketService (1.16 shape) + MessageBase
│   ├── module/                       IModule, ModuleManager facade, feature conditions
│   ├── data/                         DataRegistry<T> (reloadable JSON registries), codecs
│   ├── recipe/                       codecs (FluidIngredient, CountedIngredient, WeightedResult, ChanceResult, TieredValues), inheritance API
│   └── stage/                        StageRequirement (from 1.12 Stages and/or trees) + IStageProvider
├── interaction/                      implementation: zone ray-tracer, dispatcher, cooldowns, scroll handling, packets
├── sync/  inventory/  network/       implementations (ported from 1.16, fixes from 1.12 applied)
├── module/                           config-driven module toggles, recipe/loot/biome-modifier conditions
├── data/                             reload listener plumbing, client sync of data registries
├── recipe/                           inheritance engine (from util.RecipeHelper.inherit), RecipeManager post-processing hook
├── render/ (client)                  BER helpers: Transform, item/fluid rendering, count text, additive "ghost" pass, highlight outlines
├── util/                             preserved utilities (StackHelper, BlockHelper, RandomHelper, WeightedPicker, TickCounter, AABB/Facing helpers, …)
└── integration/                      optional: jei/, gamestages/ – loaded only when the mod is present
```

## 4. Subsystem designs

### 4.0 Small A1 APIs
- **Integration loader:** `IntegrationLoader.create(owner).add(targetModId, pluginClassName[, enabled]).load(modBus)` instantiates `IIntegrationPlugin` classes by name *only* when the target mod is loaded (so optional APIs are never class-loaded otherwise), logs and skips failures, and returns the loaded target ids.
- **Partial blocks:** `PartialBlocks.properties(props)` replaces 1.12 `BlockPartialBase` (D-A13).
- **Recipe post-processing (§4.2a):** see below.

### 4.1 Module management (A1)
The 1.12 `ModuleBase` routed 27 FML lifecycle events and owned a `Registry`. In 1.20.1, lifecycle and registration are handled natively by Forge event buses and `DeferredRegister`. Athenaeum keeps what is still valuable:
- `IModule` with `id`, `enabledByDefault`, `dependencies` (module→module) and `description`; `ModuleSpec` is the record implementation (`ModuleSpec.of("x").dependsOn("y").disabledByDefault().describedAs("…")`). *As built:* no lifecycle hooks at all (D-A05): mods subscribe to Forge buses themselves.
- `ModuleManager.create(modId)` (one per mod) → `defineConfig(builder)` writes a `[modules]` section into the mod's own **common** ForgeConfigSpec (keys: id with `.`→`_`, e.g. `tech_basic`; collisions rejected), validates dependencies (unknown ids and cycles fail fast) and exposes `isEnabled(id)` (instance) and `ModuleManager.isEnabled(modId, id)` (static). A module is enabled only if its toggle *and* all its dependencies are enabled; unknown mods/modules report disabled; before the config loads, defaults apply.
- Data conditions registered once by Athenaeum and parameterised by mod ID: recipe condition `athenaeum:module_enabled {mod, module}` and loot condition `athenaeum:module_enabled {mod, module}`. *Planned, not in A1:* a biome-modifier wrapper (added with Pyrotech worldgen). Pyrotech's 203 conditional recipes and its loot modifiers use these.
- **Never unregisters content.** Registry objects always register; modules gate availability (Pyrotech D-04).

### 4.2 Registration (A1)
`DeferredRegister` is the API. Athenaeum offers `RegistryBundle` (one object holding the DeferredRegisters for a mod ID, created lazily per registry key, plus `block`, `item`, `blockItem`, `blockWithItem`, `blockEntity`, generic `register(key, name, supplier)` and the bulk `items(...)`; `register(modBus)` once). It is a convenience only and holds no strategies. Model and blockstate registration helpers are replaced by datagen. A small set of **datagen helpers** (simple block/item model providers for common shapes) is optional and kept minimal.

### 4.2a Recipe post-processing hook (A1, inheritance spike — D-A14)
`RecipePostProcessors.register(id, processor)`; Athenaeum's reload listener (added at `EventPriority.LOWEST` on `AddReloadListenerEvent`) runs after RecipeManager (incl. KubeJS) and CraftTweaker, builds a `RecipePostProcessContext` over all recipes, runs processors in id order (each isolated by try/catch), and calls `RecipeManager.replaceRecipes` only if something changed. `add` never overwrites an id, so data/scripts win over derived recipes. The A5 inheritance engine is one such processor.

### 4.3 Networking (A2)
Port the 1.16 `IPacketService` over `SimpleChannel`, including its send targets (`sendToServer`, `sendToPlayer`, `sendToNear`, `sendToTrackingChunk`, `sendToTrackingEntity`, `sendToAll`) and `registerMessage`. Each consuming mod gets **its own channel** (`PacketService.create(modId, "main", protocol)`), so versions are negotiated per mod.

### 4.4 Tile/BlockEntity data sync (A2)
Port the 1.16 `TileDataService` design: typed `ITileData` fields (`TileDataInteger`, `Float`, `Boolean`, `Enum`, `String`, `ItemStack`, `ItemStackHandler`, `LargeItemStackHandler`, `FluidTank`), a per-BE `TileDataTracker` with dirty flags, and periodic batched `SCPacketTileData` to players tracking the chunk. 1.20.1 changes: `BlockEntity#getUpdateTag`/`handleUpdateTag` for initial chunk load; a tracker map keyed weakly by level and cleaned on `ChunkEvent.Unload`/`setRemoved` (carries the memory-leak fix); a client debug overlay (`TileDataServiceOverlayRenderer`) behind a client config flag. Base class `TileEntityDataBase` is kept under that name as a transitional alias of `SyncedBlockEntity`.

### 4.5 Inventory & fluid (A2)
The 1.16 `inventory.spi` classes are ported onto Forge `IItemHandler`/`IFluidHandler`: observable, LIFO, dynamic, large and predicate-slot stack handlers and the observable fluid tank. **FluidStack NBT is always preserved** on fill and drain, which downstream needs for water-purity mods.

### 4.6 Interaction & click-zone framework (A3) — primary requirement
Rebuilt for 1.20.1. Behaviour preserved from 1.12 (`interaction.*`, 19 classes):

| 1.12 behaviour | 1.20.1 design |
|---|---|
| `IInteraction#getInteractionBounds` (AABB in block space, often `AABBHelper.create(px…)/16`) | `InteractionZone` = `AABB` (or `VoxelShape`) in **canonical NORTH orientation** + optional predicate. Helpers `Zones.box(px…)` |
| Orientation: `ITileInteractable#getTileFacing` + `InteractionRayTracer.rotate` (horizontal only) | `Direction`-based rotation of the *ray* into canonical space (same algorithm). Extended to UP/DOWN through an optional full `Transform`, which is new and opt-in |
| Hit detection: block `collisionRayTrace` override intercepts every zone; candidates sorted by distance | `Block#getShape`/`getInteractionShape` unchanged. The zone trace runs on the hit block's ray (eye→look, reach from `Player#getBlockReach`) inside `Block#use` / `attack` and on the client for highlighting. Candidates sort by **(explicit priority desc, distance asc)**; priority is new, default 0, so the original ordering is preserved |
| Overlapping zones: iterate candidates until one returns `true` | Same: `InteractionResult` PASS falls through to the next candidate, SUCCESS/CONSUME stops |
| Types: `MouseClick`, `MouseWheelUp/Down` (sneak + scroll → `CSPacketInteractionMouseWheel`) | `InteractionType.USE` (right click), `ATTACK` (left click, new explicit type for hammer/chop hits that 1.12 did via block-activated), `SCROLL_UP/DOWN` (client `InputEvent.MouseScrollingEvent` while sneaking → packet carrying pos, side, hit vector → server **re-traces** and validates) |
| Hand / side filters (`allowInteractionWithHand`, `allowInteractionWithSide`) | Same predicates on the zone |
| Server authority (1.12 re-raytraced from the player's eye with a 5-block reach) | Server always re-traces using the player's eye position and the `Player#getBlockReach` attribute. The packet's hit data is only a hint, never trusted |
| Cooldown (`getInteractionCooldown`) | Per-BE cooldown ticks; also stops left-click spam |
| Extended interaction (`isExtendedInteraction`, multi-block tops) | `IInteractable#delegatePos` / `isExtendedInteraction(level,pos,state)` |
| Player gating (GameStages) | `IInteractable#canInteract(player)` → default asks `StageRequirement` through `IStageProvider` (no hard GameStages link) |
| `InteractionItemStack` (insert/extract, counts, validation, insertion index, sounds) | `ItemSlotInteraction` over an `IItemHandler` slot: insert-one / insert-stack (sneak), extract, scroll ±1, item validation predicate, max count, pickup sound + `ParticleHelper` feedback |
| `InteractionUseItemBase` (tool interactions, damage, allow/do/post hooks) | `ToolInteraction` with `Ingredient`/`TagKey`/`ToolAction` matching, configurable damage, exhaustion hook |
| `InteractionBucketBase` | `FluidContainerInteraction` via `FluidUtil.interactWithFluidHandler` (NBT-preserving) |
| Rendering: `TESRInteractable` (solid pass, count text, additive "ghost" pass when holding an insertable item, sneaking rules), `InteractionRenderers`, `Transform`/`Quaternion` | `InteractableRenderer<T extends BlockEntity>` BER base + `InteractionRenderers` using `PoseStack`, `ItemRenderer`, `Font`; ghost pass via translucent render type; quantity text billboarded toward the player like 1.12 (yaw-based) |
| Highlight | `RenderHighlightEvent.Block`: outline of the resolved zone instead of the block shape, which matches the 1.12 feel of per-slot bounding boxes |
| Client/server sync | Contents via §4.4; feedback sounds are played server-side (all nearby players hear them); particles go through a small S→C packet |

Validation plan: A3 builds a **test mod** (`athenaeum-testmod` source set, never shipped) with three reference blocks: a 4-slot shelf (oriented, overlapping zones), a tool-hit block (attack + tool damage + cooldown), and a tank (fluid interaction). GameTests drive interactions through `GameTestHelper` fake players.

### 4.7 Rendering helpers (A4)
`Transform` (translation, rotation, scale), item rendering in BERs, count text, fluid-in-box rendering, particle and sound helpers, tooltip helpers (Component-based), and the `GuiHelper` blit wrappers used for HUD overlays. The 1.16 GUI widget library stays deferred (D-A06).

### 4.8 Data registries (A5, as built; D-A40)
`api.data.DataRegistry<T>`: a codec-validated reload listener under `data/<ns>/<owner>/<type>/`. The top-most pack's file
for an id replaces the others as a whole; `{"disabled": true}` disables; a malformed entry is **kept** as MALFORMED with
an error naming registry, pack, file, id and value (the consumer decides: progression data fails closed). Script overrides
(`ScriptOverrides`, with `pending` for scripts that add to an entry) apply in script order on a pending state that is
published as one snapshot at LOWEST priority, before recipe post-processing; a failed reload keeps the previous
snapshot. Optional client sync. Merge and removal lists from the original plan were not needed. Contracts: API_CONTRACTS.md §2.

### 4.9 Recipe infrastructure (A5, as built; D-A39, D-A45–D-A47)
- `api.recipe.RecipeJson` (readers whose errors name recipe, field and value) and `api.recipe.RecipeLookup` (item index per
  recipe type, real ingredient matching, lowest id wins by `RecipeIds.ORDER`, rebuilt after every reload; API_CONTRACTS §2.1).
  The planned codecs (`FluidIngredient`, `CountedIngredient`, ...) are deferred until a consumer needs them (D-A39).
- **Inheritance engine** (`api.recipe.inherit`, post-processor `athenaeum:recipe_inheritance`): rules registered in code,
  switches as data (`data/<ns>/athenaeum/recipe_inheritance/`, `enabled`, `exclude`), run after datapacks, KubeJS and
  CraftTweaker on every load; topological order with cycle rejection, existing ids win, deterministic collisions,
  transitive by default, per-rule failure isolation, `lastReport()`. Data-defined rules are not implemented (consumer M7).
- Scripting: one generic CraftTweaker binding set in `integration.crafttweaker` (stage requirements, inheritance switches;
  D-A43, D-A48); recipe scripting stays with consumers; KubeJS needs no Athenaeum code.

### 4.10 Stages (A5, as built; D-A41, D-A42)
`api.stage.StageRequirement` keeps the 1.12 `Stages` semantics (nested AND/OR/NOT; upstream `StagesTest` cases) with a JSON
codec; requirements are a `DataRegistry` (`data/<ns>/athenaeum/stage_requirements/`) synced to clients for hints; the
server decides. `StageProvider` is the hook; `internal.integration.gamestages` binds GameStages by reflection when it is
installed. Without a provider every requirement passes (1.12 behaviour).

### 4.11 JEI (A5, as built; D-A44)
No Athenaeum JEI code: `@JeiPlugin` needs no delegation, and the only consumer (Pyrotech, D-40) owns its categories. A
shared category base is reconsidered when a second consumer needs one.

## 5. Optional-dependency isolation (as built)
- `internal/integration/<modid>/` plugins are instantiated by name through `IntegrationLoader` only when the mod is loaded
  (GameStages, by reflection: no compile dependency).
- `integration/crafttweaker/` and consumers' `integration/jei/` are loaded only by CraftTweaker's and JEI's own annotation
  scans; JEI and CraftTweaker are compile-only. `tools/harness/IntegrationBoundaryHarness` checks the compiled classes
  (verify step V13) and the release-jar checks reject bundled optional dependencies. No mixins.

## 6. Versioning & release
- Semantic versioning: `1.20.1-<major>.<minor>.<patch>`. `api` packages follow semver; implementation packages carry no guarantees.
- Pyrotech's `mods.toml` declares `athenaeum` as **mandatory**, with a version range locked to the major version.
- Distribution: a separate CurseForge/Modrinth project marked as a required dependency (D-A08). Jar-in-jar inside Pyrotech is possible through Forge JarJar but is not recommended, because a library meant for several mods should be installed once.

## 7. Genericity checks
1. Athenaeum depends on no consumer: structural checks on the compiled classes and the release jar (dependencies, client isolation, hardcoded registry ids, resources, mandatory dependencies; D-A49, `DependencyBoundaryHarness`, V14), not a name scan.
2. Each public API is used by at least one Pyrotech device **and** by a test-mod block that is not Pyrotech-shaped.
3. A review against the surveyed downstream usage (Artisan Workstumps' interaction use; Artisan Worktables 1.16's sync/inventory use) checks that their needs are expressible, without implementing those mods.

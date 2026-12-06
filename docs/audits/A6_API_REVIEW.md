# A6.1 public API review and consumer independence

Status: **A6.1 deliverable** (2026-12-05), for the A6 audit. Decisions: D-A49 (consumer independence), D-A50 (public API
review). Inputs: `docs/API_USAGE.md` (generated), DOWNSTREAM_COVERAGE.md, API_CONTRACTS.md, the compiled classes of
Athenaeum, its test mod and Pyrotech (main + gametest).

## 1. Consumer independence (D-A49)
Independence is checked by structure, on compiled classes and on the release jar. A name scan is kept only as one more
signal. The checks, all passing in the cloud on 2026-12-05:

| Check | Tool | What it proves | Result |
|---|---|---|---|
| L1 dependencies | `tools/harness/DependencyBoundaryHarness` | Every type Athenaeum refers to (class entries, descriptors, generic signatures, annotations) is Java, Minecraft, Forge or a library they ship, Athenaeum itself, or the optional mod of the integration package that refers to it. A consumer type, 1.12 `com.codetaylor` or an unlisted library fails | 182 classes, PASS |
| L2 client isolation | same | Client-only types are referenced only from `/client/` packages (dedicated servers never load them) | PASS |
| L3 hardcoded references | same | String constants shaped like registry ids use only `athenaeum`, `minecraft` or `forge`; reflective class names (GameStages) only inside their integration package | PASS (3 constants: Athenaeum's own processor id, its own integration class, GameStages' helper inside `internal.integration.gamestages`) |
| C1 consumers | same, `--consumer` | Pyrotech main uses no Athenaeum `internal` package and keeps client types in `/client/` and `/integration/jei/` | PASS |
| Optional mods | `IntegrationBoundaryHarness` (A5.6) | JEI and CraftTweaker types only in their integration packages; no GameStages/KubeJS types | PASS (V13) |
| API tiers | `ApiBoundaryHarness` | Public signatures never expose internal types; packages declare their tier | 1630 rule checks, PASS |
| Release jar | `verifyReleaseJar` (A6.1 additions) | Resources only in the `athenaeum` namespace (today none at all); no mandatory dependency except Forge and Minecraft; no test mod, fixtures, scripts, bundled optional mods or nested jars | checked in V1 |
| Release jar classes | V14 runs `DependencyBoundaryHarness` on the reobfuscated jar too | the shipped bytes, not only the dev classes | device run pending |

Negative checks: the harness run on Pyrotech's gametest classes as a "library" fails L1, L2, L3 and C1 as intended; a test
`mods.toml` with a mandatory `pyrotech` dependency and an `assets/pyrotech/` resource is rejected by the new jar rules.

**Sources:** API javadoc examples now use neutral ids (`examplemod:`), and consumer-specific wording in API docs was
replaced (`IModule`, `Stages`, `RecipeInheritance`, `ZenStageRequirements`, Athenaeum SCRIPTING.md). Remaining mentions of
Pyrotech in Athenaeum sources are 1.12 history ("successor of the 1.12 Pyrotech handlers", "36 Pyrotech import sites"),
which D-A49 permits.

## 2. Public API review (D-A50)
### 2.1 Method and its limits
`tools/harness/ApiUsageReport` parses class files and lists, for every public or protected member of `api.*`, the
consumers whose bytecode refers to it (resolved through the class hierarchy), extend or implement its type, override it,
or implement it with a lambda. Members marked `@ApiStatus.Internal` are excluded. It cannot see: calls through a Forge
interface (`IItemHandler.insertItem` on a `CombinedItemHandler`), framework callbacks Athenaeum itself invokes on
consumer objects, codec or reflective use, and data formats. "Unused" in the report is a question; the classification
below answers it.

Totals (2026-12-05): **96 public types, 560 public members**; 15 types and 313 members have no direct consumer reference.

### 2.2 Classification
Legend: **U** used by a consumer · **S** framework contract (Athenaeum calls it on objects consumers create or subclass;
consumers implement it) · **R** read model or value type (accessors, records, enum constants of a type that is used) ·
**D** anticipated downstream use (DOWNSTREAM_COVERAGE or the Pyrotech roadmap) · **A** architectural (contract
completeness, data format, diagnostics) · **I** implementation detail, made internal in A6.1.

| Package / types | Unused in report | Class | Justification |
|---|---|---|---|
| `blockentity`: `SyncedBlockEntity`, `BlockEntitySync`, `ISyncedDataHost` | `getUpdatePacket`, `onDataPacket`, `setBlockState`; `track`/`untrack`; `syncedData` | S | Vanilla overrides and the documented path for consumers with their own base class (API_CONTRACTS row); Pyrotech uses `SyncedBlockEntity` |
| `blockentity.data`: `ISyncedData`, `SyncedDataBase`, `Synced*`, `SyncedDataSet` | `load`, `save`, `readDelta`, `writeDelta`, `markDirty`, `clearDirty`, `tickSend`, `sendInterval`, `freeze`, `onChange`, constructors with send interval, `add`, `EPSILON`, `MAX_LENGTH` | S, R, D | Persistence and delta methods are the SPI for consumer-defined synced types; send-interval constructors are used by Pyrotech's speed entry (`SyncedFloat(…, 20)`) and the test mod; `add` and enum/string/stack/tank entries cover Pyrotech's later devices (bloomery progress, tanks M4) and Artisan Worktables 1.16's synced data |
| `capability`: `CapabilityLayout`, `ItemAccess`, `FluidAccess`, `ManagedCapabilities`, `RelativeSide`, `ItemAccess.SlotRule` | fluid rules, `insertIf`/`extractIf`, `allowOversizedStacks`, `NONE`, `orientationDependent`, `BOTTOM`/`RIGHT`, `ManagedCapabilities` wiring | D, A | DOWNSTREAM_COVERAGE "third-party automation": every device's hopper/pipe rules (Pyrotech M4/M6, Artisan Automation). The A2.2 GameTests cover them through the test mod's capability block (via Forge interfaces, invisible to the report). Pyrotech's racks deliberately expose no automation (D-27) |
| `client.render`: `InteractableRenderer`, `ZoneRenderer`, `ZoneRenderers` | renderer internals; `ZoneRenderer`/`ZoneRenderers` | D | Custom zone rendering for non-item zones (Pyrotech chopping block, anvils; Artisan Workstumps). Client-only tier |
| `data`: `DataEntry`, `DataEntry.Origin`, `DataRegistry.Snapshot`, `ScriptOverrides.revert` | accessors, `Origin`, `Snapshot`, `revert`, `onPublished` | R, A | The read model of a registry entry (state, origin, source, error) and the atomic snapshot contract (R1); `revert` is the script-side undo (used by Athenaeum's own CraftTweaker bindings, open to consumers' script integrations) |
| `DataEntry.present/disabled/malformed` | — | **I** | Entries are created only by Athenaeum's registry: now `@ApiStatus.Internal` |
| `integration`: `IntegrationContext`, `IntegrationLoader.loaded` | context buses, `loaded()` | R, A | The plugin's view of its environment; `loaded()` for diagnostics |
| `interaction`: `InteractionContext`, `InteractionZone`, `InteractionLayout`, `ZoneHit`, `ZoneSpace`, `InteractionType.isScroll`, `Interactable.canInteractClientHint` | accessors, conversions | R, S | Contexts and zones are what custom `Interaction`s read; `ZoneSpace` conversions serve custom renderers and multiblock zones (A3 deferred `ToolInteraction`, extended positions); `canInteractClientHint` defaults to `canInteract` and is the override point for consumers whose client cannot evaluate the server rule (Pyrotech relies on the default) |
| `InteractionEvent` constructor | — | **I** | Posted only by Athenaeum's executor: now `@ApiStatus.Internal` |
| `ItemSlotInteraction` display methods, builder options, `InsertCount`, `InsertionIndex` | `displayedStack`, `hasDisplay`, `displayTransform`, `textOffset`, `isValidForDisplay`; `insertCount`, `dropOffsetY`, `extractSound`, `textOffset(...)` | D, R | Display accessors serve Athenaeum's renderer **and** tooltip/overlay providers (Pyrotech M8 Jade/TOP); builder options reproduce 1.12 per-device behaviour (stack inserts, drop offsets) for Pyrotech's later item devices |
| `inventory`: `CombinedItemHandler`, `LargeItemHandler`, `LargeStacks`, `ItemFilter`, `FilteredItemHandler.SlotFilter`, observable listeners | handler methods, filters, large-stack I/O | A, D | Forge `IItemHandler` contract (called through the interface); "multiple input inventories" and storage crates (Pyrotech M4, Artisan Worktables); large stacks verified by the A2.2 GameTests and the lifecycle client |
| `module`: `IModule`, `ModuleSpec`, `ModuleManager`, `ModuleConditions` | accessors, `configKey`, `get`, `module`, `ModuleConditions` | R, A | `ModuleConditions` is the datagen/JSON helper for `athenaeum:module_enabled` (its JSON is a stable format); accessors describe modules for config and docs |
| `recipe`: `IRecipePostProcessor`, `RecipePostProcessContext`, `RecipeJson`, `RecipeLookup`, `RecipePostProcessors.snapshot` | context methods, `findAll`, matcher overload, `intAtLeast` with max, `error` | S, A, D | The post-processor SPI (the inheritance engine is one implementation; Pyrotech M11 cross-mod rules); `findAll` and the matcher overload for devices with counted or NBT inputs |
| `recipe.inherit`: `InheritanceRule` accessors, `Transformer`, `InheritanceReport` records, `InheritanceSwitch`, `RecipeInheritance.rules`/`PROCESSOR_ID` | accessors, report constructors, `State.FAILED`, switch codec | S, R, A | Rule accessors and the report are the inspection surface for logs, tests and JEI; `InheritanceSwitch` is the data format of the switches; report records are built by the engine (javadoc says so) |
| `registry.RegistryBundle` | `block`, `blockItem`, `items`, `of`, `registers`, `modId` | D, A | Registration helpers for Pyrotech M1a content (non-device items in bulk) |
| `render`: `Transform`, `DisplayTransform`, `ProgressParticles` | matrix/rotation accessors, `DisplayTransform`, world-space particle helpers | R, D | `Transform` is a value type; `DisplayTransform` gives per-stack transforms (Pyrotech shelves, tool racks); particle helpers for later devices |
| `stage`: `StageRequirement` variants, `Stages.allowed`, `registerProvider`, `Decision.allowed` | `AllOf`/`AnyOf`/`Not`/`Stage`, `anyOf`, `CODEC`, `toJson` | R, S, A | The sealed requirement hierarchy (inspection and pattern matching); `registerProvider` is the SPI for stage providers other than GameStages (deferred, D-A41) |
| `StageRequirement.RequirementCodec` | — | **I** | Use `CODEC`: now `@ApiStatus.Internal` (an interface's nested class cannot be private) |

No public **type** was found to be an unnecessary implementation detail: the 15 types without a direct reference are SPI,
read-model or data-format types, or anticipated downstream needs listed above. Three members were moved out of the API
(marked internal); Pyrotech uses none of them, so no Pyrotech change was needed.

### 2.3 Follow-ups for A6.2 (documentation)
- Mark framework callbacks as such in javadoc (`ISyncedData` persistence and delta methods, `Interaction.interact`,
  `IRecipePostProcessor.process`, `InheritanceRule.Transformer`): "called by Athenaeum; implement, do not call".
- State side, lifecycle, mutation and ownership for every API_CONTRACTS row and in the types' javadoc (D-A50).
- Record the boundaries in API_CONTRACTS §1 as built: stable, experimental (none today), internal (packages and
  `@ApiStatus.Internal` members of public types), client-only (`api.client`), optional integration
  (`integration.crafttweaker`, consumers' `integration.jei`).

## 3. Downstream review (ARCHITECTURE §7.3)
Checked against DOWNSTREAM_COVERAGE §1 (Artisan Worktables, Artisan Workstumps, Advanced Mortars). Nothing is built for
them in A6; gaps are recorded with the consumer that will trigger them.

| Need | Expressible today | Gap and trigger |
|---|---|---|
| GUI-based crafting (Artisan Worktables) | Inventories and sync work behind menus: `ObservableItemHandler`/`CombinedItemHandler` are `IItemHandler`s usable with `SlotItemHandler`; synced data reaches clients without a menu | GUI widgets and `ContainerData` helpers: deferred GUI library (D-A06, A8 candidate) |
| GUI-less physical crafting (Pyrotech, Advanced Mortars) | Interaction zones, slot interactions, scroll, gating, rendering: no Pyrotech class or slot layout assumed (test-mod shelf and multi-slot blocks) | — |
| Tool-dependent recipes and tool damage (Artisan Worktables, Pyrotech chopping block and anvils) | Recipes can carry an `Ingredient` and a number through `RecipeJson` | Tool codec and shared damage helper deferred (D-A39); trigger: Pyrotech chopping block (M2/M3) |
| Multiple input inventories | `CombinedItemHandler` (named handlers, fixed layout, no spill) | — |
| Fluid-dependent recipes (Artisan Worktables, Pyrotech soaking pot) | Fluid capability, `ObservableFluidTank`, `SyncedFluidTank`, `FluidAccess` | `FluidIngredient` codec deferred (D-A39); trigger: Pyrotech soaking pot |
| Configurable stations (tiers, per-station settings) | Modules, `DataRegistry`, recipe JSON naming station types | Station codecs not needed yet |
| Custom interaction zones (all three) | A3 zones, priorities, custom `Interaction`s, `ZoneRenderer` | `ATTACK` type and `ToolInteraction` deferred (D-A28); trigger: first left-click device (Artisan Workstumps) |
| Extensible recipe serialization | `RecipeJson`, serializer-based scripting, the post-processing hook | Composable codecs deferred (D-A39) |
| Third-party automation | `CapabilityLayout`, `ItemAccess`, `FluidAccess`, `ManagedCapabilities` | — |

Conclusion: Athenaeum is ready for A7 downstream validation for what its current consumer uses and for the documented
anticipated needs; it does not claim that future consumer requirements are already implemented (the deferred items above
keep their triggers).

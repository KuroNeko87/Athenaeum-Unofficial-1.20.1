# Athenaeum Decision Log

Status values: PROPOSED · APPROVED · REJECTED · SUPERSEDED. Work on unblocked tasks continues while decisions are pending.

### D-A00 · APPROVED (by KuroNeko87, brief 2026-12-03) · Standalone library
Athenaeum is a separate, independently versioned 1.20.1 Forge mod at `C:\Modding\Minecraft\Athenaeum` and a mandatory Pyrotech dependency. This supersedes Pyrotech D-05 (internalize). The Dropt decision is unchanged.

### D-A01 · APPROVED (KuroNeko87, 2026-12-04) · Mod ID & name
**Approved:** mod ID `athenaeum`, display name **"Athenaeum Unofficial"**, authors KuroNeko87, credits codetaylor, AI assistance disclosed (as built in `gradle.properties` / `mods.toml`). Original recommendation: display name "Athenaeum (Unofficial Port)". This is consistent with keeping `pyrotech`. Risk: confusion with codetaylor's CurseForge project (dormant since 2021/2023; no 1.17+ build exists). Alternative: a distinct ID (e.g. `athenaeum_unofficial`), which is safer against collisions but less familiar to script authors.

### D-A02 · APPROVED (KuroNeko87, 2026-12-04) · Java package
`com.kuroneko87.athenaeum` (not `com.codetaylor.mc.athenaeum`), so it is never mistaken for an official build. Downstream ports change imports mechanically. Class names and shapes from 1.16 are kept where marked "transitional".

### D-A03 · APPROVED (KuroNeko87, 2026-12-04) · Development dependency mechanism
Guarded flat multi-project (Option B): Pyrotech's `settings.gradle` includes `../Athenaeum` as `:athenaeum` when the folder exists; release/isolation builds use the published artifact via `-Dpyrotech.useMavenAthenaeum=true` (GRADLE_STRATEGY). The composite-build (Option A) trial is now optional and only worth doing if Option B fails the spike.

### D-A04 · PROPOSED · Starting points per subsystem
1.16.4 code for tile sync, inventory and networking (A2); 1.12.2 behaviour plus a fresh 1.20.1 design for interaction, modules, recipe and utilities. Later 1.12 bug fixes are carried forward (UPSTREAM_COMPARISON §3).

### D-A05 · APPROVED (KuroNeko87, 2026-12-04) · Module system scope
Keep `IModule` + `ModuleManager` + module-enabled data conditions. Drop the 1.12 lifecycle event routing (27 FML events) and registry strategies, which have native replacements. Content is never unregistered.

### D-A06 · PROPOSED · Deferred / removed subsystems
- **Deferred:** the GUI element library (used only by GUI mods: Artisan Worktables/Automation). It is ported only if a GUI downstream port is authorized. *Update 2026-12-04:* KuroNeko87 named Artisan Worktables as a likely future port (D-A15), so this is the first deferred subsystem to revisit; it stays outside A1–A7 until that port is authorized.
- **Removed:** texture atlas packer, MTLib CraftTweaker helpers, ZenDoc annotations (CraftTweaker 14 has native docs), registration strategies, ore-dictionary helpers, item-string parser (beyond a legacy-config converter in Pyrotech tools), block-property/state-mapper helpers, and 7 unused utilities.
- Each removal has a per-class justification in `audit/ath_class_inventory.csv`.

### D-A07 · PROPOSED · Scripting in Athenaeum
No CraftTweaker/KubeJS integration in Athenaeum. Both operate on vanilla `RecipeManager` and the consumer's own serializers, so Athenaeum would duplicate their APIs (brief §7). Athenaeum only offers *hooks* (data-registry change hooks, inheritance re-run) that consumer integrations call. Revisit if two consumers need identical glue.

### D-A08 · PROPOSED · Distribution
A separate release (CurseForge/Modrinth "required dependency" relation). No jar-in-jar in Pyrotech.

### D-A09 · PROPOSED · Third-party "Oraculum" (1.20.1 Athenaeum-1.16 derivative)
Recommendation: do **not** base work on it. It derives from 1.16, so it lacks the interaction framework, modules and registration that Pyrotech needs. Its source was not inspected, and its license claim (Apache-2.0) is unverified. It is recorded as prior art only, and its source can be reviewed later for ideas if the license is confirmed.

### D-A10 · APPROVED (KuroNeko87, 2026-12-04, priority; ATTACK deferred by D-A28) · Interaction priority extension
Add an optional explicit `priority` to zones (default 0; ties still break by distance, which matches 1.12 behaviour), plus an explicit `ATTACK` interaction type. Both are small, generic additions motivated by Pyrotech's hit-to-craft devices and by Artisan Workstumps.
*Update (A3 plan, 2026-12-04):* proposed to approve priority and defer `ATTACK` (D-A28): the 1.12 sources show no Pyrotech device driven by left click.

### D-A11 · INFO · Build/test loop
Same as Pyrotech D-11: code is authored in the cloud workspace; Gradle builds, runs and GameTests run on the maintainer's machine. "Actual compilation status" in each audit quotes those results.
*Amended at A1 (2026-12-04):* the cloud workspace additionally runs a **javac pre-check** (`--release 17`) of every source set against the Forge 47.3.0 / MC 1.20.1 jars from the maintainer's own Gradle cache, plus plain-Java harnesses (`tools/harness/`) for logic that needs no Minecraft bootstrap. Audits report both, separately, and never present a javac pass as a Gradle/GameTest pass. Toolchain: Forge **47.3.0**, ForgeGradle `[6.0.24,6.2)`, Gradle 8.8, JDK 17 at `C:/Modding/Minecraft/jdk` (`org.gradle.java.home`), matching the maintainer's other 1.20.1 ports.

### D-A12 · APPROVED (KuroNeko87, 2026-12-04) · `ModuleSpec`, not `Module`
The module record is named `ModuleSpec`. A1 testing found that a class named `Module` is ambiguous with `java.lang.Module` whenever a consumer uses a wildcard import (`import ...api.module.*;`), which fails to compile. Explicit imports would work, but a public API should not depend on import style.

### D-A13 · APPROVED (KuroNeko87, 2026-12-04) · A1 "spi" base classes
The A0 plan put five 1.12 `spi` classes in A1. As built:
- `BlockPartialBase` → `api.block.PartialBlocks.properties(...)`, a properties helper rather than a base class, because shapes now drive face sturdiness and culling.
- `IVariant` and `IBlockVariant` → native `StringRepresentable`; Pyrotech flattens its variants (Pyrotech D-02).
- `IBlockColored` → native `RegisterColorHandlersEvent`.
- `TileEntityBase` → **moved to A2**. Its only behaviour, `notifyBlockUpdate()`, belongs with block-entity sync. Its `shouldRefresh` override is native in 1.20.1, which keeps the block entity across same-block state changes.
- The JEI plugin delegates are replaced natively by JEI's `@JeiPlugin` discovery.

Tracked per class in `audit/ath_status.csv`.

### D-A14 · APPROVED (KuroNeko87, 2026-12-04; verified by run 20261204-103338) · Recipe post-processing hook (inheritance spike result)
`api.recipe.RecipePostProcessors` is a server reload listener registered at `EventPriority.LOWEST` on `AddReloadListenerEvent`. It runs after the vanilla RecipeManager, which includes KubeJS's apply mixin, and after CraftTweaker's script listener, which is registered at `LOW`. Reload listeners apply strictly in sequence, so the order is guaranteed. Processors run in id order and receive a `RecipePostProcessContext`:
- `add` never overwrites an existing id, so explicit datapack or script recipes win over derived ones;
- `remove` is available, and every change is logged;
- a failing processor is logged and skipped.

The A5 inheritance engine builds on this. The ordering against *installed* KubeJS and CraftTweaker still has to be verified on the maintainer's machine (A1_AUDIT §5, items S6–S7).

*D-A14 verification (2026-12-04, run 20261204-103338):* all 8 lifecycle checks pass (none / CraftTweaker / KubeJS / both × server + client/JEI), so `api.recipe` is promoted to **stable** (D-A16).

*D-A14 update (2026-12-04):*
- Verification criteria are RECIPE_LIFECYCLE_TESTS.md, all L-* checks in the four scenarios. Until they pass, `api.recipe` stays `@ApiStatus.Experimental` (D-A16).
- The claimed ordering was confirmed from source for CraftTweaker 1.20.1 (listener at `LOW`) and KubeJS 2001 (mixin inside `RecipeManager#apply`).
- Two hardening changes were made:
  - **Atomic processors:** a processor that throws now has its changes rolled back (they used to be kept). This removes the last way to leave an intermediate state.
  - **The context is now an interface,** and its implementation is internal.

### D-A15 · APPROVED (KuroNeko87, 2026-12-04) · Future downstream interest
KuroNeko87 may port further codetaylor mods; he named **Artisan Worktables** and **Advanced Mortars**. Neither is authorized.
- **Design input:** keep APIs generic, so a second consumer doesn't force breaking changes.
- **Artisan Worktables** needs the deferred GUI library (D-A06) and the interaction framework (A3).
- **Advanced Mortars** has no Athenaeum *artifact* dependency, but its only branch embeds an early copy of the library (`lib/`, 16 classes), now mapped in DOWNSTREAM_COVERAGE.md §2.3 (AKI-06 resolved). A port would use A1 modules, A3 interactions and A5 recipes (multi-ingredient, chance outputs, station tiers, station durability).
- *2026-12-04 approval scope:* keep both mods' original requirements in the coverage inventory (DOWNSTREAM_COVERAGE.md), prioritise Pyrotech, and do not specialise reusable components around it. No gameplay for either mod. The GUI library stays on the roadmap as deferred.

### D-A16 · FINALIZED by D-A56 (2026-12-06) · API tiers
- Tiers are stable `api`, experimental (`@ApiStatus.Experimental`), internal (`internal`, root package), client-only (`api.client`, reserved) and optional-integration (`integration.<modid>`, reserved).
- The tiers use JetBrains `ApiStatus` annotations (already on Forge's classpath; class retention, no runtime cost) and `package-info.java` per package.
- They are enforced by `ApiBoundaryHarness` (rules R1–R4).
- Contracts (side, lifecycle, thread, extension points) are in API_CONTRACTS.md.
- A stable `ModuleConditions` factory was added so data generation never needs the internal condition classes.

### D-A17 · PROPOSED (implemented) · Recipe-lifecycle test harness
- `-Pathenaeum.lifecycle=none|crafttweaker|kubejs|both` adds CraftTweaker / KubeJS (+Rhino, Architectury) and JEI as **runtime-only** dev dependencies. Each scenario gets its own run folder, and the fixture scripts are copied in.
- Expectations follow the mods actually loaded, cross-checked against the declared scenario.
- An opt-in data pack (source `FEATURE`, never auto-enabled) drives the reload round trip.
- A client driver checks JEI visibility through a JEI plugin that exists only in the test mod's `client.jei` package.
- Nothing from this ships: `verifyReleaseJar` rejects any test entry in the jar.

### D-A18 · INFO · Upstream tile-sync fixes for A2
The tile-sync memory leak is athenaeum issue #8, fixed in 26e8d87 (2021-09-19): a removed tile's tracker stayed in `dataTrackerMap`. A2 makes that fix structural with per-level registries, explicit removal and level-unload clearing, plus a leak regression GameTest. The other seven sync fixes are listed in A2_PLAN.md §2.

### D-A19 · INFO · Release packaging and dev classpath (from the maintainer's first Gradle run)
- `verifyReleaseJar` (part of `build`) checks the reobfuscated jar:
  - no test-mod entries;
  - `mods.toml` expanded;
  - LICENSE and NOTICE present;
  - SRG names present and no Mojmap names of Minecraft members.
- The maintainer's first run showed Pyrotech's dev runtime classpath carrying Athenaeum's **reobfuscated** jar twice, next to its class folders. Forge happened to pick the folders. Fix (Pyrotech D-25): `compileOnly project(':athenaeum')` + `runtimeOnly files(sourceSets.main.output)`. `verify-a1.ps1` check V6 now fails if a `build\libs` Athenaeum jar is ever a mod candidate again.

### D-A20 · APPROVED (KuroNeko87, 2026-12-04; verified in run 20261204-111320) · Block-entity data core
- **Entries:** each `ISyncedData` owns both its saved form (NBT) and its delta form (`FriendlyByteBuf`), so persistence, the chunk's full update and deltas cannot drift apart. In 1.12/1.16 the tile wrote its own NBT next to the sync data.
- **Set:** entries are named and saved under the compound `AthenaeumData`, which tolerates added and removed entries. Deltas are indexed by registration order; entries may be added only in the constructor.
- **Item handler saves keep the handler's capacity.** Forge's `deserializeNBT` would resize the handler instead.
- **Hosts:** `SyncedBlockEntity`, or `ISyncedDataHost` + `BlockEntitySync` for consumers with their own base class (Artisan Worktables, A8 menus).
- **Tracker:** per `ServerLevel`, with explicit release on `setRemoved`, `onChunkUnloaded`, level unload and server stop, plus a defensive check every tick. This is the structural fix for upstream #8; GameTest `syncTrackerReleasesRemovedAndUnloadedBlockEntities` guards it.
- **Delivery:** deltas at the end of the server level tick to `TRACKING_CHUNK`; full state in `getUpdateTag` / `getUpdatePacket`. This fixes upstream d4d15a1 without a dimension-wide broadcast.
- **Channel:** `athenaeum:main`, protocol "1", exact match. The client handler lives in `internal.client`, loaded through `DistExecutor`.
- **Not yet in A2.1:** capability exposure and side rules, invalidation, composite/large/filtered handlers, and the crude drying rack. These form A2.2.

### D-A21 · APPROVED (KuroNeko87, 2026-12-04; verified in run 20261204-143226) · Capability exposure: layouts, unsided semantics, stale-reference guard
- **Model:** a block entity declares a `CapabilityLayout`, which is data, not overrides:
  - per face, an `ItemAccess` / `FluidAccess` (handler + insert/extract or fill/drain rules + optional slot range);
  - faces can be relative to the block's horizontal facing (`RelativeSide`) or absolute;
  - **a face without an entry exposes nothing.**

  `ManagedCapabilities` serves it (wired into `SyncedBlockEntity.exposeCapabilities`). This answers DOWNSTREAM_COVERAGE: automation mods see consistent rules, and Artisan Worktables-style multi-inventory blocks compose them with `CombinedItemHandler` and slot ranges.
- **Unsided (`null` side) semantics:** only the explicit `unsided` entry, never a fallback to a face. Forge treats `null` as "internal/any" and some mods use it for automation, so falling back would let automation bypass face rules. The recommended unsided entry is `readOnly(...)`, for display mods.
- **Stale references:** every handler given out is a guard. It checks on each call that:
  - its generation is current (bumped by `invalidate()`);
  - the block entity is not removed;
  - the enable condition holds.

  Otherwise it reports 0 slots/tanks and refuses everything. Forge's `LazyOptional` invalidation only helps callers that listen; the guard also protects callers that kept the resolved handler (requirement: stale references can never modify a removed or invalidated block entity).
- **Lifecycle:**
  - invalidation on `invalidateCaps`, which Forge calls from `setRemoved` and `onChunkUnloaded`;
  - lazy recreation on the next query, because Forge never revives capabilities, `clearRemoved` included;
  - a facing change recreates **all** capabilities when the layout has relative faces, keeping one generation per block entity simple and safe;
  - a replaced block entity is a new instance with its own generation.
- **Revival (defensive, added 2026-12-04):** `LevelChunk#setBlockEntity` revives a block entity through `clearRemoved()`. `SyncedBlockEntity` therefore also starts a new generation there and re-tracks for sync. The failure that prompted this turned out to be a test error (AKI-17); the real unload path was confirmed to invalidate (onChunkUnloaded, then setRemoved). Block entities wiring `ManagedCapabilities` themselves must call `invalidate()` from `clearRemoved()` too.
- **Server authority:** guards on a client-side block entity are read-only.
- **Simulation:** guards apply identical checks for simulate and execute. For `drain(int)`, the drain rule is checked against a simulated drain first, so it cannot be bypassed.
- **Oversized stacks:** by default, guards show and extract at most one max-size stack per slot. `allowOversizedStacks()` is the explicit opt-in.
- **Module disabling:** `enabledWhen(BooleanSupplier)` is checked per query and per guarded call. Athenaeum modules need a restart, so no invalidation event is needed.
- **Not done here (no integration code, as instructed):** Create / IE / pipes / CraftTweaker / KubeJS / AW / AM. Nothing in the design blocks them: they use the standard Forge capabilities, and the rules are data.

### D-A22 · APPROVED (KuroNeko87, 2026-12-04; verified in run 20261204-143226) · Generic inventories: combined, large-stack, filtered; reload safety
- **`CombinedItemHandler`:**
  - The slot layout is fixed at creation, so a remembered slot number never reaches another inventory.
  - An operation never spills across constituents.
  - Out-of-range slots and slots of constituents that become invalid (shrunk, e.g. a stale guard) are locked: empty, accept nothing, limit 0.
  - The view holds no items; constituents persist themselves.
- **`LargeItemHandler`** (1.12 `LargeItemStackHandler`/`LargeObservableStackHandler`):
  - `Limit.items(n)` / `Limit.stacks(n)`.
  - Long arithmetic, with limits clamped to `Integer.MAX_VALUE` (no overflow).
  - Internal extraction is uncapped.
  - Save/load keeps the handler's capacity.
  - Over-limit content after a config change is kept, never truncated.
- **Count-safe serialization (`LargeStacks`):** 1.20.1 still stores `Count` as a byte in NBT and on the wire.
  - NBT: the vanilla tag with `Count` clamped to 127, plus `CountLarge` (int, same key as 1.12, so 1.12-style tags load).
  - Network: vanilla item plus a varint count.
  - `SyncedItemHandler` uses it for every handler, so sync and persistence of large stacks need nothing extra.
- **Drops:** `ItemHandlers.dropContents` splits stacks to max size, so no item entity ever exceeds a vanilla stack. It empties the slots, so contents cannot be dropped twice.
- **Filters:** `ItemFilter` covers item identity, live tag, ingredient (fixed or looked up at test time), exact NBT, NBT subset, predicate, dynamic, and/or/negate.
  - `FilteredItemHandler` applies the filter to every insert; `setStackInSlot` is the owner's unchecked path.
  - Extraction restrictions are per face (`ItemAccess.extractIf`), independent of insertion.
- **Reload safety:**
  - Tag filters read live tags.
  - ~~Forge refreshes tag-backed `Ingredient` caches~~ **Corrected after run 20261204-122657:** Forge 47 calls `Ingredient.invalidateAll` only on registry ID remapping (`ForgeMod#mappingChanged`), never on tag reloads, so a long-lived ingredient keeps the items of the previous tags. Athenaeum now calls `Ingredient.invalidateAll()` on every `TagsUpdatedEvent`, and the ingredient filters call `getStackingIds()` (Forge's check-and-revalidate path) before testing. That revalidates once per change, not on every test. Reproduced and fixed in `InventoryHarness` by rebinding a real item tag.
  - Recipe-derived filters must look recipes up at test time, or use `ItemFilter.perItemCached`, which empties on `DataReloads.generation()` changes. That counter is bumped by `TagsUpdatedEvent` (every server data load, client tag sync) and the client's `RecipesUpdatedEvent`.
  - Verified with a real datapack reload in `InventoryGameTests#invFiltersFollowDataReloads`.
- **Not yet ported:** resizable `DynamicStackHandler` family, `LIFOStackHandler`, energy storage (their consumers come later).

### D-A23 · INFO · 2026-12-04 · Cloud harness with a vanilla bootstrap
`Bootstrap.bootStrap()` runs in the cloud workspace given a stub `assets/minecraft/lang/en_us.json` (`{}`) and ASM on the classpath. So real `ItemStack`/NBT/handler logic is checked before the maintainer's run (`InventoryHarness`, 103 checks). Anything touching `ForgeCapabilities` still needs ModLauncher's transformer and stays in GameTests.
### D-A24 · INFO · 2026-12-04 · Scope of the Forge ingredient-cache workaround (AKI-16)
**Forge 47.3.0 behaviour, from bytecode:**
- An `Ingredient` resolves its matching items once and caches them (`itemStacks`, `stackingIds`).
- Forge adds a global `INVALIDATION_COUNTER` with `invalidateAll()`. The only caller is `ForgeMod#mappingChanged` (registry ID remapping), not tag reloads.
- Vanilla `Ingredient#test` and `#getItems` never consult the counter. Only these do:
  - `getStackingIds()`, which `StackedContents$RecipePicker` uses for the recipe book and autofill;
  - Forge's `CompoundIngredient`, `IntersectionIngredient` and `DifferenceIngredient`.
- **Result:** an `Ingredient` that outlives a `/reload` keeps matching the old tag contents. Ingredients inside recipes are not affected, because recipes, and with them their ingredients, are parsed again on every reload.

**What Athenaeum does:**
1. **On every `TagsUpdatedEvent`** (server: startup and every `/reload`; client: every tag sync from a server, including each join), it calls `Ingredient.invalidateAll()` and bumps `DataReloads`.
2. **Athenaeum's own ingredient filters** call `getStackingIds()` before testing. That is Forge's check-and-revalidate path: if the counter changed, the cache is dropped, rebuilt once and marked valid.

**Effects on other mods:**
- **Global signal:** the counter is shared, so after a tag update every ingredient in the game (of any mod) counts as stale.
- **Who gets refreshed:** only code paths that consult the counter. Those are the vanilla recipe book and autofill stacking ids, Forge's compound, intersection and difference ingredients, and any mod calling `getStackingIds()`/`checkInvalidation()`. For these, results that were wrong after a reload are now right.
- **Who doesn't:** mods calling `Ingredient#test` on long-lived instances still see old tags. Athenaeum does not patch `Ingredient`: no mixin, no change to vanilla or Forge behaviour.
- **What it is:** exactly the call Forge already makes on registry remaps, which Forge's own ingredient subclasses are written to handle (`invalidate()` is their designed hook). No mod gets behaviour it was not designed for.
- **Compatibility:** if a future Forge calls it on tag reload itself, a second call costs one more integer increment.

**Performance:**
- Per tag update: one `AtomicInteger` increment.
- Afterwards, each ingredient that is used through a counter-checking path re-resolves its items once, lazily. That costs about one tag lookup per ingredient, far below the reload itself.
- Per filter test: one integer comparison while valid.
- Not measured in game; nothing in the verification runs showed a slowdown. If a pack with very many long-lived ingredients shows one, the reload profiler (`/debug`) would point at `Ingredient#getStackingIds`.

**Threading:** in single-player the client and the integrated server share the counter. A revalidation racing on a shared instance at worst resolves the items twice, the same benign race Forge's own code has.

**Kept as regression tests:**
- `InventoryHarness`, which rebinds a real item tag to show the raw stale behaviour and the fix;
- GameTest `invFiltersFollowDataReloads`, with a real datapack reload.

## A3 planning (2026-12-04): all APPROVED by KuroNeko87 on 2026-12-04; details in A3_PLAN §2, §6 and §8 (implementation refinements)

### D-A25 · APPROVED (KuroNeko87, 2026-12-04) · Server hit derivation
The server builds the interaction ray from the player's server-side eye position through the hit point of the vanilla use packet (which vanilla confines to the block's cube and checks for reach), and requires `level.clip` from the eyes to reach the block. 1.12 re-traced along the server-side look vector instead, which can lag the client by a tick and miss at zone edges. Authority is unchanged: the server's own eye position, a validated hit point, and no clicking through blocks.

### D-A26 · APPROVED (KuroNeko87, 2026-12-04) · Server-only execution, 1.12 click consumption
Interactions run only on the server. The client returns SUCCESS whenever the block is interactable, and contents reach clients through A2 sync. 1.12 also ran `interact` on the client in simulate mode. As in 1.12, the click is consumed even when no zone acts (arm swing, no block placed against the device); a block can opt into falling through.

### D-A27 · APPROVED (KuroNeko87, 2026-12-04) · API shape
`Interactable` (block entity), immutable `InteractionLayout` of `InteractionZone`s in canonical NORTH space, and one server-side `Interaction#interact(InteractionContext)` returning `InteractionResult` (PASS falls through). `ItemSlotInteraction` carries the full 1.12 `InteractionItemStack` behaviour.

### D-A28 · APPROVED (KuroNeko87, 2026-12-04) · A3 scope
In A3: core, `ItemSlotInteraction`, scroll, client highlight. Designed for but built with their first consumers: `ToolInteraction`, `FluidContainerInteraction`, extended (multiblock) positions, UP/DOWN orientation, `ATTACK` (also closes the `ATTACK` half of D-A10: no 1.12 Pyrotech device uses left click). A test-mod tool-hit block with a custom `Interaction` proves the core fits tools now.

### D-A29 · APPROVED (KuroNeko87, 2026-12-04) · Protection-mod compatibility
A cancellable `InteractionEvent` is posted before every interaction (click and scroll), and scroll also requires `level.mayInteract`. Clicks already pass Forge's `RightClickBlock`, which claim mods hook.

### D-A30 · APPROVED (KuroNeko87, 2026-12-04) · Scripted client against a dedicated server
Reusable harness: the verification script starts a dedicated test server, a dev client connects through 1.20.1 quick play, and a test-mod driver performs scripted actions and writes log markers that the script evaluates. It replaces repeated manual multiplayer checks (verification policy).

### D-A31 · APPROVED (KuroNeko87, 2026-12-04, with the A3 refinements) · Interaction result semantics and ordering
- **Results** (`Interaction` javadoc): `PASS` lets the next ranked zone try; `SUCCESS`, `CONSUME` and `CONSUME_PARTIAL` mean handled and stop the chain; `FAIL` is an explicit rejection that also stops it, so a rejecting zone can never let another zone act instead. The vanilla caller receives `CONSUME` on the server (no second, server-broadcast swing) and `SUCCESS` on the client (local swing), whatever the zone returned.
- **Ordering:** priority (higher first), then distance along the ray (nearer first, 1.12), then declaration order. Distances are quantized to 1e-9 blocks² before comparing, so the order is total and deterministic.
- **Coordinates:** zone bounds are normalized canonical block space (0..1, NORTH facing); `pixels(...)` accepts 0..16. Transformations live in `ZoneSpace` and are shared by server hit detection, client outlines and (A4) rendering.
- **Event placement:** `InteractionEvent` fires per zone attempt, after the zone is resolved and every server check has passed, before any mutation or feedback. Cancelling ends the whole interaction; no lower-ranked zone runs instead.
- **Fall-through consistency:** whether a click is consumed is decided only from geometry and zone eligibility (bounds, side, hand, type, `enabledWhen`), which the client and server compute with the same code. Zone results, gates and validation never change it.

### D-A32 · INFO · 2026-12-04 · Scroll requests and Forge protection events (A3 refinement R3)
- **Question:** can sneak + scroll go through Forge's existing protection pathway without triggering ordinary right-click behaviour?
- **Finding (Forge 47.3.0):** the block-interaction events are `PlayerInteractEvent.RightClickBlock` and `LeftClickBlock` (plus `BlockEvent` for breaking/placing). `RightClickBlock` is what claim mods hook, but it is also a behaviour hook: mods react to it by placing, using or converting things (Pyrotech 1.12's own `RecipeRepeat` did). Posting it for a scroll would run that behaviour; there is no side-effect-free permission query in Forge 47.
- **Decision:** scroll does not post Forge interaction events. It is protected by `Level#mayInteract` (spawn protection, world border), the full right-click rule set, Athenaeum's cancellable `InteractionEvent`, and a server switch `interaction.allow_scroll_interactions` (default on).
- **Remaining limitation:** a protection mod that only listens to `RightClickBlock` cannot block scroll insert/extract (one item per request) until it listens to `InteractionEvent` too; server owners can switch scroll off. Right clicks are fully covered, because they pass `RightClickBlock` first. No claim-mod integrations are written (KuroNeko87, A3 requirements).
- **Wire format:** the new server-bound message raises the channel protocol to "2"; mismatched clients are refused at join.

## A4 planning (2026-12-05): all APPROVED by KuroNeko87 on 2026-12-05; details in A4_PLAN §2, §7 and §9

### D-A33 · APPROVED · Rendering by composition
Zones declare display data in common code (`Transform`, `ItemSlotInteraction#display`); client `ZoneRenderer`s are registered per interaction class; one generic `InteractableRenderer` serves every interactable block entity (1.12 `TESRInteractable`, used by 34 Pyrotech block entities). 1.12 put client render methods on the interaction itself; the split keeps client classes out of common code and needs no renderer subclass per device.

### D-A34 · APPROVED · Ghost pass blend
1.12's additive blend (src alpha, one) through a custom render type (full strength: 1.12's 0.2 GL colour was overridden by per-vertex alpha 1; the first implementation used 0.2 and was too faint, A4 manual session check 2); plain translucency as the fallback behind the same API if shader packs or drivers misbehave. Implemented as client option `interaction.ghost_style` (A4_PLAN §9 R1).

### D-A35 · APPROVED · Quantity text
1.12 rules: count above 1, while sneaking or with `always_show_quantities`; billboarded, see-through, on a translucent background; vanilla font rendering. Implementation note (run 20261205-015953): the text is queued by the renderer and drawn after the level (`RenderLevelStageEvent` AFTER_WEATHER), because see-through text drawn inside the block-entity pass was overwritten by items flushed later; this reproduces 1.12's on-top text.

### D-A36 · APPROVED · Client options
`always_show_quantities` and `show_all_zone_bounds` in `athenaeum-client.toml` (1.12 `ALWAYS_SHOW_QUANTITIES`, `SHOW_INTERACTION_BOUNDS`; both default false), plus `ghost_style` (R1).

### D-A37 · APPROVED · Render evidence automation
The scripted client (V10) also checks renderer wiring, scans for render errors, saves screenshots of fixed scenes and logs a frame-time probe (information only; the budget is A6's).

### D-A38 · APPROVED · `canInteract` on the client
The renderer asks `Interactable#canInteractClientHint` (default: `canInteract`) on the client to hide the ghost and quantity text from players who may not interact (1.12 stages behaviour). Advisory and display only; consumers whose `canInteract` needs server-only data override the hint; failures hide the hints and are logged once. The server alone decides interactions (R2).

## A5 planning (2026-12-05): all APPROVED by KuroNeko87 on 2026-12-05; details in A5_PLAN §2, §7 and §9

### D-A39 · APPROVED · Consumer-driven recipe helpers
A5 adds `RecipeLookup` (item → candidate index per recipe type, rebuilt on `DataReloads`) and `RecipeJson` (readers whose errors name recipe, field and value). `FluidIngredient`, `CountedIngredient`, `WeightedResult`, `ChanceResult`, `TieredValues` and the tool-damage helper are deferred to their first consumers.

### D-A40 · APPROVED · Minimal `DataRegistry<T>`
Codec-validated JSON reload listener under `data/<ns>/<owner>/<type>/`: replace by id, `"disabled": true`, bad entries skipped with an error naming file, id, field and value, reload hook, optional client sync, and a per-reload script overlay (data < scripts). Merge and removal lists are deferred. Refinement R1: published as one snapshot after scripts; malformed entries are kept (never treated as absent); progression consumers fail closed.
- **As implemented (A5.1, A5_PLAN R1; noted in the A5 closing audit):** a malformed entry is **kept** as MALFORMED with an error naming registry, pack, file, id and value instead of being skipped, so each consumer decides (progression data fails closed, an inheritance switch switches its rule off). Script overrides are applied in script order on a pending state published atomically.

### D-A41 · APPROVED · `StageRequirement`
1.12 `Stages` semantics (AND / OR / NOT, nested, lower-cased names) with JSON `"name"`, `{"all_of": [...]}`, `{"any_of": [...]}`, `{"not": ...}`. No requirement, or no stage provider installed, means allowed (1.12 checked GameStages only when loaded). One active `StageProvider`; the GameStages adapter is the only one shipped.

### D-A42 · APPROVED · Requirement sync for client hints
`StageRequirements` (data `data/<ns>/athenaeum/stage_requirements/`) are sent to clients at login and after each reload in one packet, so `canInteractClientHint` hides hints as 1.12 did. The server decides every interaction in `canInteract`.

### D-A43 · APPROVED · Revisits D-A07: one generic CraftTweaker binding
Athenaeum ships `mods.athenaeum.StageRequirement` and `mods.athenaeum.StageRequirements.set(id, requirement)` (script overlay), loaded only with CraftTweaker, because this glue is identical for every gated consumer. Recipe scripting stays with consumers; KubeJS works through data files and `event.custom`.
- **As implemented (A5.4, D-A48):** the method is `StageRequirements.setRequirement`, because `set` is a ZenCode keyword (run 20261205-181216).

### D-A44 · APPROVED · No Athenaeum JEI base in A5
1.12 Athenaeum's JEI code was plugin delegation only (unneeded with `@JeiPlugin`); the category base lived in Pyrotech. Pyrotech keeps its own base; a shared one is reconsidered when a second consumer needs it.

### D-A45 · APPROVED · Inheritance engine
Rules registered in code (from type, to type, transformer, `parent`, `transitive`, filter); data switches `enabled` and `exclude` in `data/<ns>/athenaeum/recipe_inheritance/`. Runs as one post-processor on the D-A14 hook, after datapacks and scripts, topologically ordered (cycles rejected). Derived ids keep the 1.12 scheme `<source ns>:<parent>/<source path>`; an existing id always wins. Computed from the final recipe set on every load and reload (1.12 computed once, before CraftTweaker).

### D-A46 · APPROVED (KuroNeko87, 2026-12-05) · Inheritance engine details
- **Collisions:** an existing id always wins. Between two rules deriving the same id, the earlier rule in the order (topological, then rule id) wins and the later one reports the collision; within one rule, the lowest source id wins.
- **Switch states:** absent = defaults (on, nothing excluded); `"enabled": false` or `{"disabled": true}` = off; **malformed = off** (fails closed, logged as an error), consistent with D-A41's rule that malformed data never silently changes gameplay the author did not intend.
- **`exclude`** accepts source ids and derived ids; excluding either also stops everything further down a chain.
- **Precedence:** the consumer's config switch is a master switch; otherwise the data registry precedence applies (script override over the datapack file).
- **Load-time reads:** a rule's config switch and its transformer run during the first data load of a world, before Forge loads SERVER configs. Consumers read COMMON config or data there and apply SERVER-config numbers when a recipe is used (Pyrotech D-37). An unreadable switch fails that rule only.
- **Report:** `RecipeInheritance.lastReport()`.
- **Script removals of derived ids:** not possible by design (scripts run first); documented alternatives in `RecipeInheritance`.

- **Clarification (KuroNeko87, 2026-12-05): ordering is deterministic and documented, never incidental.** Rules are sorted by id before evaluation; the topological queue releases the ready rule with the lowest id; sources are visited by ascending recipe id; collision winners follow that order. Nothing depends on collection iteration, registration order or mod loading order (`RecipeInheritance` javadoc, docs/SCRIPTING.md).

### D-A47 · IMPLEMENTED (A5.3; the maintainer's directive 2026-12-05) · Overlapping recipes: lowest id wins, no priorities yet
`RecipeLookup` resolves several matching recipes by ascending recipe id (D-A39). This is deterministic across loads, sides and mod sets; 1.12 used registry insertion order instead. Explicit recipe priorities are deferred until a consumer genuinely needs them. Pack authors who want an explicit recipe to beat an inherited one with the same input exclude the inherited one or give their recipe its id.

- **Correction (A5.4, run 20261205-181216):** "lowest id" is defined as the full id text `namespace:path` compared as a string (`api.recipe.RecipeIds.ORDER`), used by `RecipeLookup` and by the inheritance engine (rule order, source order, report lists). A5.1 had used Minecraft's `ResourceLocation.compareTo`, which compares the **path first**, so `pyrotech:crude_drying_rack/...` sorted before `crafttweaker:ct_overlap`, contrary to the documented "lowest id". Ids within one namespace order the same either way, so every earlier result stands.

### D-A48 · IMPLEMENTED (A5.4; extends D-A43) · Generic CraftTweaker bindings and pending script state
- `com.kuroneko87.athenaeum.integration.crafttweaker` (loaded only by CraftTweaker): `mods.athenaeum.StageRequirement` (`stage`, `all`, `any`, `not`), `mods.athenaeum.StageRequirements` (`setRequirement`, `disable`, `revert`; D-A43 named it `set`, which is a ZenCode keyword: run 20261205-181216), `mods.athenaeum.RecipeInheritance` (`exclude`, `setEnabled`, `revert`), and `ScriptAction` for consumers' own non-recipe script calls.
- Same reasoning as D-A43: identical glue for every consumer of inheritance switches and stage requirements.
- `DataRegistry.ScriptOverrides.pending(id)`: the entry as it stands in the load in progress, so script calls can add to an entry (`exclude`, Pyrotech `setBiomeSpeed`) instead of replacing it.
- Over a `{"disabled": true}` or malformed switch, `exclude` keeps the rule off; only `setEnabled(rule, true)` turns it on (D-A46 fail-closed rule).
- ZenCode does not type 1.12's mixed `Object[]` stage arrays: arrays hold names or requirements; `StageRequirement.stage(name)` wraps names to mix. No implicit string caster (it would be the only untestable path).
- KubeJS needs nothing from Athenaeum: switches and requirements are data files (`ServerEvents.highPriorityData`).

### D-A49 · APPROVED with clarification (KuroNeko87, 2026-12-05) · Consumer independence
Enforced through compiled-jar checks, dependency boundaries and package checks, not a name scan: Athenaeum's classes may
refer only to the platform (Java, Minecraft, Forge, their bundled libraries), to Athenaeum itself and, inside the
optional integration packages, to the integrated mod; no hardcoded registry references to consumer namespaces; no
consumer resources; no mandatory dependency except Forge and Minecraft. The aim is to keep consumer-specific gameplay
logic, consumer registry references and inappropriate dependencies out of Athenaeum. API examples are neutral;
historical references, attribution and licensing notices remain.

### D-A50 · APPROVED (KuroNeko87, 2026-12-05) · Public API review before 1.0.0
A member stays public with an existing consumer, a legitimate anticipated downstream use (DOWNSTREAM_COVERAGE: Artisan
Worktables, Artisan Workstumps, Advanced Mortars) or a documented architectural justification. No speculative gameplay
and no artificial consumers to justify an API. Unnecessary implementation details leave the public API, with Pyrotech
updated in the same change set. Stable, experimental, internal, client-only and optional-integration boundaries are
documented; public documentation states contracts (side, lifecycle, mutation, ownership), not method names.

### D-A51 · APPROVED with refinements (KuroNeko87, 2026-12-05) · Performance measurement
Workloads: 500 synced block entities, 10,000 recipes, 5,000 inheritance sources. Reproducible conditions, warm-up,
repeated measurements; hardware, JVM, configuration and workload recorded. Measured: server tick time (and whether the
server keeps 20 TPS), network traffic split into initial sync, idle and state changes, recipe lookup split into cache
construction and steady state, inheritance and reload. +50 % is a regression alarm, not a budget. Frame time stays
informational, measured without vsync or frame caps where practical. The A4→A5 frame-time increase is an observation,
not a confirmed regression. No optimization without measurement evidence.

### D-A52 · APPROVED (survey 2026-12-05; decision 2026-12-06, KuroNeko87) · Scroll interactions and claim protection (AKI-18)
Survey representative Forge 1.20.1 claim/protection mods and their real authorization mechanisms; determine whether
scroll interactions bypass protections that apply to right clicks. Prefer a generic authorization mechanism; never fire
unrelated gameplay events to simulate permission checks; keep server authority and `allow_scroll_interactions`. If
universal compatibility is impractical, document supported behaviour, limitations and safe configuration. Findings and
a recommendation go to KuroNeko87 before any substantial change.
**Decision (2026-12-06):** option C of audits/A6_CLAIM_SURVEY.md. An authorization step for **scroll interactions only**
asks every installed supported claim mod through its native API (FTB Chunks, Open Parties and Claims, Flan); all must
allow; an adapter that cannot initialize or whose check fails denies (fail closed), errors logged rate-limited; the
right-click path, server validation, `InteractionEvent` and `allow_scroll_interactions` are unchanged; no synthesized
Forge events; supported integrations logged at startup; Cadmus and other known unsupported systems get a startup warning
recommending `allow_scroll_interactions = false`, without changing configuration. Adapters are internal, optional and
bound by reflection (no compile-time dependency). Verification: one scripted scenario per mod (refused insert and
extract in another player's claim without mutation, allowed in the own claim and outside claims) plus harness checks
for failure behaviour, multi-adapter precedence and dependency boundaries. Not a universal claim framework.
**Amendment (2026-12-06, KuroNeko87; approved with the A6 closure):** Flan support dropped: the project supports the most popular claim mods only, not
every one. Supported: FTB Chunks and Open Parties and Claims (both device-verified, run 20261206-024514). Flan joins
Cadmus in the unsupported list (startup warning recommending `allow_scroll_interactions = false`). The Flan adapter,
its stand-ins and its scripted scenario were removed; the first Flan run had reached the scenario but its claim
command did not create a claim (result 0), so no Flan behaviour was ever verified.

### D-A53 · APPROVED (KuroNeko87, 2026-12-05) · Rendering limitations
AKI-19 is fixed only if the correction is small, reliable and screenshot-verified; no substantial rendering complexity for
a cosmetic issue. Shader-pack behaviour is documented as a limitation; no manual shader testing.

### D-A54 · APPROVED (KuroNeko87, 2026-12-05) · Automated multiplayer
A second scripted client replaces manual multiplayer sessions: late join, leaving and re-entering tracking range,
synchronized device state, independent per-player progression hints; the observer verifies what it received itself.
Includes the scripted drying-rack ladder check (Pyrotech KI-18). The infrastructure is reused for later Pyrotech checks.

### D-A55 · APPROVED with refinements (KuroNeko87, 2026-12-06) · Versioning and compatibility policy
`1.20.1-MAJOR.MINOR.PATCH` for mod, jar and Maven artifact; release candidates `-rc.N`; consumers declare
`[1.20.1-1.0.0,1.20.1-2.0.0)`; deprecated stable API kept for at least one minor release, removed only in a major.
Refinements: the policy distinguishes compatible additions from potentially breaking ones (new abstract methods in
implementable types); Forge and Gradle ordering and range behaviour are verified, including release candidates; both
structural and behavioural obligations are documented. *As implemented (A7.1):* COMPATIBILITY.md;
`VersionOrderingHarness` (Forge's `MavenVersionAdapter` + maven-artifact 3.8.5, Gradle 8.14 comparator and range
selector): identical ordering; one difference, Forge accepts a pre-release of the next major inside the range and Gradle
does not, so next-major pre-releases are never published as general releases.

### D-A56 · APPROVED with refinements (KuroNeko87, 2026-12-06) · API tiers at the 1.0.0 freeze
Stable: `api` and `integration.crafttweaker` (with `mods.athenaeum.*`). Experimental: fluid support, large stacks,
custom zone rendering, sync diagnostics. Internal: `internal` packages and `@ApiStatus.Internal` members. Refinements:
verify that stable signatures expose no experimental or internal type; the baseline covers public and protected
extension points, inheritance, visibility, descriptors and other structural properties; the deliberate-break self-test
and the contract tests stay; the baseline complements behavioural verification. *As implemented (A7.1):*
`tools/apicompat/ApiCompat` + `apiCompatCheck` in `check`, baseline `api/athenaeum-1.0.0.api` (89 stable types, 578
members). The exposure check found the four `CapabilityLayout` fluid members, marked experimental with `FluidAccess`.
`DataRegistry`, `DataRegistry.Snapshot` and `DataRegistry.ScriptOverrides` (Athenaeum-implemented, created by factory)
marked `@ApiStatus.NonExtendable`. Pyrotech uses none of the experimental API.

### D-A57 · APPROVED (KuroNeko87, 2026-12-06) · Release artifacts
Distributable jar, sources jar, javadoc jar, POM, checksums, file-based Maven repository; no separate API jar. Complete
the Apache-2.0 licensing and modification-notice audit (including `PartialBlocks.java` and bundled resources); published
metadata must not turn development or optional dependencies into mandatory ones. Store-page metadata and a release
checklist are prepared; tagging and publication are the maintainer's actions.

### D-A58 · APPROVED (KuroNeko87, 2026-12-06) · Compiled examples
Examples live in a separate, non-distributed source set, compiled against the intended public API; documentation
snippets are verified against their source. No duplicate GameTests.

### D-A59 · APPROVED with refinements (KuroNeko87, 2026-12-06) · Reproducible builds
Two clean builds compared under documented toolchain and dependency conditions. Byte-identical reproducibility and
normalized-content equivalence are reported separately; artifacts with different checksums are never called
byte-reproducible; ForgeGradle-induced differences are identified and documented. Final checksums come from the actual
distributable artifacts.

### D-A60 · APPROVED with refinements (KuroNeko87, 2026-12-06) · Production client validation
One manual session of about ten minutes in a fresh Prism Launcher instance with Forge 47.3.0, the Athenaeum RC, Pyrotech,
JEI and their required dependencies, using one concise checklist: mod loading and versions, crude drying rack
placement, right-click insertion and extraction, sneak-scroll insertion and extraction, item and quantity rendering,
JEI category visibility and recipe contents. Instance setup prepared as far as practical. No further manual
multiplayer, shader or visual testing unless a genuine defect is found.

*Final release validation (KuroNeko87, 2026-12-06):* after the full regression on the release candidate, change the version
and build the final artifacts; verify that only intended version and release metadata differ from the validated
candidate; run a light automated production smoke test on the actual 1.0.0 artifacts with Pyrotech's final dependency
declaration; no full regression for a version-only change.

*Pyrotech transition (KuroNeko87, 2026-12-06):* every required legacy Athenaeum class gets an evidence-backed disposition
(implemented, native Forge/vanilla replacement, intentionally removed, genuine gap); each gap is assigned to its first
real consumer and milestone and is not implemented in A7. After 1.0.0, library work is driven by actual downstream
requirements under the compatibility policy.

### D-A61 · APPROVED (KuroNeko87, 2026-12-06) · Credits and AI note
Credits name KuroNeko87 (port) and codetaylor (original) only. AI assistance is mentioned in one short README line and nowhere else: removed from NOTICE, `mod_credits` and the store-page draft; commits carry no AI co-author trailers. Same for Pyrotech (its D-20 amended).

### D-A62 · DIRECTIVE (KuroNeko87, 2026-12-06) · Resizable inventories after 1.0.0
The five A7.5 gaps stay post-1.0 work; none is implemented in A7. When the resizable inventories are built (growing
handler, growing large-stack handler, growing handler with per-item limits), evaluate shared infrastructure between
them first and avoid needless duplication, but prescribe no design until the actual requirements of their first
consumers (Pyrotech campfire, compost and compacting bins, pit kiln, bags) have been examined.

### D-A63 · DIRECTIVE (KuroNeko87, 2026-12-06) · Development JDK after 1.0.0
Development moves to a maintained Java 17 release (Eclipse Temurin 17, current update) before Pyrotech M2, because
HotSpot 17.0.5 crashed three times in its C2 compiler during A7.6 (AKI-25). The documented 1.0.0 release toolchain is
preserved: the OpenJDK 17.0.5 installation in `C:\Modding\Minecraft\jdk` stays untouched and reproduces the published
artifacts. The new JDK goes to `C:\Modding\Minecraft\jdk-17-dev` and is the verification script's default. The change
is verified by a targeted run (build, GameTests, dev server and client, Pyrotech, scripted multiplayer, and a rebuild of
1.0.0 compared with the published artifacts), not by the full regression. Future releases are built with the
development JDK of their time and record it.
Approved by KuroNeko87 (2026-12-06) with refinements: record the exact JDK; both projects and every verification
subprocess use the selected JDK; classify any difference of the rebuilt 1.0.0; never touch the published artifacts or the
tag. Outcome: Eclipse Temurin 17.0.21.1+2; Gradle toolchains pinned to `JAVA_HOME` in both gradle.properties (keys
checked equal by Pyrotech's `checkToolchain`); verify step V0-jdk checks the Java version every game log reports.
Targeted run 20261206-221324: all checks PASS except the expected F-diff of the 1.0.0 rebuild (classified: toolchain
bytecode and javadoc resources).


### D-A64 · DIRECTIVE (KuroNeko87, 2026-12-07) · Verification efficiency after 1.0.0
- Pyrotech-only changes: targeted Pyrotech verification (`verify-a1.ps1 -Steps pyrotech`; it builds Athenaeum as the
  sibling subproject because that is technically required, but does not rerun Athenaeum's standalone regression).
- Athenaeum's standalone regression runs when library code changes or a failure implicates the library. Kept: the
  targeted 1.1.0 release regression, and the combined regression at Pyrotech M2.7.
- `verify-a1.ps1`: a step whose prerequisite build failed in the same run is reported SKIPPED instead of running
  (V2 after V1; V6/V6R and the Pyrotech boundary checks after V5); game logs older than the start of the Gradle
  invocation that should have written them are never copied into the run folder, so earlier runs cannot be read as
  evidence of the current one.

### D-A65 · APPROVED (KuroNeko87, 2026-12-07) · RECORDED (within D-42 / D-A64, 2026-12-07) · `ZoneRenderers.ghost` for custom zone renderers
- Pyrotech's campfire draws its logs with its own `ZoneRenderer` (1.12 TESR transforms) and must preview the next log in
  the same ghost style as Athenaeum's item-slot zones. The ghost buffers were internal (`internal.client`), and V14
  forbids Pyrotech from using internal packages.
- Added `ZoneRenderers.ghost(MultiBufferSource)`: returns a buffer source that redirects geometry to the ghost render
  types in the configured `ghostStyle`. **Experimental** in 1.1.0 (one consumer so far); additive, binary compatible with
  1.0.0. Covered by the 1.1.0 API baseline and the 1.1.0 release regression (library change: D-A64 requires Athenaeum's
  own regression before release).

### D-A66 · APPROVED (KuroNeko87, 2026-12-07) · RECORDED (verification tooling, 2026-12-07) · Forge's common-side client extension interfaces
- Finding (run 20261207-034148, V14): `DependencyBoundaryHarness` C1 flagged Pyrotech's `CampfireMobEffects$Base` for
  referring to `net.minecraftforge.client.extensions.common.IClientMobEffectExtensions`. Classification: **harness false
  positive**. The reference is the signature of `MobEffect#initializeClient(Consumer<IClientMobEffectExtensions>)`, a hook
  declared by Forge's common `MobEffect` (as `Item`, `Block` and `FluidType` declare theirs) and called by Forge only on the
  physical client; the interfaces sit in a `common` package for that reason. The implementation stays in Pyrotech's
  `client` package, and the dedicated server of the same run started normally.
- Change: L2 and C1 treat `net/minecraftforge/client/extensions/common/` as common; every other `net/minecraftforge/client`
  type stays client-only. Tooling only; no library code changed.

### D-A67 · APPROVED (KuroNeko87, 2026-12-07) · RECORDED (within the 1.1.0 directive, 2026-12-07) · Athenaeum 1.1.0 release preparation
- **Candidate** `1.20.1-1.1.0-rc.1`, same procedure as 1.0.0 (candidate, regression, final with a version-only diff).
  No tag, push or publication without the maintainer's authorization.
- **Backward compatibility:** against the 1.0.0 baseline, 0 breaking changes, 1 stable type added (`LifoItemHandler`);
  `ZoneRenderers#ghost` is experimental and outside the baseline. `apiCompatCheck` now checks every kept baseline,
  oldest first, so 1.0.0 stays checked after the 1.1.0 baseline is added at the final build.
- **Finding (classified: dependency-declaration defect, Pyrotech):** Pyrotech declared `[1.20.1-1.0.0,1.20.1-2.0.0)` but
  M2.1 uses 1.1.0 API (`LifoItemHandler`, `ZoneRenderers#ghost`); with Athenaeum 1.0.0 it would load and then fail with
  missing classes. The range now starts at the candidate, and at the final build at `1.20.1-1.1.0`.
- **Final check:** `F-version` / `F-pyrotech` derive the expected range from the version (`[<version>,1.20.1-<major+1>.0.0)`)
  instead of the hard-coded 1.0.0 range.
- **Targeted release regression (D-A64):** steps `build, release, gametest, server, client, maven, pyrotech, rc,
  clean-server`, plus the production client check (rows 1–18). Not rerun: `scripted`, `stages`, `lifecycle`,
  `perf`, `claims` (interaction scrolling, stage adapters, recipe lifecycle and performance code unchanged since 1.0.0;
  the combined regression at Pyrotech M2.7 covers them again).
- **Correction (run 20261207-144446):** `ApiCompat` parsed the baseline argument as one path before branching, which failed on Windows once two baselines were passed; the path is now parsed in write mode only.

### Approval 2026-12-07 (maintainer) · D-A65, D-A66, D-A67 approved; Athenaeum 1.20.1-1.1.0 release-ready
- Accepted evidence: rc regression 20261207-103913, production client check 18/18, final run 20261207-150148 (72/72
  Athenaeum and 55/55 Pyrotech GameTests, restart persistence, the four scripting and JEI scenarios, 0 breaking changes
  against both baselines, reproducible candidate, version-only final diff, three clean production servers). No further
  regression or manual verification required.
- `LifoItemHandler` stays stable, `ZoneRenderers.ghost` experimental; every historical stable baseline stays checked.
- Release-ready subject to the final read-only privacy audit. Tagging and publication remain the maintainer's; the
  published 1.0.0 tag and artifacts are preserved.
- AKI-25: the Temurin recurrence is recorded; no speculative production change.

### D-A68 · RECORDED (within D-A62 and the Athenaeum 1.2.0 approval of 2026-12-10) · Growing item handler
- **Consumers examined (D-A62):** 1.12 `DynamicStackHandler` and `LargeDynamicStackHandler` users: pit kiln output and pit
  ash (Pyrotech M3.3, M3.5), stone machine outputs (M3.6/M5), compacting and compost bins (M3.4), bloomery (M5), carcass
  (M6); `LargeDynamicItemLimitedStackHandler`: bags (storage). All share one behaviour: slots added when an index past
  the end is written, standard per-slot limits (1.12's "large" variant only wrote counts as integers; no consumer stores
  more than a max stack per slot), size kept in the save. The bins add their own admission rules by overriding
  `insertItem`; bags add a total capacity. None needs counts above a max stack in one slot.
- **Design:** one class, `api.inventory.DynamicItemHandler` (**experimental**, D-A56), on `ObservableItemHandler`:
  growth on `insertItem`/`setStackInSlot` past the end (1.12: also when simulating; growth alone notifies nobody), empty
  results instead of exceptions for reads and extracts past the end, `insert(ItemStack, simulate)` (1.12
  `insertItem(ItemStack, boolean)`: merge, then new slots; returns the item when `isItemValid` refuses it instead of
  looping forever as 1.12 did), `totalItemCount`, `isEmpty`, persistence with `Size` and exact counts (`LargeStacks`,
  so 1.12's large variant needs no separate class). The 1.12 extras (first non-empty stack, last or random extraction,
  `clearStacks`) are added with the consumer that needs them (M3.4), not now.
- **SyncedItemHandler:** for a `DynamicItemHandler`, deltas may name slots past the client copy's end (added there) and
  `load` sizes the handler to the highest saved slot, at least its current size. Indices from `MAX_DYNAMIC_SLOTS` (4096)
  up are ignored (corrupt-data guard). Fixed handlers behave exactly as before; the wire format is unchanged.
- **Not changed:** `LargeItemHandler` (per-item capacities above a max stack) stays the bags' and crates' base; a growing
  large handler is not built until a consumer needs it.
- **Tests:** GameTests `dynamic*` (growth and range, insert across slots with refusal and simulation, notifications,
  persistence incl. Forge's format, sync and save with the corrupt-index guard). First consumer: Pyrotech pit kiln (M3.3a).


### Approval 2026-12-13 (maintainer) · Athenaeum 1.20.1-1.2.0, proposals P1–P5 approved in their entirety
- **P1 fluid API:** stabilize, with explicit contracts for notifications (only after actual mutations; never for
  simulation, rejected or no-change operations), direct mutations, executed transfers, deserialization and
  synchronization (no gameplay side effects on load or client sync), internal device operations (past outside
  restrictions, but capacity, compatibility, conservation and invariants kept; never exposed through capabilities),
  and per-fluid external insertion filters as generic predicates compatible with datapack fluid tags. Simulate/execute
  semantics preserved; reentrancy, duplicate notifications and sync reviewed.
- **P2:** move the fluid container interaction into Athenaeum: generic, no consumer classes, config or rules; Athenaeum
  owns the transaction, consumers own eligibility, sounds and consequences. The Pyrotech implementation is removed once
  verified.
- **P3–P5:** stabilize the item handlers and zone renderers after a signature and contract review; stable API exposes no
  experimental type; outdated consumer documentation corrected; no expansion beyond demonstrated needs.
- Pyrotech migrates every relevant consumer without gameplay change; the 1.0.0 and 1.1.0 baselines stay checked, the
  1.2.0 baseline is generated at the final build; the full established release process applies; Pyrotech's minimum
  Athenaeum becomes 1.20.1-1.2.0. No publication or push without the maintainer's authorization.
- **Correction recorded with the approval:** Pyrotech's D-86 and its M3.9 audit §5 said `FluidAccess` could not express
  per-fluid rules. That was inaccurate: `fillIf(Predicate)` / `drainIf(Predicate)` existed since 1.0.0. What was missing
  was rules that also bind player containers (the tank's own outside rules), an internal path, and a tag convenience.

### D-A69 · RECORDED (within the 2026-12-13 approval) · Fluid API contracts and promotion (P1)
- **Two access paths on `ObservableFluidTank`.** The tank's own `fill`/`drain` are the *outside* path: capacity, the
  validator and the new outside rules (`outsideFillIf`, `outsideDrainIf`; predicates that may read live state, such as
  "not while sealed"). `internal()` returns the *internal* view for the device's own transfers: capacity, validator and
  conservation kept, outside rules ignored. `FluidAccess` throws for an internal view, so it cannot reach a sided or
  unsided capability. Outside drain rules are checked on a simulated drain, so `drain(int)` cannot bypass them, and
  `drain(FluidStack)` now delegates to `drain(int)`. `isFluidValid(tank, stack)` includes the outside fill rules.
- **Two notification kinds.** `Listener` (observation, unchanged contract except no-change suppression): after every
  real content change, including loads and sync. New `MutationListener` (gameplay): `FILL`/`DRAIN` with the amount
  actually moved after an executed transfer that moved fluid, `SET` after a content-changing `setFluid`; each carries
  `internal`. Never for `loadFluid`, `readFromNBT` (now through `loadFluid`) or `SyncedFluidTank` loads and deltas (now
  through `loadFluid`). Dispatch happens after the mutation, observation listeners first; a mutation caused inside a
  mutation listener is queued and delivered after the current one to every listener in order (no nesting, no
  duplicates). Simulations, rejections, zero transfers and identical `setFluid` notify nobody.
- **Tags:** `FluidAccess.inTag(TagKey<Fluid>)` (`FluidState#is`, evaluated per call, so datapack reloads apply) and the
  `fillIf`/`drainIf` overloads taking a tag.
- **Promotion:** `ObservableFluidTank`, `SyncedFluidTank`, `FluidAccess` and the `CapabilityLayout` fluid members are
  stable (five Pyrotech consumers: oil lamp, compost bin, tar tanks, soaking pot, barrel).
- **Compatibility:** binary compatible with both baselines (additions only). Behaviour changes are confined to formerly
  experimental types and listed in COMPATIBILITY.md; fill and drain results are unchanged.
- **Tests:** GameTests `fluidNotificationContract`, `fluidReentrantMutationsAreQueued`, `fluidOutsideRulesAndInternalView`,
  `fluidCapabilitiesApplyTankAndFaceRules`, `fluidLoadAndSyncHaveNoGameplaySideEffects`; the existing sync and
  capability tests are reused unchanged.

### D-A70 · RECORDED (within the 2026-12-13 approval) · `FluidContainerInteraction` (P2)
- `api.interaction.FluidContainerInteraction<T>`: constructed with a function returning the device's **outside** fluid
  handler; `onlyIf(BiPredicate<T, ItemStack>)` adds consumer eligibility. The transaction is Forge's
  `FluidUtil.interactWithFluidHandler` (as Pyrotech's version since M2.4c): vanilla and modded buckets and any Forge
  fluid container; empty into the handler, else fill from it; conservation; partial transfers where the container
  allows; the changed container replaces the held one or goes to the inventory, dropped when it is full; creative keeps
  the container; server only (an `Interaction`). PASS when the held item is no container, eligibility refuses or nothing
  moved.
- Consumers own gameplay: which handler, eligibility, zone gating, consequences (through the tank's listeners, which see
  an ordinary outside transfer). Forge's fluid fill/empty sound is part of the container rule and kept.
- **Tests:** `fluidContainerInteractionTransfers` (both directions, refused by an outside rule, by eligibility, a bucket
  that cannot take less than 1000 mB, a locked tank), `fluidContainerCreativeAndRemainders`.

### D-A71 · RECORDED (within the 2026-12-13 approval) · Item handler and zone renderer promotion (P3–P5)
- **Review.** `LargeItemHandler(int, Limit)` with `Limit.items`/`stacks`, and `DynamicItemHandler` (`setSize`,
  `insert`, `totalItemCount`, `isEmpty`, protected `ensureSlot`) expose only stable or Minecraft/Forge types. Their
  javadoc claimed "no downstream consumer"; consumers: `LargeItemHandler` 2 (pit kiln, soaking pot),
  `DynamicItemHandler` 5 (stone machines, pit ash, compost bin, compacting bin, pit kiln). `ZoneRenderer`: six Pyrotech
  renderers implement it; its single abstract method is `renderSolid`, the rest have defaults, and methods added later
  will too. `ZoneRenderers.register/resolve/ghost`: register and resolve used by six devices, `ghost` by two.
- **Promoted to stable:** `LargeItemHandler` (+ `Limit`), `DynamicItemHandler`, `ZoneRenderer`, `ZoneRenderers`.
- **Kept experimental:** `LargeStacks` (no direct downstream consumer; Athenaeum's handlers and synced entries use it and
  their `CountLarge` format is stable; no stable signature exposes it) and `BlockEntitySync` (no consumer).
- **Composition documented:** `InteractableRenderer` javadoc and the developer guide say to hold an
  `InteractableRenderer` and call its `render` instead of subclassing and calling `super.render`, which compiles in a
  development workspace but fails against the reobfuscated jar (Pyrotech M3.7b finding, its preflight rule H).
- No new members (no expansion beyond demonstrated needs).

### D-A72 · RECORDED (within D-A67's procedure) · 1.2.0 release preparation
- **Candidate** `1.20.1-1.2.0-rc.1`: candidate, regression, final with a version-only diff; the 1.2.0 baseline
  (`api/athenaeum-1.2.0.api`) is written by `apiBaseline` at the final build; 1.0.0 and 1.1.0 stay checked.
- **Finding (classified: dependency-declaration defect, Pyrotech; same class as D-A67):** Pyrotech's M3 code used
  `DynamicItemHandler` (added after 1.1.0) while declaring `[1.20.1-1.1.0,...)`. With the migration it also uses the new
  fluid API and `FluidContainerInteraction`. The range now starts at the candidate and at the final build at
  `1.20.1-1.2.0`.
- **Cloud pre-checks** before every delivery now include `ApiCompat` against every kept baseline and the `apiDocCheck`
  javadoc completeness rule (both device build gates; Pyrotech rule 8).
- **Verification plan:** (1) targeted implementation run `build, gametest, pyrotech, maven` (the new GameTests, all
  Athenaeum and Pyrotech GameTests for equivalence, Pyrotech against the published candidate jar); (2) the D-A67 release
  regression on the unchanged candidate (`build, release, gametest, server, client, maven, pyrotech, rc, clean-server`
  plus the production client check); (3) the final build (`final`) with the version-only diff, the 1.2.0 baseline,
  reproducibility, licence/notice/metadata, sources/javadoc/checksums, and the privacy and repository audits.
- **Run 20261213-011920** (`build, gametest, pyrotech, maven`), classified:
  - V1, V1X, V5 passed (apiCompat 0 breaking against both baselines; 17 snippets).
  - V2/V2R: 83 of 84 Athenaeum GameTests passed; the six other `fluid*` tests passed. `fluidContainerCreativeAndRemainders`
    failed on its last assertion (no dropped water bucket found near the player). **Test defect:** the assertion fixed
    where Forge must put the filled bucket. It now checks what the contract promises, conservation: exactly one filled
    bucket in the inventory, the offhand or on the ground around the device (the message names where it was).
  - V6: the Pyrotech GameTest server's JVM crashed in `jvm.dll` before any mod code (`EXCEPTION_ACCESS_VIOLATION`,
    compiler replay data): **environmental, AKI-25**. The script then stopped on a missing log
    (`Select-String` on a path that does not exist under `ErrorActionPreference=Stop`): **verification-tool defect**,
    fixed by a script-wide wrapper that reads a missing log as "no match", so the run continues and reports FAIL. The
    cloud pre-check now parses `verify-a1.ps1`. V6R, the boundary checks and V9 did not run.
- **Run 20261213-014545** (`build, gametest, pyrotech, maven`): **no failures.** V1, V1X (candidate jars), V2 84/84
  Athenaeum GameTests (the seven `fluid*` included), V2R, V5, V6 279/279 Pyrotech GameTests (the migrated devices'
  existing tests: equivalence), V6R, V13, V14 (Pyrotech uses no Athenaeum internal package), V9 (Pyrotech against the
  published candidate jar), V0-jdk. The implementation is verified; next is the candidate regression (step 2 above).
- **Candidate regression run 20261213-021610** (`build, release, gametest, server, client, maven, pyrotech, rc,
  clean-server`): **no failures** (34 checks). R-release byte-identical twice; V2 84/84 and V2R; V3, V3A, V4; V5–V9,
  V13, V14; RC-pyrotech 279/279 against the reobfuscated candidate jar with restart; P-*-rc (4 scripting scenarios),
  J-textures-rc, J-*-rc (4 JEI scenarios), P-ladder-rc; CS-install, CS-athenaeum, CS-pyrotech, CS-optional (clean
  production servers); V0-jdk. Reference for the final comparison: `verification\20261213-021610\release-2`. Pending
  for the candidate: the production client check (docs/release/PRODUCTION_CLIENT_CHECK.md).
- **Workspace move (2026-12-25):** the repositories now live in `C:\Dev\Modding\Minecraft` (Athenaeum, Pyrotech and the
  JDKs as siblings). Scripts already found each other by relative path; the verify script's default JDK was the one
  absolute path and now resolves to `jdk-17-dev` (fallback `jdk`) next to the repositories. Historical records keep the
  old paths. Classified: maintenance, no effect on artifacts.
- **Production client check waived by the maintainer (2026-12-25)** for 1.2.0: nothing changed since the candidate
  regression, and 1.2.0's changes are server-side (fluid API, fluid-container zone) or annotation-only on the client,
  already exercised in the reobfuscated jar by RC-pyrotech (279/279) and the clean production servers. Recorded as
  waived, not as passed. (`prepare-prism-instance.ps1` gained `-JeiJarPath` and reuses the previous instance's JEI jar
  when the Gradle cache lacks it, as on a fresh machine.)
- **Final build prepared (2026-12-25):** `mod_version=1.20.1-1.2.0`; Pyrotech `athenaeum_version=1.20.1-1.2.0`, range
  `[1.20.1-1.2.0,1.20.1-2.0.0)`; CHANGELOG section dated. Baseline `api/athenaeum-1.2.0.api` (103 stable types, 681
  members) written with the same tool `gradlew apiBaseline` runs (`ApiCompat write`, cloud classes of the same sources);
  every 1.1.0 line is kept. The device's V1 checks the built classes against it (expected: breaking 0, additions 0, so
  the file matches the device build exactly). Final run: `-Steps build,clean-server,final -CandidateDir
  verification\20261213-021610\release-2` (F-version, F-diff version-only, F-pyrotech, CS-* on the final jars).
- **Final run 20261225-121117** (`build, clean-server, final`, first run on the new machine): V1 (3 baselines, breaking 0,
  additions 0: the committed 1.2.0 baseline matches the device build), V1X, CS-install, CS-athenaeum, CS-pyrotech,
  F-version, F-diff (500 identical entries, 151 version-only, 0 other), F-pyrotech, V0-jdk passed. Final SHA-256: jar
  `ff7a4b6c9a67dec3c7f90b66f7ce1ededaa8dd39c83b915b40bcf24fe7078a0c`, sources
  `28d46bf8887999df5823976d787988936070ed9857cb8ff57bb054ef0f3e2b45` (identical to rc.1), javadoc
  `8b6ea6a0c83b4fe35a3156627b145f951c6efaf886b387975abc6dfc481de764`, POM
  `9de435d17269f053f7e69f77bf7fee3ccdf5683dd8ff9893ba0f10c0b5517d9f`. **CS-optional failed: environmental (fresh
  machine)** — the clean server takes the optional mods from the Gradle cache, which held 1 of 7 (KubeJS, Rhino,
  Architectury, GameStages, Bookshelf and JEI had never been downloaded here). Fixed in the script: when jars are
  missing, clean-server resolves Pyrotech's runtime classpath with every optional mod first (no game starts);
  `Find-CachedJar` honours `GRADLE_USER_HOME`. Rerun: `clean-server` (reproducible artifacts; CS-install prints the
  same checksums).
- **clean-server rerun 20261225-123210:** all PASS (CS-optional 7/7 optional mods, no errors from our mods), same four
  checksums as run 20261225-121117. **1.20.1-1.2.0 is built and verified.** Release notes:
  docs/release/RELEASE_NOTES_1.2.0.md (also carry 1.1.0's additions, never published). Publication steps:
  docs/release/RELEASE_CHECKLIST.md; nothing is tagged, pushed or published without the maintainer.
- **Pre-publication privacy scan (cloud copy of both working trees, the audit script's file rules minus the private
  terms list):** Athenaeum 0 findings; Pyrotech 6 lines naming the local development-notes file (M2 decision-log and
  plan entries), classified as attribution wording defects (documentation) and reworded. The device audit
  (`audit-public.ps1`, which also checks private terms and every commit) remains the gate before a push; earlier commits
  of those Pyrotech lines stay in its history unless the maintainer chooses to rewrite it.
- **Published 2026-12-25 by the maintainer:** tag `v1.20.1-1.2.0` on 7a9ece8; GitHub release "Athenaeum Unofficial
  1.20.1-1.2.0" marked Latest, with the four release files, SHA256SUMS and SHA512SUMS (8 assets including GitHub's two
  source archives) and the release-notes text. 1.1.0 stays unpublished (superseded). M3 of Pyrotech closes on the
  survival playthrough report.

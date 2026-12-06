# A2 Plan: Block-entity data, sync, inventories, capabilities, networking

Status: **in progress.**
- **A2.1 (data core) is implemented:** priorities 1, 2, 3 (observable handlers), 6, 7, 9 and 10 (D-A20). Verified on the maintainer's machine in run 20261204-111320: 22/22 GameTests including the #8 leak regression, and client full + delta sync in all four lifecycle scenarios.
- **A2.2 (capabilities + inventories) is implemented and cloud-checked** (D-A21, D-A22): capabilities and side rules (4, 5), invalidation (8), combined, large and filtered handlers, the reload counter, and the crude drying rack in Pyrotech (Pyrotech docs/audits/M3_DRYING_RACK_SLICE.md). GameTests are pending on the maintainer's machine. Report: audits/A2_2_REPORT.md.
- **Still open for A2:** the manual multiplayer check (dedicated server + two clients, Pyrotech docs/audits/A2_MULTIPLAYER_CHECK.md) and the A2 audit (audits/A2_AUDIT.md).

## 1. Priorities and design

| # | Area (the maintainer's priority order) | 1.20.1 design | Replaces (1.12 / 1.16) |
|---|---|---|---|
| 1 | Block entity persistence | `SyncedBlockEntity` base, or a composition helper for consumers with their own base. Named data entries save and load through `saveAdditional` / `load` with stable keys. Unknown keys are ignored and missing keys keep defaults (forward/backward-compatible saves) | `TileEntityDataBase`, `TileEntityBase` (moved from A1, D-A13) |
| 2 | Block entity synchronization | Per-entry dirty tracking. Delta packets go to the players tracking the chunk (`PacketDistributor.TRACKING_CHUNK`, as in 1.16). Full state travels in `getUpdateTag`/`handleUpdateTag` on chunk (re)send, which fixes "client misses updates when out of range" without a dimension-wide broadcast. Dirty flags are cleared on **all** entries after send and after client-side load (1.12 40a5b84) | `TileDataService`, `TileDataTracker`, `SCPacketTileData`, `TileData*` |
| 3 | Inventory abstractions | `ObservableItemHandler` (change callbacks), filtered/limited handlers, large-stack handler, and a `CompositeItemHandler` view over several named handlers. Recipes match against views, never concrete classes (downstream rule "multiple input inventories") | `ObservableStackHandler`, `LargeStackHandler`, `ItemStackHandlerFilter*` |
| 4 | Item capabilities | `ForgeCapabilities.ITEM_HANDLER` with per-side exposure rules (e.g. input on top, output on bottom). A rule table drives `getCapability`, so automation is first class | 1.12 `getCapability` overrides per tile |
| 5 | Fluid capabilities | `ObservableFluidTank` + `ForgeCapabilities.FLUID_HANDLER` with the same side rules. Fluid tile data syncs `FluidStack` deltas | `TileDataFluidTank`, `ObservableFluidTank` |
| 6 | Serialization utilities | NBT and `FriendlyByteBuf` codecs for every entry type: boolean, int, float (epsilon compare, 1.12 f7e4945), enum, string, `ItemStack`, item handler, `FluidStack`, fluid tank. One registry of entry types, so consumers can add their own | `TileData{Boolean,Integer,Float,Enum,String,ItemStack,...}` |
| 7 | Networking | One `SimpleChannel` per Athenaeum (protocol-versioned, `NetworkRegistry.acceptMissingServer` rules documented). The sync packet carries a level + position + entry deltas. Packets are handled on the main thread only. The 1.12 per-mod packet service is replaced by Forge natively (A0) | `PacketService`, `IPacketService`, `SPacketBase` |
| 8 | Capability invalidation | `LazyOptional`s are invalidated in `invalidateCaps()` (block removed, chunk unloaded) and recreated in `reviveCaps()`. A test checks that a stale optional reports not present | n/a (1.12 had no LazyOptional) |
| 9 | Chunk unloading and reloading | The tracker registry is per `ServerLevel`. Entries are removed on `setRemoved()`, `onChunkUnloaded()` and level unload (`LevelEvent.Unload`), and cleared on server stop. This is the **upstream #8 leak fix** made structural: there are no global maps keyed by block entity and no `ThreadLocal`; client and server state are separate per logical side | `ThreadLocal` trackers (1.12 27723e0) |
| 10 | Multiplayer consistency | Server-authoritative: clients never write entries. Every tracking player gets the full state on chunk send and deltas afterwards, so a late joiner matches an early one. Side-specific effects run on the server only (1.12 c1d3f08: spawn items only server-side) | — |

## 2. Upstream fixes carried forward (A2 regression guards)

| Fix (athenaeum-1.12) | What went wrong | A2 guard |
|---|---|---|
| **26e8d87 "Fix #8"** (2021-09-19) | **Memory leak:** a removed tile's tracker was dropped from the update list but stayed in `dataTrackerMap`, keeping every unloaded or broken tile reachable | Per-level registry with removal on `setRemoved`/`onChunkUnloaded`/level unload. GameTest: place 50 block entities, remove them, unload; the registry size returns to baseline. A debug command reports the registry size for manual checks |
| d4d15a1 | Clients out of range missed updates | Full state in the chunk update tag + `TRACKING_CHUNK` deltas (§1.2); GameTest on the update tag round trip |
| 27723e0 | Shared tracker lists were mutated from server and client threads | Per-side, per-level registries; all mutations on the owning main thread (assertions in dev) |
| 90d80b9 / 710c1f8 | A tile without a world crashed the send | Sends skip block entities without a level or with an unloaded chunk; no NPE paths |
| 40a5b84 | Client-side NBT read set dirty flags that were never cleared, so "on change" code ran every tick | Clear all dirty flags after send and after client load; GameTest: load from NBT and expect no dirty entries |
| c05b432 / f7e4945 | Float entries resent every tick because of exact comparison | Epsilon comparison for float entries (harness test) |
| c1d3f08 | Items duplicated/desynced when a helper spawned items on both sides | Item-spawning helpers are server-only by contract (javadoc + `Level#isClientSide` guard) |
| 4b742b9 | Client monitor updated while paused | Any client-side diagnostics pause with the game |

These rows go into TEST_MATRIX when A2 starts. The A0 inventory's 1.16 counterparts stay the code starting point.

## 3. First consumer: Pyrotech crude drying rack

What the 1.12 `TileDryingRackCrude` / `TileDryingRackBase` use from Athenaeum:
- `ObservableStackHandler` (input and output);
- `TileDataItemStackHandler` ×2 and `TileDataFloat` (speed);
- `TileEntityDataBase` via Pyrotech's `TileEntityDataWorkerBase` (progress worker);
- `TickCounter`, `StackHelper` and `BlockHelper`;
- for interaction, `InteractionItemStack` and `ITileInteractable` (A3), and for rendering, `Transform`/`Quaternion` (A4).

A2 slice (Athenaeum first, then Pyrotech on top of it):
1. **Athenaeum:** the persistence, sync, inventory, capability and serialization pieces above, each with testmod GameTests.
2. **Pyrotech:** a crude drying rack block + block entity that has:
   - input and output handlers;
   - the synced `speed` float;
   - the per-slot drying worker with progress, reading recipes through a real recipe type;
   - ~~capability exposure (input from the top, output from below)~~ **Withdrawn (A2.2):** the 1.12 rack exposed no item capability. Adding one would add automation the original never had and bypass the device's interaction rules. The rack exposes only a read-only unsided view (Pyrotech D-27);
   - persistence.

   Player interaction lands in A3 (Athenaeum interaction framework) and rendering in A4. Until then the rack cannot be used by players in game. Its logic, including the 1.12 insertion rule A3 will call, is covered by GameTests.
3. **GameTests in Pyrotech:**
   - ~~hopper inserts an item and the rack dries it; the output can be extracted from below~~. Replaced by: hoppers can neither insert nor extract (no automation, as in 1.12), and the rack dries an inserted item;
   - save/load round trip mid-progress;
   - chunk unload/reload keeps progress;
   - breaking the rack drops its items;
   - capability invalidation after break.
4. **Manual multiplayer check:** a dedicated server plus two clients (`runClient` twice, `--username Dev2` for the second). Both see the same items and progress, and a late joiner matches.

## 4. Downstream flexibility (from DOWNSTREAM_COVERAGE.md §1)
- Inventories compose: Artisan Worktables needs grid + secondary + tools + fluid on one block entity.
- Sync and persistence must also serve menus later (GUI library, A8 candidate). Entries are usable as `ContainerData` sources.
- Capability side rules are data and not subclass overrides, so automation mods (Artisan Automation) see consistent rules.
- No Pyrotech names, recipe types or tiers in any A2 type.

## 5. Exit criteria (A2 audit)
- javac pre-check and harnesses pass in the cloud, then Gradle build + all GameTests pass on the maintainer's machine.
- The leak regression test passes, and every regression guard in §2 has an executed test or documented manual check.
- The crude drying rack works on a dedicated server and with two clients.
- The API tier check (`ApiBoundaryHarness`) still passes, and new packages declare their tier.

## 6. Implementation backlog (tracked; build when the first real consumer needs it)
| 1.12 class | Port plan | First consumers (Pyrotech 1.12) | Trigger |
|---|---|---|---|
| `LIFOStackHandler` | `api.inventory` LIFO handler: last in, first out; count-safe sync through `SyncedItemHandler` | `TileCampfire` (food stack), `TilePileSlag` | Campfire port |
| `DynamicStackHandler` | resizable `ObservableItemHandler` (sync must carry the size) | `TileBloomery`, `TileCompactingBin`, `TileCompostBin`, `hunting/TileCarcass` | Compacting bin or compost bin port |
| `LargeDynamicStackHandler` | resizable `LargeItemHandler` | `TileKilnPit`, `TilePitAsh`, `TileCombustionWorkerStoneItemInItemOutBase` (stone machines) | Kiln pit port |
| `DynamicItemLimitedStackHandler`, `LargeDynamicItemLimitedStackHandler` | variants of the above with a per-item limit | no direct Pyrotech use (1 file references the large variant) | Only if a consumer appears |

These are not built ahead of time (A2.2 instruction). Each arrives with GameTests in the same increment as its consumer.
- A1 closed on 2026-12-04 (run 20261204-103338).

Sources: athenaeum-1.12 @ 7b7ab6a (behaviour and fix history), athenaeum-1.16 @ 34442ed (code starting point, D-A04),
pyrotech-1.12 @ cf71c26 (first consumer). Downstream constraints: DOWNSTREAM_COVERAGE.md §1.

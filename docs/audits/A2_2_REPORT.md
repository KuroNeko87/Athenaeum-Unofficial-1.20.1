# A2.2 report: capabilities and inventories (Athenaeum) + crude drying rack (Pyrotech)

Date: 2026-12-04. Status: **implemented and cloud-checked; in-game verification pending** (nothing below marked
"pending" has run). Requirements are from the maintainer's A2.2 message (sections 1–6). Pyrotech's side: Pyrotech
`docs/audits/M3_DRYING_RACK_SLICE.md`.

## 1. Compilation status (D-A11: cloud and the maintainer's machine reported separately)
| Check | Where | Result |
|---|---|---|
| javac `--release 17` main, `-Xlint:all` | cloud | 0 errors, 0 warnings (76 classes) |
| javac testmod | cloud | 0 errors, 0 warnings |
| ApiBoundaryHarness | cloud | main 771 checks / 19 packages PASS; testmod 42 PASS |
| InventoryHarness (bootstrapped vanilla, D-A23) | cloud | 103/103 PASS |
| SyncedDataHarness, ModuleHarness, CoreHarness | cloud | re-run on the A2.2 code: 29/29, 16/16, 23/23 PASS |
| ForgeGradle build, reobf, verifyReleaseJar, 38 GameTests, restart run, client checks | The maintainer's machine | **pending** (`verify-a1.ps1`) |

## 2. Requirement → implementation → test
### 2.1 Capability infrastructure (D-A21)
| Requirement | Implementation | Test |
|---|---|---|
| Side-specific insertion/extraction | `CapabilityLayout` per face: `ItemAccess` insert/extract rules, slot ranges | harness "insert-only/extract-only/slot range"; GT `capInsertExtractRulesAndFilters`, `capVanillaHoppersRespectFaces` |
| Independent access restrictions | insert rule and extract rule are separate; `extractIf` sees the stack in the slot | harness "extractIf"; GT `capFacesFollowLayout` |
| Unsided queries, documented | only the explicit `unsided` entry; recommended read-only | harness "unsided query uses only the unsided entry"; GT `capFacesFollowLayout` |
| Invalidation and recreation | generation guard; `invalidate()` from `invalidateCaps`; lazy recreation | GT `capStaleReferenceAfterRemovalAndReplacement`, `capInvalidatedOnChunkUnloadHook` |
| Removal and replacement | removed check + new instance has its own generation | GT `capStaleReferenceAfterRemovalAndReplacement` |
| Chunk unload/reload | Forge `onChunkUnloaded` → `invalidateCaps` → guard dead | GT `capInvalidatedOnChunkUnloadHook`, **real** unload: `invRealChunkUnloadReload` |
| Orientation changes | relative faces; facing change recreates capabilities | GT `capRotationRecreatesRelativeFaces`; harness relative/absolute round trip |
| Module disabling | `enabledWhen`: no capability, existing guards inert | GT `capModuleDisabled`; Pyrotech `rackModuleDisabledFreezesAndHides` |
| Server-authoritative operations | guards refuse changes on a client-side block entity | harness "client-side (not mutable)" |
| Simulation vs execution | identical checks; `drain(int)` rule checked on a simulated drain | harness simulate checks; GT `capSimulationNeverMutates` |
| Stale references cannot modify | every call re-checks generation/removed/enabled | harness "stale"; GT removal, replacement, unload, rotation, disable |

### 2.2 Inventories (D-A22)
| Requirement | Implementation | Test |
|---|---|---|
| Combined: slot mapping, boundaries | fixed layout, `handlerIndex`/`localSlot`, out-of-range locked | harness combined block; GT `capCombinedSlotBoundaries` |
| Combined: restrictions, partial ops, simulation | constituent rules apply unchanged | harness; GT `capSimulationNeverMutates` |
| Combined: persistence | view holds nothing; constituents persist | harness "persistence through constituents" |
| Combined: invalid constituents | locked slots, layout unchanged, nothing read or written | harness "invalid constituent" |
| Large: above vanilla limits; integer overflow | `LargeItemHandler` with `Limit`; long arithmetic; clamp | harness (640 stone, ender pearls, Integer.MAX_VALUE) |
| Large: (de)serialization, ItemStack limits | `LargeStacks` (NBT `Count` is a byte in 1.20.1 → `CountLarge`) | harness NBT I/O round trip; GT `invLargeStackPersistence` |
| Large: partial extraction | internal uncapped; external one max stack per call | harness; GT `capOversizedStacksNeverExposed` |
| Large: automation compatibility, no oversized stacks exposed | `ItemAccess` caps view and extraction; `allowOversizedStacks()` opt-in | harness "oversized"; GT `capOversizedStacksNeverExposed` |
| Large: network sync | varint count in `SyncedItemHandler` | harness synced delta; client check "large stack (1000)" |
| Large: chunk unloading | count-safe save | GT `invRealChunkUnloadReload` (900 stone) |
| Large: destruction and drops | `ItemHandlers.dropContents` splits and empties | GT `invBreakDropsExactContentsSplit` |
| Filters: identity, tags, ingredients, NBT, predicates, dynamic | `ItemFilter` factories + `FilteredItemHandler` | harness filter block |
| Filters: independent insert/extract restrictions | handler filter (insert) + `ItemAccess.extractIf` per face | harness, GT `capInsertExtractRulesAndFilters` |
| Filters: no stale tag/recipe data after reload | live tags; Forge ingredient invalidation; `DataReloads` + `perItemCached` | harness "per-item cache drops stale answer"; GT `invFiltersFollowDataReloads` (real datapack reload) |

### 2.3 Automation and downstream compatibility
No integration code was written (as instructed). Design choices that keep them open:
- **Standard capabilities only:** Create, Immersive Engineering, hoppers and pipes need nothing Athenaeum-specific. Vanilla hoppers are tested.
- **Rules as data:** they live in the layout, not in overrides. Artisan Automation and similar mods see consistent rules, and Advanced Mortars and Artisan Worktables compose multi-inventory blocks with `CombinedItemHandler` and slot ranges.
- **Scripting reloads:** CraftTweaker and KubeJS changes arrive as data reloads, which `DataReloads` and live lookups already follow.
- **Progression:** automation cannot bypass device restrictions. A face without an entry exposes nothing, the unsided query never falls back to a face, and device-specific checks belong in the face rules. Pyrotech's crude rack exposes no automation at all, as in 1.12.

### 2.4 Regression tests (section 5)
- **Existing:** all 22 earlier GameTests retained (A1 + lifecycle + A2.1). Total expected: 38 (Athenaeum) + 16 (Pyrotech).
- **New test files:** `CapabilityGameTests` (11) and `InventoryGameTests` (5).
- **How each area is covered:**
  - stale references (4 tests), simulation (harness + GT);
  - partial operations, filters, combined boundaries, large-stack persistence;
  - duplication prevention (harness extract/insert cycles; GT hopper conservation; drops empty the slots);
  - item loss (exact drop totals);
  - **real** chunk reload; server restart (two-run V2R);
  - sync compatibility (`capChangesReachSyncFramework` + client large-stack check).
- **Lifecycle scenarios:** the four scripting configurations run all of these through `L-*-server`/`L-*-client`.

## 3. Known limits and follow-ups
- **Not ported yet:** the `DynamicStackHandler` family and `LIFOStackHandler`, which come with their first consumers.
- **Rotation recreates all capabilities of a relative layout.** This is simpler and safe; consumers re-query anyway.
- **Registry ID warning (AKI-15):** classified as benign; the repeat-run count will confirm it.
- **Still open for A2:** the manual multiplayer check (dedicated server + two clients) and the A2 audit.
## 4. Run 20261204-122657 (the maintainer's machine)
- **Pass:** V1, V3–V9, all 4 client checks (including the 1000-item stack), the restart check (`[restart] VERIFIED`), and all 16 Pyrotech tests plus V6R.
- **Registry warning (AKI-15):** 2 on the first run, then 0, as classified.
- **2 GameTests failed in every server run:**
  1. `invFiltersFollowDataReloads`: a **real bug**. Forge 47 never invalidates cached `Ingredient` item lists, so after the pack was removed the fixed tag ingredient still matched stick. Fixed in `ReloadCounter` (`Ingredient.invalidateAll()` on every tag update) and `ItemFilter` (`getStackingIds()` revalidation). Reproduced and fixed in InventoryHarness (107/107).
  2. `invRealChunkUnloadReload`: a **wrong test assumption**. Every check up to the unload passed (removed, capability dead). Re-requesting the chunk before the server had dropped it revived the same objects instead of reading the disk. The test now accepts both paths, logs which one happened, and also checks that the stale capability stays dead after a revival. Disk persistence is proven by V2R. The Pyrotech twin passed through the disk path; it was made tolerant the same way.
- **Re-run pending.**
## 5. Run 20261204-134131 (the maintainer's machine)
- **Pass:** 37/38 GameTests, including `invFiltersFollowDataReloads`, which confirms the ingredient fix. Also V2R, R-ath 0/0, Pyrotech 16/16 + V6R, all client checks.
- **Fail:** `invRealChunkUnloadReload`. The chunk came back from memory within ~5 ticks (the server was 59 ticks behind), reviving the same block entity, and a handler taken before the unload worked again. This is a real violation of D-A21, not a test artefact.
- **Fix:**
  - `SyncedBlockEntity.clearRemoved()` now starts a new capability generation, so every revival kills earlier handlers by construction, and re-tracks the block entity for sync.
  - The test also checks that the revived block entity is tracked again.
- **Root cause, not yet confirmed:** Forge's `setRemoved()` and `onChunkUnloaded()` both call `invalidateCaps()`, so the old generation should already have ended. The test block now logs `[capdiag]` lifecycle lines at the unload position, so the next run shows the actual sequence. Re-run pending.
## 6. Run 20261204-141422: root cause (correction of §5)
- **§5 was wrong.** The `[capdiag]` log shows the test never observed an unload:
  - the block entity went `clearRemoved` → `onLoad`, and was never removed before the checks;
  - `ServerChunkCache#hasChunk` had returned false for the far chunk while it was still loaded.
- **The real unload worked as designed.** It came ~0.6 s after the test: `onChunkUnloaded` (generation 1→2), then `setRemoved` (2→3).
- **Why it looked like a different bug:** GameTest `thenExecute` assertions do not stop a sequence, and the report shows the last failure. So the earlier "marked removed" assertion had failed unseen in all three runs.
- **No defect in Athenaeum.** The `clearRemoved()` generation bump and re-track are kept as defensive measures.
- **Fix:** both unload tests now wait for the block entity's own removal.
- **Lesson**: read `[capdiag]`-style evidence before changing library code, and do not trust the reported GameTest message to be the first failure.
## 7. Final classification (run 20261204-143226: no failures)
| Item | Kind | Evidence | Outcome |
|---|---|---|---|
| Forge 47 never invalidates cached `Ingredient` items on tag reload | **Confirmed defect** (external, Forge; affects any long-lived ingredient) | GameTest `invFiltersFollowDataReloads` failed in run 122657; reproduced in InventoryHarness by rebinding a tag | Workaround in Athenaeum (D-A24); test passes in 134131, 141422, 143226 |
| `invRealChunkUnloadReload` "reload creates a new instance" | **Test error** (wrong assumption) | run 122657 | Superseded by the next row |
| `invRealChunkUnloadReload` "stale capability works again" | **Test error**: `ServerChunkCache#hasChunk` returned false for a still-loaded far chunk; `thenExecute` assertions don't stop a sequence and the last failure is reported | `[capdiag]` log, run 141422: no unload before the checks; the real unload (onChunkUnloaded 1→2, setRemoved 2→3) invalidated correctly | Tests wait for the block entity's own removal; passes in 143226 |
| Same `hasChunk` flaw in Pyrotech `rackRealChunkUnloadReload` | **Test error** (latent; passed by timing) | code review after 141422 | Hardened the same way; passes |
| New generation + re-tracking in `SyncedBlockEntity.clearRemoved()` | **Defensive improvement** (no observed bug depends on it) | `LevelChunk#setBlockEntity` revives through `clearRemoved()` | Kept, documented (D-A21) |
| `[capdiag]` lifecycle logging on the test block at the unload position | **Diagnostic** (testmod only) | gave the root cause in 141422 | Kept for future unload regressions |
| Registry ID warning | **Not a defect** (first load of an older world) | 2 then 0 (run 122657); 0/0 since | AKI-15 closed |
| Item loss in 1.12 rack (truncated results, deleted input) | **Original-behaviour defects, fixed deliberately** | Pyrotech D-27 | GameTests pass |

**Retained regression tests:**
- `invRealChunkUnloadReload` (with the stale-handler check);
- the Pyrotech twin of that test;
- `invFiltersFollowDataReloads`;
- the InventoryHarness ingredient rebind.

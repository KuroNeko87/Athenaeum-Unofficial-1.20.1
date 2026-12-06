# A2 audit: block-entity data, sync, inventories, capabilities, networking

Status: **CLOSED** (2026-12-04, 22:40). All of §6 is done: the manual and multiplayer checks (Pyrotech `docs/audits/A2_MULTIPLAYER_CHECK.md`) and the texture restore (Pyrotech KI-16). The infrastructure is verified; the crude drying rack's gameplay (A3 interaction, A4 rendering) is deferred, as listed in §5.

Reports this audit summarizes: A2.1 (CHANGELOG, TEST_MATRIX), `audits/A2_2_REPORT.md`, Pyrotech `docs/audits/M3_DRYING_RACK_SLICE.md`.

## 1. Verification status
| Layer | Evidence | Result |
|---|---|---|
| Cloud javac (`--release 17 -Xlint:all`) | main, testmod, Pyrotech main + gametest | 0 errors, 0 warnings |
| Cloud harnesses | SyncedDataHarness 29, InventoryHarness 107, ModuleHarness 16, CoreHarness 23, DryingSpeedHarness 20, PyrotechModulesHarness 4 | all PASS |
| API boundaries | ApiBoundaryHarness (main + testmod) | PASS |
| ForgeGradle build, reobf, release-jar checks (no test content) | run 20261204-143226 V1, V5, V9 | PASS |
| Athenaeum GameTests | run 20261204-143226: **All 38 required tests passed**, in V2 and in all four scripting scenarios (none, CraftTweaker, KubeJS, both) | PASS |
| Pyrotech GameTests | run 20261204-143226 V6: **All 16 required tests passed** | PASS |
| Server restart persistence | V2R and V6R: `[restart] VERIFIED` (state written by run N, read back by run N+1 from disk) | PASS |
| Client sync (integrated server) | L-*-client: full update, deltas, 1000-item stack, 4/4 scenarios | PASS |
| Dedicated server + two clients | A2_MULTIPLAYER_CHECK MP1–MP10 | **done** 2026-12-04 (KuroNeko87; logs reviewed, no errors) |
| Manual drying-rack checks | A2_MULTIPLAYER_CHECK M1–M5 | **done** 2026-12-04 (KuroNeko87) |

The release-jar checks, the server/client start checks (V3, V4, V7, V8) and the registry-warning count (0/0) also passed in 143226.

## 2. Verified infrastructure (Athenaeum)
| Priority (KuroNeko87) | What exists | Verified by |
|---|---|---|
| Block-entity persistence | `SyncedBlockEntity`, `SyncedDataSet` (`AthenaeumData`, tolerant load) | GT persistence/tolerant load; restart V2R |
| Synchronization | per-entry dirty tracking, full update tag + `TRACKING_CHUNK` deltas, send intervals | GT sync suite; client checks |
| Inventories | observable, filtered, large-stack (count-safe), combined | InventoryHarness; GT inventory suite |
| Item/fluid capabilities | `CapabilityLayout` / `ManagedCapabilities`: per-face rules, explicit unsided view, oversized-stack cap | GT capability suite incl. vanilla hoppers |
| Serialization | entry codecs incl. `LargeStacks` (CountLarge NBT, varint wire) | harnesses; GT |
| Networking | `athenaeum:main` channel, protocol "1" | client checks (integrated); dedicated: MP1 passed (no channel or protocol mismatch) |
| Capability invalidation | generation guard; removal, unload, rotation, disable, revival | GT stale-reference tests; real unload |
| Chunk unload/reload | per-level tracker, explicit release, re-track on revival | GT `syncTrackerReleases…`, `invRealChunkUnloadReload`; MP7 passed (rack stopped while away, resumed with progress kept) |
| Multiplayer consistency | server-authoritative guards; full state on join | design + GT; MP4–MP8 passed (both clients agree; late join sees current state) |
| Reload safety | `DataReloads`, filters follow tags/recipes, Forge ingredient workaround (D-A24) | GT `invFiltersFollowDataReloads`; harness rebind |
| Diagnostics | `/athenaeum sync_stats` (server, ops), `/athenaeum_client inspect` (client, read-only) | used by MP checks |

## 3. Upstream regression guards (A2_PLAN §2)
| Guard | Status |
|---|---|
| 26e8d87 #8 tracker leak | GT: 9 block entities placed, one unloaded via hook, rest removed → baseline. GT real unload: untracked, re-tracked after reload. Manual: `sync_stats` in MP7 did not catch the drop (read too soon); the GameTests above cover it. The plan said 50 block entities; 9 covers the same code path, documented here |
| d4d15a1 out-of-range clients | full state in the update tag (GT round trip, client checks); late joiner MP8 passed |
| 27723e0 cross-thread lists | per-level registries; off-thread calls rescheduled onto the server thread (no shared mutable lists). Verified by design, no dedicated test |
| 90d80b9 / 710c1f8 world-less tile crash | sends skip removed/unloaded block entities; world-less instances used in GTs (update-tag round trips) never crash. No dedicated test |
| 40a5b84 dirty after client load | GT `syncPersistenceRoundTrip` asserts not dirty after load |
| c05b432 / f7e4945 float resend | harness epsilon + GT no-op writes |
| c1d3f08 two-sided item spawn | `ItemHandlers.dropContents` server-only; GT exact drop totals (Athenaeum + Pyrotech) |
| 4b742b9 paused client monitor | n/a: no client monitor exists |

## 4. Defects, test errors, defensive changes
See A2_2_REPORT §7 (final classification). In short:
- **One confirmed defect, external:** Forge does not invalidate ingredients on tag reload. Worked around (D-A24).
- **Two test errors:** the chunk-unload test assumptions (AKI-17).
- **One defensive improvement:** the generation bump and re-track in `clearRemoved()`.
- **Deliberate 1.12 item-loss fixes:** Pyrotech D-27.

## 5. Deferred: not claimed by A2
**Gameplay functionality (Pyrotech crude drying rack):**
- player interaction: click zones, insert/extract, scroll (**A3**);
- item and progress rendering and progress particles (**A4**);
- JEI / Patchouli / Jade (M8);
- CraftTweaker/KubeJS biome-speed hook (M9);
- GameStages (D-07);
- the normal and stacked drying rack.

The rack is **not feature-complete**.

**Infrastructure backlog** (A2_PLAN §6; built with their first consumers):
- `LIFOStackHandler`: campfire;
- the `DynamicStackHandler` family: compacting bin, compost bin, kiln pit, …

**Not claimed:**
- no automation integration code (Create, IE, pipes, CraftTweaker/KubeJS-specific code, Artisan Worktables, Advanced Mortars): the design keeps them possible (A2_2_REPORT §2.3);
- no GUI/menu work (A8).

## 6. To close A2
1. ✅ Pyrotech KI-16: KuroNeko87 runs `tools/restore-upstream-textures.ps1`; the five files are re-staged and confirmed they are byte-identical to the upstream archive entries. Done: all 5 identical to `pyrotech-1.12@cf71c26` entries, no `caBX` chunk, SHA-256 match the pinned values.
2. ✅ A2_MULTIPLAYER_CHECK: MP1–MP10 (incl. MP2b) and M1–M5 PASS, with logs reviewed. Done; MP6, MP7, MP10 completed in the 22:32 session; the MP7 tracked-count drop is covered by GameTests (see that file).
3. ✅ Fill §1 rows marked pending, set Status to CLOSED, update PROJECT_STATUS.

A3 (interaction and click-zone framework) starts next.

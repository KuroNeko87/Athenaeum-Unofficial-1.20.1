# A3 audit: physical interaction and click-zone framework

Status: **CLOSED** (2026-12-05, full regression run 20261205-003310: 18 checks, no failures). Date: 2026-12-05.

Plan and decisions: docs/A3_PLAN.md (approved 2026-12-04; refinements §8, progress §9), DECISION_LOG D-A10, D-A25–D-A32, Pyrotech D-30.

## 1. Verification status
| Layer | Evidence | Result |
|---|---|---|
| Cloud javac (`--release 17 -Xlint:all`) | Athenaeum main (112 classes) + testmod, Pyrotech main + gametest | 0 code warnings (7 classpath notes about Guava's error-prone annotations: environment) |
| Cloud harnesses | InteractionHarness 102 (1.12 rotation equivalence, inverses, side mapping, Pyrotech rack shapes, slab clip == vanilla `AABB#clip` on 5000 rays, ordering, eligibility, degenerate rays, builder validation, scroll packet round trip) | 102/102 PASS |
| API boundaries | ApiBoundaryHarness main (1046 checks) + testmod (72) | PASS |
| Athenaeum GameTests | run 20261205-000108: **All 56 required tests passed** (38 earlier + 18 A3: 8 core, 7 item slot/tool, 3 scroll) | PASS |
| Restart persistence | V2R (Athenaeum, 20261205-000108), V6R (Pyrotech, 20261205-002820) | VERIFIED |
| Scripted client vs dedicated server | V10, run 20261205-001608: 6/6 server checks, 18 client checks | PASS |
| Pyrotech | V5 build, V6 **All 19 required tests passed** (16 earlier + 3 rack interaction), run 20261205-002820 | PASS |
| Registry warnings | 0 on every repeat run (first runs on older worlds: new test blocks, AKI-15) | INFO |
| Full regression (all steps incl. lifecycle scenarios) | run 20261205-003310: V1–V10 (V2 56/56, V6 19/19, V10 6/6 + 18 client checks), V2R/V6R VERIFIED, V9 jar mode, L-{none,crafttweaker,kubejs,both}-{server,client} (56/56 in each scenario); registry warnings 0/0 | **PASS** (18/18) |

## 2. What A3 delivers (Athenaeum, consumer-neutral)
| Concern | Where | Verified by |
|---|---|---|
| Zone geometry, coordinate convention (normalized canonical NORTH, `pixels`) | `InteractionZone`, `InteractionLayout` | harness, GT |
| Coordinate transformations (equal to 1.12) | `ZoneSpace` | harness |
| Hit detection | `internal.ZoneTracer` (allocation-free slab clip) | harness, GT |
| Selection (priority, distance, declaration order) | `internal.ZoneOrdering` | harness, GT `intPriorityDistanceDeclaration` |
| Context, result semantics (PASS / handled / FAIL) | `InteractionContext`, `Interaction` (D-A31) | GT `intResultSemantics` |
| Execution, gating, pre-interaction event | `internal.InteractionExecutor`, `InteractionEvent` | GT `intEventContextAndCancellation`, `scrollRespectsEventAndServerSwitch` |
| Server validation (shared by click and scroll) | `internal.InteractionValidator`, `ScrollRequests` | GT `intInvalidRequestsRunNothing`, `scrollRequestsAreValidatedOnTheServer` |
| Click consumption, sneaking, fall-through (same rule on both sides) | `Interactions.use` (D-A26) | GT `intConsumptionAndSneaking`, `intFallThroughIsGeometric`, V10 |
| Item slots (1.12 `InteractionItemStack`) incl. creative policy | `ItemSlotInteraction` | GT (7), V10 |
| Custom interactions without a library class | test mod `ToolTestBlockEntity` | GT `toolCustomInteractionWithoutLibraryClass` |
| Scroll input and network (protocol "2") | `internal.client.ClientInteractionEvents`, `ScrollInteractionPacket` | harness, GT, V10 |
| Client outline (+ option) | `internal.client.ZoneOutlineRenderer`, `AthenaeumClientConfig` | V10 (pick), optional manual look |
| Reusable verification tooling | `verify-a1.ps1 -Steps scripted`, `ScriptedInteractionServer/Client` | V10 |

## 3. Pyrotech: crude drying rack (first consumer)
- `CrudeDryingRackBlock#use` forwards to `Interactions.use`; the block entity declares one zone with an `ItemSlotInteraction` (1.12 routing, `CreativePolicy.KEEP`, module gate). No device-specific click code.
- Verified by `CrudeDryingRackInteractionGameTests` (3): zone under four facings, routing and removal, timer start/reset, scroll, creative, module gating, nothing placed against the rack.
- **State (refinement R11):** interactions done; **not core-gameplay complete** until A4 (item rendering, particles) and the single post-A4 manual session; **not full parity** until A5 (GameStages, D-07). Pyrotech KI-14.

## 4. Deviations from 1.12 (all documented)
| Deviation | Why | Record |
|---|---|---|
| Interactions run only on the server; the client returns SUCCESS without simulating | No client/server divergence | D-A26 |
| Server ray from the server-side eye through the validated hit point, plus an obstruction check | No zone-edge misses from look lag; no clicking through blocks | D-A25 |
| Explicit priority; declaration order as the final tie-breaker | Deterministic overlap handling | D-A10, D-A31 |
| Scroll only takes the wheel when a zone reacts to scrolling | Hotbar still scrolls elsewhere | A3_PLAN §9 |
| Scroll rate limit, server-side sneak check, server switch | Defensive; protection gap | D-A32 |
| A failed scroll insertion no longer reports success or calls `onInsert` with zero items | 1.12 defect | A3_PLAN §9 |
| Creative players keep their held stack (Pyrotech choice; library default stays 1.12) | Vanilla convention | Pyrotech D-30 |

## 5. Known limitations and deferred work
- **Scroll and protection mods** (D-A32): a mod that only listens to Forge's `RightClickBlock` cannot block scroll insert/extract; servers can switch scroll off. Right clicks are fully covered.
- **Fall-through layouts** (opt-in only): client and server compute the consume decision with their own eye positions, so a click exactly on a zone edge can differ by one frame of movement. No current consumer uses fall-through.
- **Outline** marks where a click starts; a server-side PASS to a lower zone is not predicted (no simulation, by design).
- **Creative overflow:** vanilla `Inventory#add` discards what does not fit for creative players; extraction in creative follows that.
- **Deferred to their first consumers (D-A28):** tool and fluid interaction helpers, multiblock (extended) positions, UP/DOWN facings, left-click (`ATTACK`).
- **Findings during A3, classified:**
  - test-tooling defects: `-Steps a,b` parsed as one step (run 20261204-233117, fixed); scripted client could not sneak in an unfocused window (run 20261205-001056, fixed);
  - documentation error: 7 vs 8 core GameTests (corrected);
  - implementation defects: none found in A3 code; one inherited 1.12 defect fixed (zero-quantity `onInsert`).

## 6. To close A3
1. ✅ One full regression run on the maintainer's machine (run 20261205-003310, all PASS): `verify-a1.ps1` with no `-Steps` (all steps: build, GameTests + restart, dedicated server, client, scripted, Pyrotech, Maven, the four lifecycle scenarios).
2. ✅ §1 filled, Status CLOSED, PROJECT_STATUS updated.

Manual: none required for A3. Optional: the 3-minute outline look (A3_PLAN §9). The mandatory gameplay session comes after A4.

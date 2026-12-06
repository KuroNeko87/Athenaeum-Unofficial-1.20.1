# A3 plan: physical interaction and click-zone framework

Status: **APPROVED** by KuroNeko87 on 2026-12-04 (plan, D-A10, D-A25–D-A30, Pyrotech D-30), with the implementation refinements in §8. Progress: §9.

Inputs:
- ARCHITECTURE §4.6 (the 1.12 → 1.20.1 mapping);
- the 1.12 sources, read again for this plan: `interaction.*` in athenaeum-1.12 @ 7b7ab6a, and `TileDryingRackCrude`/`BlockDryingRack` in pyrotech-1.12 @ cf71c26;
- the verification policy (2026-12-04);
- DOWNSTREAM_COVERAGE (Artisan Workstumps and Advanced Mortars use the same mechanism).

## 1. What 1.12 does (behaviour to preserve)
| Aspect | 1.12 behaviour |
|---|---|
| Zones | Each block entity returns an array of `IInteraction`s. Each has an AABB in block space, drawn for a NORTH-facing block, and a set of allowed hit sides. |
| Orientation | `getTileFacing` (horizontal only). The ray, not the zones, is rotated into NORTH space. |
| Hit detection | The block's `collisionRayTrace` attaches the list of zones the ray crosses, sorted by distance. |
| Order | Zones are tried nearest first. The first one whose `interact` returns true stops the search. |
| Click consumption | `onBlockActivated` returns true whenever the block entity is interactable and its cooldown is 0, **even when no zone handled the click**. So the arm swings and a held block item (a sapling, say) is never placed against the block. Sneaking with an item in hand skips `onBlockActivated` (vanilla), so it places the item as usual. |
| Hands | Main hand only by default (`allowInteractionWithHand`). |
| Server check | The server ignores the client's hit point. It re-traces from the player's eyes along the look vector (5 blocks) and requires the hit block to be this one, or an "extended" position for multiblocks. |
| Client | `interact` also runs on the client, with insertions simulated (`world.isRemote`), so its result matches the server's. |
| Scroll | While sneaking, the mouse wheel over a block with zones is cancelled client-side and sent to the server as `MouseWheelUp/Down` (packet: pos, delta, side, hit vector). |
| Item zones | `InteractionItemStack`, one slot over several handlers (the rack: `[input, output]`).<br>• **Click with empty hand:** extract the whole slot; the item goes to the inventory, or is dropped if full; pickup sound at 0.25 volume.<br>• **Click with an item:** insert as much as the handler takes, into the handler chosen by `getInsertionIndex`; the held stack shrinks, **also in creative**.<br>• **Scroll down:** extract 1.<br>• **Scroll up:** insert 1, from the held stack or else from the first matching inventory stack. |
| Other types | `InteractionUseItemBase`: tool use with allow/do/post hooks, damages the item, `IInteractionItem` hook on items. `InteractionBucketBase`: fluid containers. |
| Gating | Per-block-entity cooldown; GameStages through `getStages()`. |
| Rendering | `TESRInteractable`: items in zones, count text, a ghost of the held item. This is A4. |

**Crude drying rack (1.12):**
- one zone, the rack's whole box (`AABB_NORTH`), clickable from every side;
- two handlers, `[input, output]`;
- insertion index: the occupied handler if one is occupied; otherwise input if the held item has a recipe, else output. So any item can be hung on the rack, and non-recipe items simply stay there.
- Our `insertionIndex(slot, held)` already implements this rule and is GameTested.

## 2. Architecture (1.20.1)
Packages:
- `api.interaction`: stable API;
- `internal.interaction`: resolver, packet, client hooks.

Nothing here knows about Pyrotech.

### 2.1 API surface
| Type | Role (1.12 counterpart) |
|---|---|
| `Interactable` (implemented by a block entity) | `interactionLayout()`; `interactionFacing(state)`, default NORTH; `canInteract(player)`, default true (the A5 stage hook plugs in here); `interactionCooldown()`, default 0. (`ITileInteractable`) |
| `InteractionLayout` | Immutable list of zones built once per block entity. A builder, like A2's `CapabilityLayout`. |
| `InteractionZone` | Canonical NORTH `AABB`; allowed hit sides (default: all); hands (default: main hand); types (default: all); `priority` (default 0, D-A10); an optional `enabled` predicate (`isEnabled`); its `Interaction`. (`IInteraction` + `InteractionBase`) |
| `Interaction<T>` | `InteractionResult interact(InteractionContext<T>)`. **Server only.** PASS falls through to the next zone. |
| `InteractionContext<T>` | The block entity (resolved fresh from the level at that moment), level, pos, state, player, hand, `InteractionType`, canonical hit side and hit point. |
| `InteractionType` | `USE`, `SCROLL_UP`, `SCROLL_DOWN`. Open for `ATTACK` later (D-A28). |
| `ItemSlotInteraction` | Full `InteractionItemStack` behaviour: several handlers, insertion-index and insert-count hooks, validation, extract to inventory or drop, scroll ±1 with the inventory search, `onInsert`/`onExtract` hooks, pickup sound. |
| `Interactions` | Static entry points: `use` (from `Block#use`), the scroll handler, and `pick` (client: which zone is under the crosshair). |

### 2.2 Server flow for a right click (D-A25, D-A26)
1. The block's `use` calls `Interactions.use`.
   - **Client:** return SUCCESS when the block entity is interactable (arm swing, 1.12 parity). Nothing is simulated and nothing is changed.
   - **Server:**
     1. Gate: `canInteract`, then the cooldown, then a cancellable `InteractionEvent` for protection mods (D-A29).
     2. Derive the ray from the player's **server-side eye position** through the client's hit point. Vanilla has already confined that hit point to the block's cube and checked reach.
     3. `level.clip` from the eyes to the hit point must reach this block, so nothing can be clicked through another block.
     4. Move the ray into block space and rotate it into NORTH space, using 1.12's rotation algorithm. Extend it 2 blocks both ways, as 1.12 did, so rays starting inside the block still work.
     5. Clip every enabled zone that allows this hand, side and type. Sort by **priority (higher first), then distance (nearer first)**.
     6. Call `interact` on each in turn until one returns SUCCESS or CONSUME.
     7. Return CONSUME, whether or not a zone acted (1.12 parity); a block can opt into falling through instead.
2. The resulting state reaches every client through A2 sync. The client never predicts contents.

**Why the eye-to-hit-point ray instead of 1.12's look vector:**
- The look vector on the server can be a tick behind the client's, which causes misses at zone edges.
- The hit point arrives in the vanilla use packet, which vanilla already validates.
- The eye position is the server's own, and the obstruction check stops clicking through walls.

### 2.3 Scroll (sneak + mouse wheel)
- **Client (`InputEvent.MouseScrollingEvent`):** when the player is sneaking and the crosshair is on an interactable block whose ray crosses at least one zone, send `ServerboundInteractionScroll` (pos, direction, hit point) and cancel the event, as 1.12 did.
- **Server:** run the same steps as for a click, with these extra checks:
  - the player is alive and not a spectator;
  - the chunk is loaded;
  - reach, using Forge's `canReach`;
  - the hit point is finite and inside the block's cube, with vanilla's tolerance;
  - `level.mayInteract`;
  - a small per-player rate limit (new, defensive).
- The type is `SCROLL_UP/DOWN` and the hand is always the main hand.
- The channel protocol goes from "1" to "2", because a new message changes the wire format. A mismatched client is refused at join, which is what the A2 channel check already does.

### 2.4 Client highlight
- `RenderHighlightEvent.Block`: when the crosshair ray crosses a zone, draw the outline of the chosen zone, rotated into world space, instead of the block's shape. That gives 1.12's per-slot boxes.
- The geometry is the same code the server uses, so what is highlighted is what will be clicked.
- A block can opt out.

### 2.5 Downstream fit
- Zones are data plus a callback, with no fixed slot layout, tier or block class (DOWNSTREAM_COVERAGE row "Custom interaction zones").
- Tool use (Artisan Workstumps, Pyrotech's chopping block), mortars (Advanced Mortars) and fluid containers are plain `Interaction` implementations over the same core. `ToolInteraction` and `FluidContainerInteraction` ship with their first real consumer (D-A28).
- A test-mod block proves now that the core supports a tool hit with a cooldown and item damage, without a library class.
- Automation and interactions both act on the block entity's own handlers, so each device's restrictions apply to players and pipes alike. Neither path can bypass them.

## 3. Milestones
Sizes are in work sessions; testing follows the 2026-12-04 policy.

| # | Content | Tests (targeted) | Size |
|---|---|---|---|
| A3.1 | Core: `Interactable`, layout and zones, geometry (rotation, clip, sorting), `Interactions.use` and the server flow, `InteractionEvent`, `InteractableBlock` | Harness: 1.12 rotation equivalence (golden values from the 1.12 formula) for 4 facings, clip and sort, priority, sides, ray starting inside the block. GameTests: a 4-zone shelf in the test mod, clicked through the real vanilla path (`ServerPlayerGameMode.useItemOn`) with a fake server player, for 4 facings × 4 zones, overlap and priority, obstruction, a hit outside every zone, hand and side filters, `canInteract`, cooldown, consumption (a held sapling is not placed; sneak + item places it), block removed between ticks | 2 |
| A3.2 | `ItemSlotInteraction` (1.12 parity), test-mod tool-hit block (custom `Interaction`: cooldown + item damage) | GameTests: insert, extract, two handlers with an insertion index, full inventory → drop, sound event, scroll ±1 with the inventory search, creative behaviour per the consumer's setting | 1–2 |
| A3.3 | Scroll: client handler, C→S packet, server validation, rate limit; protocol "2" | Harness: packet round trip, rejection of NaN and out-of-range values. GameTests: server handler with valid and hostile payloads (far away, unloaded, wrong block, spectator, outside the cube, flood) | 1 |
| A3.4 | Client highlight; scripted-client harness against a dedicated server (D-A30) | Scripted client (one, automatic): connects to a dedicated test server, aims at the test blocks, makes real right clicks and real scroll events, checks the synced results and the zone the client picks; it also proves the client changes nothing locally | 1–2 |
| A3.5 | Pyrotech: the crude drying rack through `ItemSlotInteraction` (§4) | Pyrotech GameTests for the rack's **own** rules only (§5) | 1 |
| A3.6 | A3 audit; full regression suite (`verify-a1.ps1` plus the new steps) | full suite, once | <1 |

**Total: 6–8 sessions**, as ROADMAP estimated.

## 4. Pyrotech: crude drying rack as the first consumer
- **Zone:** one, the rack's box in NORTH space (`0,11,0 → 16,16,5`), all sides. Its facing comes from the block's `FACING`.
- **Interaction:** `ItemSlotInteraction` over `[input, output]`, slot 0, insertion index from the existing `insertionIndex`. Everything else uses the library defaults, which equal 1.12's.
- **`CrudeDryingRackBlock#use`:** forwards to `Interactions.use`. No device-specific click code.
- **`canInteract`:**
  - false while the `tech.basic` module is disabled (A2 already freezes and hides the rack then);
  - GameStages gating (`STAGES_DRYING_RACK_CRUDE`) waits for D-07 / A5.
- **Creative:** see Pyrotech D-30.
- **Not in A3:** item rendering on the rack, the held-item ghost and progress particles. These are A4. **The rack becomes feature-complete at the end of A4**, after the single manual gameplay session in §5.

## 5. Testing strategy (proportionate)
**Automated (the default):**
- Geometry and packets: cloud harnesses.
- Server behaviour, through the real vanilla code paths: test-mod GameTests.
- Client-to-server path and client highlight: one scripted client against a dedicated server. This replaces manual multiplayer for the new packet; A3 does not change synchronization, so A2's verification stands.
- Pyrotech tests only the rack's own rules:
  - insertion routing (recipe → input, other → output);
  - the occupied-handler rule;
  - extracting each handler;
  - scroll ±1;
  - creative per D-30;
  - module disabled;
  - its zone under 4 facings;
  - a sapling is not placed against it.

  Pyrotech does **not** re-test zone math, sync, packet validation or capability rules.

**Full regression suite:** once, at A3.6.

**Manual:**
- **A3, optional, about 3 minutes, one client:** look at a test-mod shelf and the rack, and judge whether the highlight boxes feel right.
- **After A4, mandatory, one session, about 10 minutes, one client:** the rack's gameplay as a whole: clicking, scrolling, what is rendered, sound, feel against 1.12. Setup and evidence collection are scripted.
- No multi-client manual test is planned.

## 6. Decisions for approval
| ID | Decision | Recommendation |
|---|---|---|
| D-A10 (open since A0) | Optional zone priority (default 0, ties broken by distance) and an `ATTACK` type | Approve **priority**. **Defer `ATTACK`**: no 1.12 Pyrotech device uses left click (the chopping block and the hammers work by right click); add it with a consumer that needs it |
| D-A25 | Server hit derivation: a ray from the server-side eye through the client's hit point, which vanilla validates, plus an obstruction clip; 1.12 re-traced along the look vector | Approve: same authority, no edge misses from look-vector lag |
| D-A26 | Execution model: interactions run **only on the server**, and the client returns SUCCESS whenever the block is interactable. 1.12 also ran `interact` on the client in simulate mode. Clicks are consumed even when no zone acts (1.12 parity); a block can opt into falling through | Approve: removes client/server divergence and keeps 1.12's feel (arm swing, no accidental block placement) |
| D-A27 | API shape as in §2.1: immutable layout + zones + a single server-side `interact` | Approve |
| D-A28 | A3 scope: core, `ItemSlotInteraction`, scroll, highlight. `ToolInteraction`, `FluidContainerInteraction`, extended (multiblock) positions, UP/DOWN orientation and `ATTACK` are designed for, but built with their first consumers (backlog, like LIFO/dynamic inventories) | Approve: same rule KuroNeko87 set for inventories |
| D-A29 | Protection-mod compatibility: a cancellable `InteractionEvent` before every interaction (click and scroll), plus `level.mayInteract` for scroll. Clicks already pass Forge's `RightClickBlock` event, which claim mods use | Approve |
| D-A30 | Invest in a reusable scripted-client harness against a dedicated server (quick-play connect, scripted actions, log markers), in the test mod and the verification script | Approve: it replaces repeated manual multiplayer checks from now on |
| Pyrotech D-30 | Creative mode: 1.12 shrank the held stack on insertion even in creative. Vanilla convention keeps it | Recommend the vanilla convention (no consumption in creative), as a documented deviation. Alternative: strict 1.12 parity |

## 7. Risks
| Risk | Mitigation |
|---|---|
| `Player#getBlockReach` and the vanilla hit validation differ from 1.12's fixed 5 blocks | Use Forge's reach attribute. A GameTest at the edge of reach pins the behaviour |
| A protection mod that hooks only `RightClickBlock` misses scroll | D-A29 event, documented in API_CONTRACTS |
| Items appear a sync step after the click (A2 send interval) | A4 usability check. Item handlers can sync every tick if it feels slow |
| The scripted-client harness is new tooling | It builds on the existing `LifecycleClientDriver` and the quick-play launch options of 1.20.1. If quick play fails in the dev runtime, fall back to a client-side auto-connect from the driver |

## 8. Implementation refinements (KuroNeko87, 2026-12-04)
Refinements inside the existing milestones; no new milestones and no new manual checks.

| # | Refinement | Where | How |
|---|---|---|---|
| R1 | Semantics of every `InteractionResult` | A3.1 | D-A31: PASS falls through; SUCCESS/CONSUME/CONSUME_PARTIAL stop; FAIL stops and never lets another zone act. GameTest `intResultSemantics` |
| R2 | Deterministic order on equal priority and distance | A3.1 | Declaration order as the last key; distances quantized (D-A31). Harness + GameTest `intPriorityDistanceDeclaration` |
| R3 | Can scroll use Forge's protection pathways without triggering right-click behaviour? | A3.3 | **Investigated: no** (D-A32). Forge 47's only interaction events for blocks are `PlayerInteractEvent.RightClickBlock`/`LeftClickBlock`, which are behaviour hooks as well as protection hooks; posting `RightClickBlock` for a scroll would run ordinary right-click behaviour of other mods. Scroll uses `Level#mayInteract`, `InteractionEvent` and a server switch; the remaining limitation is documented in API_CONTRACTS |
| R4 | Resolve the zone before any zone-specific cancellable event; cancellation must not let another zone act | A3.1 | D-A31; GameTest `intEventContextAndCancellation` |
| R5 | Public coordinate convention | A3.1 | Normalized canonical block space + `pixels(...)` builder (`InteractionZone` javadoc, `ZoneSpace`) |
| R6 | Keep right click, sneak + held item, and sneak + scroll distinct | A3.1 / A3.3 | Vanilla's sneak rule is untouched (sneak + item never reaches the block); GameTest `intConsumptionAndSneaking`. Scroll requires sneaking (A3.3) |
| R7 | Server checks sneaking for scroll; rate-limit state cleaned up | A3.3 | Done: `ScrollRequests` refuses requests from players not sneaking on the server; per-player state (one record per player, reset every tick) is removed on logout and cleared on server stop. Dimension changes need no cleanup: the window is keyed by player and tick only. GameTests `scrollRequestsAreValidatedOnTheServer`, `scrollRateLimitAndCleanup` |
| R8 | Outline = highest-ranked eligible candidate, no client simulation; config option to disable | A3.4 | Done: `ZoneOutlineRenderer` draws `Interactions.pick` (the server's first candidate; GameTest `intZonesFollowFacing` and the scripted client compare them). Server-side PASS fall-through is not predicted: the outline marks where the click starts. Client option `interaction.show_zone_outlines` in `athenaeum-client.toml` (default true). No network traffic; allocations only while an interactable block is targeted |
| R9 | Fall-through: same semantics on client and server | A3.1 | D-A31 (geometric decision, shared code); GameTest `intFallThroughIsGeometric` |
| R10 | Creative behaviour configurable per consumer | A3.2 | `ItemSlotInteraction` (and later tool interactions) take a creative policy; Athenaeum imposes no project-wide rule. Pyrotech chooses the modern convention (D-30) |
| R11 | Separate "core gameplay complete" (after A4) from "full feature parity" | docs | Pyrotech KI-14 and PROJECT_STATUS: GameStages gating waits for A5 / D-07 |

## 9. Progress
| Milestone | State | Evidence |
|---|---|---|
| A3.1 Core | **done**: verified on the maintainer's machine, run 20261204-233313 (all 46 GameTests, incl. the 8 new ones) | javac main + testmod 0 warnings; InteractionHarness 93/93; ApiBoundaryHarness main + testmod PASS; 8 new GameTests (batch `interaction`) |
| A3.2 Item slots + tool proof | **done**: verified on the maintainer's machine, run 20261204-234845 (all 53 GameTests) | javac 0 warnings; ApiBoundaryHarness main (1032 checks) + testmod (62) PASS; 7 new GameTests |
| A3.3 Scroll | **done**: verified on the maintainer's machine, run 20261205-000108 (all 56 GameTests) | javac (0 code warnings); InteractionHarness 102/102 (incl. packet round trip); ApiBoundaryHarness main (1042) + testmod (66) PASS; 3 new GameTests |
| A3.4 Outline + scripted client | **done**: verified on the maintainer's machine, run 20261205-001608 (V10: 6/6 server checks, 18 client checks) | javac (0 code warnings); ApiBoundaryHarness main (1046) + testmod (72) PASS; verify-a1.ps1 parses (pwsh) |
| A3.5 Crude drying rack | **done**: verified on the maintainer's machine, run 20261205-002820 (Pyrotech 19/19) | Pyrotech javac (0 code warnings); 3 new Pyrotech GameTests |
| A3.6 Audit + full suite | **done**: A3_AUDIT CLOSED; full regression run 20261205-003310 (18/18 PASS) | — |

**A3.1 contents:**
- `api.interaction`: `Interactable`, `InteractionLayout`, `InteractionZone` (+ builder), `Interaction`, `InteractionContext`, `InteractionType`, `InteractionEvent`, `ZoneSpace`, `ZoneHit`, `Interactions`.
- `internal.interaction`: `ZoneTracer` (hit detection), `ZoneOrdering` (selection), `InteractionValidator` (network-independent server checks, reused by scroll in A3.3), `InteractionExecutor` (gating, event, chain).
- Test mod: `interaction_test_block` with eight zone scenarios; `InteractionGameTests`.
- **Deviation from §2.1:** no `InteractableBlock` helper class. A block forwards with one line (`return Interactions.use(...)` in `use`), and a base class would conflict with the block classes devices already extend.
- **A3.2 contents:**
  - `ItemSlotInteraction` (api): one slot over several handlers with 1.12's rules: extract with an empty hand (inventory first, the rest dropped on top of the block at 1.0 above, as 1.12's `addToInventoryOrSpawn`), insert the held stack with partial insertion, insertion index, insert count, validator, scroll ±1 with the inventory search, pickup sounds, `onInsert`/`onExtract`, and a per-consumer `CreativePolicy` (`CONSUME` = 1.12, the default; `KEEP` = vanilla convention, Pyrotech D-30).
  - **Fixed 1.12 defect:** a failed scroll insertion reported success and called `onInsert` with zero items (it compared against the held count instead of the offered count). Now callbacks and feedback run only when items moved, with the moved quantity.
  - **Item safety:** the handler receives a copy of exactly what the player loses; extraction gives exactly what left the handler (inventory, then one item entity; if the world refuses the entity, `Player#drop`). Vanilla creative inventories discard overflow on `Inventory#add`; that is vanilla behaviour and only affects creative.
  - Test mod (composition): one `InteractionTestBlock` class hosts every test block entity through a factory; `slot_test_block` (rack-shaped: logs-only input, any-item output, 1.12 routing) and `tool_test_block` (a chopping-block-like `Interaction` lambda: axe only, durability, creative, cooldown through `interactionCooldown`, no library class).
- **A3.3 contents:**
  - client (`internal.client.ClientInteractionEvents`): sneak + wheel over a zone that reacts to that scroll type sends one request and cancels the wheel event (no hotbar change); nothing simulated. Unlike 1.12, the wheel is only taken when a zone actually reacts to scrolling.
  - `ScrollInteractionPacket` (id 1, server-bound) on `athenaeum:main`, protocol "1" → "2".
  - `ScrollRequests` (server): server switch, rate limit (4 per player per tick), server-side sneak check, reach pre-check, loaded-chunk check (never loads), then the shared executor (identity, block entity, reach, `mayInteract`, hit point, obstruction, gates, `InteractionEvent`).
  - `athenaeum-common.toml` → `interaction.allow_scroll_interactions` (default true) for servers whose protection mod cannot see scroll requests.
- **A3.4 contents:**
  - `internal.client.ZoneOutlineRenderer` (`RenderHighlightEvent.Block`): outline of the picked zone, rotated into the world with `ZoneSpace`, instead of the block outline; vanilla outline when no zone is under the crosshair or the option is off.
  - `AthenaeumClientConfig` (`athenaeum-client.toml`): `interaction.show_zone_outlines`.
  - **Scripted check (D-A30):** `verify-a1.ps1 -Steps scripted` writes a fresh offline flat test server into `run\scripted-server`, starts it, then starts one dev client (`run\scripted-client`, own Gradle project cache) that connects by itself. Test mod: `ScriptedInteractionServer` (arena, `/athenaeum_scripted prepare|check <case>`, verdicts in the server log) and `client.ScriptedInteractionClient` (real `useItemOn` and real wheel events, client-only checks). Cases: right-click insert, right-click extract, held block item not placed, sneak + scroll down/up, scroll without sneaking; plus client prediction result, wheel cancellation, no client-side simulation, inventory sync and the outline pick for four quadrants. Reusable for later devices.
  - **Manual, optional (about 3 minutes):** `gradlew runClient`, creative, place an `interaction_test_block` and look at its front: the outline should follow the four quadrants; toggle `show_zone_outlines` in `config\athenaeum-client.toml` to see the normal outline.
- **Server player in GameTests:** created outside the world's player list, so it loads no chunks and cannot leak into other tests (unlike `GameTestHelper#makeMockServerPlayerInLevel`, which also forces creative mode).


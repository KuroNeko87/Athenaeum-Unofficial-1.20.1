# A4 plan: rendering and client feedback

Status: **APPROVED** by KuroNeko87 on 2026-12-05, with D-A33–D-A38, Pyrotech D-31 (EAST particle fix, a documented visual bug fix) and D-32, and the seven refinements in §9. Progress: §10.

Inputs:
- the 1.12 sources, read again for this plan: `TESRInteractable`, `InteractionRenderers`, `IInteractionRenderer`, `IInteractionItemStack`, `Transform`/`Quaternion`, `RenderHelper`, `ParticleHelper` (athenaeum-1.12 @ 7b7ab6a); `TileDryingRackCrude`, `BlockInitializer` and `ModuleCoreConfig` (pyrotech-1.12 @ cf71c26);
- ARCHITECTURE §4.7, ROADMAP (A4), PYROTECH_COVERAGE_MATRIX (10 classes, 99 uses);
- A3: zones, `ZoneSpace`, `Interactions.pick`, the scripted client (V10);
- the verification policy and the maintainer's A4 requirements (2026-12-05).

## 1. What 1.12 does (behaviour to reproduce)
In 1.12, **34 Pyrotech block entities** are drawn by one generic renderer, `TESRInteractable`, which asks each zone (`IInteraction`) to draw itself. So one generic renderer in A4 serves most later devices.

| Aspect | 1.12 behaviour |
|---|---|
| Orientation | The renderer translates to the block centre, rotates about Y by the device's facing (NORTH 0°, EAST −90°, SOUTH −180°, WEST −270°) and translates back. Zones then draw in canonical NORTH space. This is the same mapping as A3's `ZoneSpace` (checked: EAST gives (1−z, x)). |
| Solid pass | For every zone: `renderSolidPass`. An item zone draws its stack (the first non-empty handler) with its `Transform`: translate, rotate (quaternion), scale; no item display transform (`NONE`); normal lighting. |
| Ghost pass ("additive") | Only on the block under the crosshair, and only when the player may interact. Zones are tried in hit order and the first that draws wins (break). An item zone draws:<br>• **slot empty + item in hand that the zone accepts** (`isItemStackValid`): a ghost of the held item at the slot's transform;<br>• **slot filled + empty hand or sneaking**: a ghost highlight over the stored item.<br>The ghost is drawn with additive blending (src alpha, one) at full strength (1.12's effective strength is full: its 0.2 GL colour was overridden by per-vertex alpha 1; corrected after the A4 manual session, check 2). Item zones also draw it while sneaking (`forceRenderAdditivePassWhileSneaking` = true). |
| Quantity text | Only on the targeted block, when the player is sneaking or the client option `ALWAYS_SHOW_QUANTITIES` is on, and only for counts above 1. White text on a translucent black box, billboarded towards the viewer, scale 0.0125, drawn through blocks. Position: the slot transform's translation plus a text offset (item zones: +0.1 Y). |
| Debug bounds | Client option `SHOW_INTERACTION_BOUNDS` (default off): green outlines of every zone under the crosshair. |
| Particles | `ParticleHelper.spawnProgressParticlesClient`: `HAPPY_VILLAGER` particles at a point ± a range, small Gaussian velocity. |
| Crude drying rack | Renderer `TESRInteractable`. Slot transform: translate (0.5, 0.5, 0.15), no rotation, scale 0.75 (canonical space). Progress particles: on the client every 40 game ticks, when `SHOW_RECIPE_PROGRESSION_PARTICLES` (client, default true) is on, speed > 0 and an input is present: 1 particle at (0.5, 0.4, 0.25) ± (0.125, 0.125, 0.0625) for NORTH, rotated per facing. **1.12 typo:** EAST uses x 0.70 where the rotation gives 0.75 (Pyrotech D-31). |

## 2. Architecture (1.20.1)
Packages: `api.render` for common data, client-safe on a dedicated server; **`api.client.render`** for client-only code (the reserved client tier, first used here; R2 of `ApiBoundaryHarness` enforces it); `internal.client.render` for implementation.

### 2.1 Common side: what to draw is data, not code (D-A33)
| Type | Role (1.12 counterpart) |
|---|---|
| `Transform` (`api.render`) | Translation, rotation (JOML `Quaternionf`), scale; immutable; builders `translate`, `rotate(axis, degrees)`, `scale`; applied in 1.12 order. JOML ships on dedicated servers too, so device constructors can declare transforms in common code. (`Transform`, `Quaternion`) |
| `ItemSlotInteraction.Builder#display(DisplayTransform)` | The slot's placement for rendering, constant or chosen per item (1.12 `getTransform(world, pos, state, stack, partialTicks)`), plus an optional text offset (default +0.1 Y). Getters `displayedStack()` (exists), `displayTransform(stack)`, `acceptsForDisplay(held)` (validator plus the handler rule, used for the ghost). |
| `ProgressParticles` (`api.render`) | `spawn(Level, canonical point, canonical range, facing, count)`: `HAPPY_VILLAGER` with 1.12's random spread and velocity, positions rotated with `ZoneSpace`. Uses `Level#addParticle`, which does nothing on a server, so it can sit in common tickers. (`ParticleHelper`) |

Rendering reads only synced state (A2: handlers, speed, progress). **A4 adds no packets.**

### 2.2 Client side: one composable renderer (D-A33, D-A34, D-A35)
| Type | Role |
|---|---|
| `InteractableRenderer<T extends BlockEntity & Interactable>` (`api.client.render`) | A `BlockEntityRenderer` that any interactable block entity can use unchanged (`TESRInteractable`). It applies the facing rotation with the same convention as `ZoneSpace` (shared code), then runs, per zone, the renderer registered for that zone's interaction type. Composition: devices do not subclass it. |
| `ZoneRenderer<I extends Interaction<?>>` + `ZoneRenderers.register(Class, ZoneRenderer)` | Client-side rendering for one kind of interaction: `renderSolid`, `renderGhost` (returns true if it drew), `renderText`. Registered per interaction class, so common code never references client classes. Custom device visuals (1.12 campfire logs, trip hammer tool, mill blade) register their own renderer with their first consumer. (`IInteractionRenderer`) |
| `ItemSlotRenderer` (built in, registered for `ItemSlotInteraction`) | The 1.12 item behaviour: solid item, ghost of the held or stored item, quantity text. (`InteractionRenderers.ITEM_STACK`) |
| `GhostRenderType` (internal) | A render type with additive transparency: 1.12's blend function (D-A34); full strength (1.12's effective strength is full: its 0.2 GL colour was overridden by per-vertex alpha 1; corrected after the A4 manual session, check 2). |
| Client options (`athenaeum-client.toml`) | `always_show_quantities` (1.12 `ALWAYS_SHOW_QUANTITIES`, default false), `show_all_zone_bounds` (1.12 `SHOW_INTERACTION_BOUNDS`, default false, drawn by the A3 outline code), next to `show_zone_outlines`. |
| `InteractableRenderer.register(event, type)` | One-line registration from a consumer's client-only `EntityRenderersEvent.RegisterRenderers` listener. |

**Ghost and text conditions** come from the same eligibility code A3 uses (`Interactions.trace`): only the targeted block entity, zones in A3 order, first one that draws wins. They are computed only for the one targeted block per frame.

**Client-side `canInteract`:** 1.12 hid the ghost and text when the player was not allowed to interact (stages). The renderer calls `Interactable#canInteract` on the client too; its javadoc gains "must be safe to evaluate on the client" (Pyrotech: module flag).

### 2.3 Performance (many devices in view)
- **Per device per frame:** a loop over its zones (one for the rack), skipping empty slots before touching the item renderer. There are no allocations on this path: transforms are precomputed `Matrix4f`s and the facing rotation uses four constant quaternions.
- **Only the targeted block** (at most one per frame) runs the trace, ghost and text logic, the same budget as the A3 outline.
- Items are drawn with vanilla's `ItemRenderer#renderStatic` into the frame's buffer source, so they batch with entities and item frames. View distance and culling are vanilla's (render box = the block).
- **A4 probe:** the scripted client draws a few hundred filled displays and logs frame times. This is information only. The formal budget belongs to A6 (500 synced block entities, ROADMAP).

### 2.4 Server safety
All client code lives in `.client` packages, is registered only through `Dist.CLIENT` listeners, and is never referenced from common code (ApiBoundaryHarness R2). The dedicated-server starts (V3, V7, V10) load every common class with A4 in place.

## 3. Pyrotech: crude drying rack
- **`CrudeDryingRackBlockEntity`:** the rack zone's `ItemSlotInteraction` gains `.display(Transform.translate(0.5, 0.5, 0.15).scale(0.75))`. Text offset is the default; counts appear only above 1, e.g. multi-output results (D-27).
- **Client registration:** `InteractableRenderer.register(...)` for the rack type, in a Pyrotech client-only class. No rack renderer class.
- **Progress particles:** a client ticker (`getTicker` on the client side) calls `ProgressParticles.spawn` every 40 game ticks when the Pyrotech client option, speed > 0 (synced) and an input (synced) all hold. The point is (0.5, 0.4, 0.25) canonical, range (0.125, 0.125, 0.0625), 1 particle.
- **Client config:** new `pyrotech-client.toml`, `core.show_recipe_progression_particles` (1.12 `ModuleCoreConfig.CLIENT`, default true). Recorded in CONFIGURATION_MIGRATION.
- **Completion:** with A4 in, the rack is functionally complete for core gameplay. It is declared **core gameplay complete** after the mandatory manual session (§5); **full parity** waits for A5 (GameStages, D-07). Pyrotech KI-14.

## 4. Milestones
| # | Content | Tests (targeted) | Size |
|---|---|---|---|
| A4.1 | Common data: `Transform`, `ItemSlotInteraction` display hooks, `ProgressParticles` | Harness: `Transform` matrix equals 1.12's translate→rotate→scale; the facing rotation equals `ZoneSpace` for all four facings (renderer, zones and outline agree); particle positions per facing; display transform per item | 1 |
| A4.2 | Client renderer: `InteractableRenderer`, `ZoneRenderers`, `ItemSlotRenderer` (solid, ghost, text), `GhostRenderType`, client options, registration helper. Test mod: a synced 4-slot display shelf (the ARCHITECTURE reference block) using it | Harness: ghost/text decision table (empty/filled × held/empty × sneaking × options × accepts). Compile + boundary (R2) | 1–2 |
| A4.3 | Scripted client extended (V10): renderer registered for the test shelf; frames rendered with no renderer errors in the client log; screenshots of fixed scenes (four facings, ghost, quantity text, all-bounds option) saved as evidence; frame-time probe | V10 (automatic) | 1 |
| A4.4 | Pyrotech rack: display transform, renderer registration, progress particles, `pyrotech-client.toml` | Harness: rack transform and particle points for four facings against the 1.12 values (D-31 noted). Pyrotech GameTests unchanged (server side) | <1 |
| A4.5 | A4 audit, full regression run, then the **mandatory manual session** | full suite once; manual session (§5) | <1 |

**Total: 3–4 sessions**, as ROADMAP estimated.

## 5. Testing strategy (proportionate)
**Automated (default):**
- Harness: the maths (transforms, orientation agreement, particles) and the ghost/text decision table.
- ApiBoundaryHarness: no client references outside `.client`.
- Dedicated-server starts: class loading.
- The scripted client: the renderer is wired, draws without errors, and leaves screenshot evidence. I review the screenshots myself before asking for the manual session, so obvious visual faults are fixed without spending the maintainer's time.
- Existing GameTests and V10 cases stay as regression.

**Manual, mandatory, one session after A4 (one client, about 10 minutes; setup scripted):**
- A command or test world gives a rack on each facing, the items needed, and one rack with a multi-output result. KuroNeko87 only plays.
- Checklist, with mandatory and optional rows marked: placing and taking items (click, scroll); the item hanging correctly on all four facings; the held-item ghost and the stored-item highlight; the outline; quantity text while sneaking; progress particles while drying; drying end to end; overall feel against 1.12.
- **Optional:** a side-by-side comparison with a 1.12 instance that has Pyrotech, if one is at hand.
- The logs are reviewed after each run; the maintainer judges only what needs eyes.

**Not repeated:** A2 sync and A3 interaction checks (they run as regression only). No manual multiplayer: A4 adds no networking.

## 6. Deferred to first consumers (backlog, not built in A4)
- **Fluid-in-box rendering:** soaking pot, barrel, tanks.
- **Custom zone renderers:** campfire logs, trip hammer tool, mill blade, bloomery.
- **`SoundHelper`:** devices with their own sounds; the rack uses only the A3 pickup sounds.
- **`TooltipHelper`, `GuiHelper`:** no A4 consumer; GUIs stay A8.
- **Item-dependent display transforms beyond a constant:** supported by the API, exercised by the campfire later.

## 7. Decisions for approval
| ID | Decision | Recommendation |
|---|---|---|
| D-A33 | Rendering by composition: zones declare display data in common code; client `ZoneRenderer`s are registered per interaction class; one generic `InteractableRenderer` (1.12 put client methods on the interaction itself) | Approve: no client classes in common code; devices need no renderer subclass |
| D-A34 | Ghost blend: 1.12's additive blend at alpha 0.2 through a custom render type (alternative: plain translucency, simpler but visibly different) | Approve additive (fidelity); if a shader pack or driver issue appears, fall back to translucency behind the same API |
| D-A35 | Quantity text: 1.12 rules (count > 1, sneaking or `always_show_quantities`, billboard, see-through with background) using vanilla font rendering | Approve |
| D-A36 | Client options `always_show_quantities` and `show_all_zone_bounds` (1.12 parity, small, no consumer-specific code) | Approve |
| D-A37 | Evidence automation: V10 also checks the renderer wiring, scans for render errors, saves screenshots and logs a frame-time probe (information only) | Approve |
| D-A38 | `Interactable#canInteract` is also evaluated on the client, to hide the ghost and text from players who may not interact (1.12 stages behaviour) | Approve |
| Pyrotech D-31 | Rack progress particles on EAST: use the rotation-consistent x 0.75 instead of 1.12's 0.70 (typo) | Approve as a documented visual fix (alternative: keep 0.70) |
| Pyrotech D-32 | New `pyrotech-client.toml` with `core.show_recipe_progression_particles` (1.12 client config, default true) | Approve |

## 8. Risks
| Risk | Mitigation |
|---|---|
| The additive ghost looks different under shader packs (Oculus) | Same API, translucency fallback (D-A34); noted as a compatibility item for A6 |
| Screenshots from an unfocused or minimised window are black | Best-effort evidence only; the frame and error checks do not depend on them |
| The item display context `NONE` differs from 1.12's `NONE` for some modded items | Same context name and transform order; checked in the manual session with vanilla and Pyrotech items |
| Many filled devices in view | §2.3 rules; the A6 budget |

## Related backlog (not A4)
- **A6 compatibility review:** scroll interactions are invisible to protection mods that only listen to Forge's `RightClickBlock` (D-A32, AKI-18). Review there: known claim mods, possible integration guidance, whether the server switch suffices. A3 is not reopened.

## 9. Approval refinements (KuroNeko87, 2026-12-05)
| # | Refinement | How it is met |
|---|---|---|
| R1 | Ghost rendering isolates its GL state (blend, depth test/write, lighting, transforms, buffers); additive stays the default; a translucent fallback behind the same API, client-configurable; no shader-mod dependency | Two `RenderType`s (`GhostRenderTypes.ADDITIVE`, `TRANSLUCENT`): blending is set in the render type's own setup and reset in its clear, so the batch restores state; depth, lighting and textures are vanilla shards; the pose is pushed and popped per item. Item geometry is redirected through `GhostBuffers` (block-atlas item types only; anything else is dropped from the ghost). Option `interaction.ghost_style` (ADDITIVE / TRANSLUCENT) |
| R2 | Client `canInteract` is advisory and side-effect free; safe with server-only or unsynced data; the server stays authoritative | `Interactable#canInteractClientHint` (default: `canInteract`), display only; consumers override it when `canInteract` needs server data. The renderer catches failures, logs once and hides the hints |
| R3 | Defined renderer lookup (exact class, subclass, custom registration, none), reuse or explicit registration, no per-frame resolution cost | `ZoneRenderers.resolve`: exact registration, else nearest registered superclass, else `NONE` (logged once at debug); results cached, cache cleared on `register`. Harness checks all four cases |
| R4 | `Transform` immutable, no mutable JOML exposed, A3 conventions, no needless per-frame allocation; frame-time probe informational | `Transform` copies into caller-supplied JOML objects; the renderer reuses one scratch quaternion and four constant facing rotations; the probe logs avg/p95 (A6 owns budgets) |
| R5 | Vanilla item rendering; flat items, block items, tools and Pyrotech items covered by the existing visual session | `ItemRenderer#renderStatic` with display context NONE (1.12 behaviour); the scripted scenes use a stick, an oak log, an iron pickaxe and a stack of apples; the rack adds Pyrotech items in A4.4 |
| R6 | Particles: original type, frequency, spread, velocity and option (with the EAST fix); client only, no packets | `ProgressParticles` (A4.1): HAPPY_VILLAGER, 1.12 spread and Gaussian velocity; the rack calls it from a client ticker every 40 ticks (A4.4) |
| R7 | Screenshots reviewed before the manual session; one ~10 minute single-client manual session with scripted setup; fluids, device visuals, sound, tooltips and GUI deferred; A2/A3 not reopened without a regression | §5 unchanged; A4.3 screenshots go to the run folder and are reviewed before A4.5 |

## 10. Progress
| # | State | Evidence |
|---|---|---|
| A4.1 | done (cloud) | `RenderHarness` sections 1–4; InteractionHarness 102/102; ApiBoundary PASS |
| A4.2 | done (cloud) | `InteractableRenderer`, `ZoneRenderer(s)`, `ItemSlotRenderer`, `GhostRenderTypes`, `GhostBuffers`, client options `always_show_quantities`, `show_all_zone_bounds`, `ghost_style`; test mod `display_shelf`. RenderHarness 45/45 (decision table, renderer lookup); ApiBoundary main 1196 / testmod 78 PASS. In-game evidence comes with A4.3 |
| A4.3 | **done** (run 20261205-023845; screenshots reviewed and accepted after fixes for arena lighting, text overwritten by items, double view rotation; residual cosmetic AKI-19) | V10 adds renderer-registration, sync and arena-light checks; V11: six screenshots, render-error scan, frame-time probe (informational). TEST_MATRIX has the review |
| A4.4 | done (cloud) | Pyrotech rack: `DISPLAY` transform, `PyrotechClientSetup` registration, `clientTick` particles, `pyrotech-client.toml` (D-32). `RackRenderHarness` 15/15; Pyrotech main + gametest compile clean. Device run: `-Steps pyrotech` + the manual session (A4.5) |
| A4.5 | **done**: manual session + re-check PASS (2026-12-05 04:48); A4 closed (audits/A4_AUDIT.md) | Full regression green (runs 20261205-024630 + -041508; one test defect fixed: scroll test toggled the saved config). Audit: audits/A4_AUDIT.md. Manual session: audits/A4_MANUAL_SESSION.md with `/pyrotech_dev a4_scene` (gametest source set, not in the jar) |

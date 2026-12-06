# A4 audit: rendering and client feedback

Status: **CLOSED 2026-12-05.** Manual session 04:40 (6/8 OK) and re-check 04:48 (PASS): ghost at 1.12's full strength, particle option works after a restart. The crude drying rack is **core gameplay complete**.
Plan: A4_PLAN.md (approved 2026-12-05, refinements R1–R7, progress in §10). Decisions: D-A33 to D-A38; Pyrotech D-31, D-32.

## 1. Verification status
| Layer | Evidence | Result |
|---|---|---|
| Cloud | javac (0 code warnings); RenderHarness 45/45; InteractionHarness 102/102; ApiBoundary main + testmod; Pyrotech RackRenderHarness 15/15 | PASS |
| Scripted client (V10/V11) | Runs 20261205-015953 to -023845. V10: renderer registered, synced shelf contents, lit arena. V11: 6 screenshots, 0 render errors, frame-time probe | PASS. Screenshots reviewed and accepted after three fixes (§4) |
| Full regression | Run 20261205-024630 (everything) and -041508 (lifecycle re-run after a test-defect fix) | **Green**: 56/56 Athenaeum in every scenario, 19/19 Pyrotech, restart, server, client, jar mode, lifecycle 8/8 |
| Manual | audits/A4_MANUAL_SESSION.md, one client, about 10 minutes | **NOT RUN** |

Frame time with 256 display shelves (1,024 items) in view on the maintainer's machine is about 13.3 ms on average, 14.6–15.0 ms at the 95th percentile, measured at a 120 fps cap with vsync on. This is informational only; A6 owns performance budgets.

## 2. What A4 delivers (Athenaeum, consumer-neutral)
- **`api.render`**:
  - `Transform`: immutable; translate, rotate, scale; no mutable JOML exposed.
  - `DisplayTransform`.
  - `ProgressParticles`: 1.12 recipe-progress particles, client only.
  - `ItemSlotInteraction` gains display data; `ZoneSpace.renderYawDegrees`.
- **`api.client.render`**:
  - `InteractableRenderer`: one generic block-entity renderer, registered per type in one line.
  - `ZoneRenderer`, plus `ZoneRenderers` for lookup by exact class, then nearest superclass, else nothing; cached (R3).
- **Built-in item-slot rendering**:
  - the stored item through vanilla `ItemRenderer` (R5);
  - the ghost in its own render types, additive by default with a translucent option, state restored by the render type (R1);
  - quantity text drawn after the level so it stays on top.
- **`Interactable#canInteractClientHint`**: advisory and display-only; failures hide the hints (R2).
- **Client options**: `always_show_quantities`, `show_all_zone_bounds`, `ghost_style`.
- **Test mod**:
  - a 4-slot display shelf;
  - the scripted render scenes and frame-time probe;
  - an in-memory test override for the scroll switch.

## 3. Pyrotech: crude drying rack
- **Item display:** the 1.12 transform (0.5, 0.5, 0.15) × 0.75, turned with the rack; registered with one line (`PyrotechClientSetup`).
- **Progress particles:** one every 40 ticks of world time while there is drying speed and an input; client only, no packets. The EAST position is corrected (D-31).
- **Client config:** `pyrotech-client.toml` with `core.show_recipe_progression_particles` (D-32; CONFIGURATION_MIGRATION updated).
- **Dev scene for the manual session:** `/pyrotech_dev a4_scene`, in the gametest source set and not in the released jar.

## 4. Findings during verification
| Run | Finding | Class | Resolution |
|---|---|---|---|
| 015953 | Scripted arena at y 200 unlit on the client (black floor), so the ghost could not be judged | test defect | Arena moved to the world surface; per-shelf sky-light check |
| 015953 | Quantity text overwritten by items flushed later (see-through text writes no depth) | defect | Text queued and drawn after the level (`OverlayText`) |
| 022025 | Text floated above the block: at `AFTER_WEATHER` the model-view stack still holds the view rotation (bytecode) | defect | Identity model-view while drawing the text |
| 022537 / 023036 | Upper part of the digit covered by the item's top; an extra flush changed nothing (screenshot byte-identical) | defect, cause not identified | Depth-written copy of the digit towards the viewer; residual: AKI-19 (box only, cosmetic) |
| manual (04:40) | Check 2: the held-item ghost shows, but the **empty-hand glow over a stored item does not**. At alpha 0.2 that glow adds only 20% of the item's own colour on top of the item, which is invisible in practice (also not visible in the scripted screenshot). 1.12's ghost was additive at **full** strength: its `color(1,1,1,0.2)` was overridden by the item renderer's per-vertex alpha 1 (athenaeum-1.12 `RenderHelper#renderQuads`); the plan misread it as 0.2 | defect (fidelity) | `ADDITIVE_ALPHA` 1.0; D-A34 and A4_PLAN corrected; re-check |
| manual (04:40) | Check 6: the oak log shows large. 1.12 draws block items with the same transform (scale 0.75, display context NONE, cube centred), so a log is a 3/4-block cube in 1.12 as well | limitation (1.12 behaviour, kept) | None; recorded |
| manual (04:40) | Check 7: particles did not stop after editing `pyrotech-client.toml`. The file holds `false` (saved 04:38:56), but `debug.log` has no "pyrotech-client.toml changed" notification: Forge's file watcher never saw the edit, so the value was never reloaded | environmental (Forge config watcher) | Re-check by restarting the client with the value `false` |
| 024630 | L-none-server: 3 scroll tests saw "disabled": a test toggled the real config value and Forge's autosave and file watcher left `false` saved in that run folder | test defect | In-memory test override; saved value restored. No production change |

## 5. Deviations from 1.12 (documented)
- EAST particle position 0.75 instead of 0.70 (D-31; a 1.12 typo).
- The quantity text is also drawn depth-tested in front of the item, so through blocks it reads like a vanilla name tag rather than at full brightness only (AKI-19 mitigation).
- The ghost also has a translucent style option (D-A34, R1). The default is unchanged: additive at full strength, as 1.12 actually drew it (§4).

## 6. Known limitations and deferred work
- **AKI-19:** the text box is partly covered near the item's top edge (cosmetic).
- **AKI-18** (from A3): scroll is invisible to claim mods that only listen to `RightClickBlock`; A6 review.
- **Deferred:** fluids, device-specific visuals, sound, tooltips, GUI (A4_PLAN §6). The frame-time budget is A6.
- **Rack:** full parity only after A5 (GameStages, D-07).

## 7. Closure
All checks done (§1, §4). Open items carried forward: AKI-18, AKI-19 (A6); the config-watcher behaviour of check 7 is Forge's, not Athenaeum's (an edited client config may need a restart). Next: A5 (GameStages), which also completes the rack's full parity.

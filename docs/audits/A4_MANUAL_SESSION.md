# A4 manual session (single client, about 10 minutes)

The one manual check of A4 (A4_PLAN §5, refinement R7). Everything else has been verified automatically:
GameTests, harnesses, the scripted client with six screenshots reviewed (V10/V11), and the full regression
(runs 20261205-024630 and 20261205-041508). This session covers only what needs eyes: how it looks and feels
on the real Pyrotech rack.

## Setup (about 1 minute)
1. `cd C:\Modding\Minecraft\Pyrotech` then `.\gradlew runClient`.
2. Create a **Creative, Superflat** world with **cheats on**.
3. Stand on open ground and type `/pyrotech_dev a4_scene`.
   - This places four crude drying racks around you, one per facing, each with its front towards you.
   - It also fills your inventory and sets clear daytime.

| Where (from you) | Rack faces | Contents |
|---|---|---|
| North | south | 1 plant fibers, drying |
| East | west | 5 straw (output) |
| South | north | empty |
| West | east | 1 wheat, drying (the D-31 particle fix) |

## Checks
Write **OK** or a short note for each. Press F2 for a screenshot of anything odd.

1. **Items on the racks.** On each filled rack the item hangs centred in the rack frame, upright, turned with the rack, about 3/4 of a block in size (1.12 look).
2. **Ghost.**
   - Hold plant fibers and look at the empty rack (south): a faint glowing fibers image where the item would go.
   - Empty hand on a filled rack: a faint glow over the stored item.
   - Look away: both disappear.
3. **Quantity.**
   - Sneak and look at the east rack: a white **5** on a dark box over the straw.
   - It is not shown on racks holding 1 item.
   - It is not shown without sneaking.
4. **Particles.** Watch the north and west racks for about 10 seconds: a small green sparkle roughly every 2 seconds at the item. On the west rack it sits at the item like on the north rack, not off to one side.
5. **Still interacts.**
   - Right click fibers into the empty rack: the item appears at once.
   - Empty hand takes it back.
   - Sneak + mouse wheel moves one item.
6. **Other item kinds.** Put an oak log and the iron pickaxe into a rack (they go to the output): the log shows as a small block, the pickaxe flat. Both are centred and not clipped badly into the rack.
7. **Particle option.**
   - In `run\config\pyrotech-client.toml` set `show_recipe_progression_particles = false` and save: within a few seconds the sparkles stop.
   - Set it back to `true`.
8. **General.** Walk around and between the racks, and look at them from the sides and behind. Nothing flickers, nothing is drawn on other blocks, and there is no stutter.

## Results (2026-12-05 04:40)
1 OK · 2 held-item ghost OK, **no empty-hand glow** (defect: fixed, ghost at 1.12's real strength) · 3 OK · 4 OK · 5 OK · 6 log large (1.12 behaviour, kept) ·
7 **particles did not stop** (environmental: Forge did not notice the file edit; re-check by restart) · 8 OK.

## Re-check (about 3 minutes)
1. Rebuild and start the client (`.\gradlew runClient`). `pyrotech-client.toml` still holds `false`.
2. Open the world, stand among the racks for about 10 seconds: **no sparkles**.
3. Empty hand on a filled rack: the stored item **visibly glows** (brighter than the racks you are not looking at). Hold plant fibers at an empty rack: the ghost is still there, now brighter.
4. Quit, set `show_recipe_progression_particles = true` again.

**Re-check 2026-12-05 04:48: PASS** (no particles with `false` after a restart; empty-hand glow visible; held-item ghost visible). A4 closed.

## Report
Paste the eight results. Every finding is classified (defect / test defect / environmental / defensive /
limitation) before any code changes.

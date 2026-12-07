# Production client check (A7.3, D-A60)

One manual session of about ten minutes: the only place where Athenaeum's client code runs in a normal
(production, reobfuscated) Minecraft client before the release. Everything else is covered by the automated steps.

## Setup (about 2 minutes)
1. Run the verify steps first: `verify-a1.ps1 -Steps clean-server -AcceptEula` builds the release-candidate jar and
   Pyrotech against it.
2. Close Prism Launcher, then run
   `powershell -ExecutionPolicy Bypass -File tools\release\prepare-prism-instance.ps1`
   (add `-PrismDir <folder>` for a portable Prism, `-Force` to recreate the instance). It creates the instance
   **Athenaeum RC check** (Minecraft 1.20.1, Forge 47.3.0) with only three mods: Athenaeum RC, Pyrotech, JEI
   15.20.0.130, plus the folder `rc-check-datapack` (fern → 4 straw in 40 ticks on the crude drying rack).
3. Start Prism Launcher and launch **Athenaeum RC check** (an offline or normal account both work).

## Checklist
Write PASS / FAIL and a note for each line; take a screenshot (F2) of any failure.

| # | Do | Expected |
|---|---|---|
| 1 | Title screen → **Mods** | Forge 47.3.0; **Athenaeum Unofficial <candidate version>** (1.0.0: 1.20.1-1.0.0-rc.1; 1.1.0: 1.20.1-1.1.0-rc.1) (credits: KuroNeko87, codetaylor); Pyrotech; JEI 15.20.0.130. No error screen while loading | PASS
| 2 | Singleplayer → Create New World: Creative, **More → World Type: Superflat**, Allow Cheats ON; **Data Packs → Open Pack Folder**, copy `rc-check-datapack` from the instance's `minecraft` folder into it, move it to the selected side; Create | World loads | PASS
| 3 | `/give @p pyrotech:crude_drying_rack 2`, `/give @p wheat 8`, `/give @p fern 4`, then `/gamemode survival` | Items in the hotbar | PASS
| 4 | Place a crude drying rack; look at it | Rack model and texture; aiming at it shows its outline | PASS
| 5 | Hold wheat and look at the rack | Translucent preview (ghost) of the wheat on the rack | PASS
| 6 | **Right-click** with wheat | One wheat is on the rack (drawn on it), one less in hand | PASS
| 7 | **Right-click** with an empty hand | The wheat comes back to the inventory; the rack is empty | PASS
| 8 | Hold wheat, **sneak + scroll up** over the rack | One wheat goes onto the rack | PASS
| 9 | **Sneak + scroll down** over the rack | The wheat comes back | PASS
| 10 | Place the second rack, put a **fern** on it (right click), wait (well under a minute; drying speed depends on the biome and weather) | The fern turns into straw on the rack | PASS
| 11 | **Sneak** while looking at that rack | The number **4** is shown over the straw, readable, its dark box in front of the item | PASS
| 12 | **Sneak + scroll down** once | One straw comes to the inventory; the number changes to **3** | PASS
| 13 | In the inventory, hover the wheat and press **U** (uses) | JEI shows the **Crude Drying Rack** category with the wheat → straw recipe and its duration; the **Drying Rack** category lists recipes inherited from the crude rack | PASS
| 14 | In the JEI crude drying rack category, page to the fern recipe | fern → 4 straw from the check datapack | PASS
| 15 | Quit to the title screen; in Prism open the instance log, search `ERROR` | No error lines from athenaeum or pyrotech | PASS

The PASS marks above are the 1.0.0-rc.1 session (2026-12-06). For a later candidate, record the results in TEST_MATRIX.

### Added for 1.1.0 (before row 15; the 1.1.0 client API in the reobfuscated client)
| # | Do | Expected |
|---|---|---|
| 16 | `/give @p pyrotech:tinder`, `/give @p oak_log 8`, `/give @p birch_log 4`; place the tinder, add logs (right click), mixing oak and birch | The logs are drawn on the campfire with their own wood (LifoItemHandler contents, synced) |
| 17 | Hold a log and look at the campfire (no sneaking needed); then look with an empty hand; then sneak | A translucent log at the next position; with an empty hand the top log; the same while sneaking (`ZoneRenderers#ghost`, 1.12 behaviour) |
| 18 | Take logs back (empty-hand right click) | The last log added comes back first (LIFO) |

## Record
Copy the results into TEST_MATRIX (A7.3, production client): date, launcher version, the jar names and the first 16
characters of their SHA-256 as printed by the preparation script, and PASS/FAIL per line.

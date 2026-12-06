# Claim and protection mods (scroll interactions)

For server owners and modpack authors. Applies to every mod built on Athenaeum that uses its interaction zones (for
example Pyrotech's drying racks). Decision D-A52; survey in audits/A6_CLAIM_SURVEY.md; status in KNOWN_ISSUES AKI-18.

## Why this exists
Athenaeum devices take items on **right click** and on **sneak + mouse wheel** ("scroll": one item in or out per
notch). A right click passes Forge's `PlayerInteractEvent.RightClickBlock`, which claim mods cancel inside claims. A
scroll is Athenaeum's own request and fires no Forge interaction event, so a claim mod that only watches Forge events
does not see it. Without the integration below, a player could scroll items into or out of a device inside a claim
where right clicks are refused.

## What Athenaeum does
Every scroll request is validated on the server like a right click (block, reach, `Level#mayInteract` for spawn
protection and the world border, obstruction, the device's own gate, cooldown, the cancellable `InteractionEvent`),
and can be switched off with `interaction.allow_scroll_interactions`. In addition, **for scroll only**:

| Claim mod | Check Athenaeum calls (the mod's own API) | Tested with |
|---|---|---|
| FTB Chunks (Forge 1.20.1) | `ClaimedChunkManager.shouldPreventInteraction(player, hand, pos, Protection.INTERACT_BLOCK, null)`: the check FTB Chunks runs for a right click on a block (`block_interact` claim setting, interact whitelist, allies) | 2001.3.8 (FTB Teams 2001.3.1, FTB Library 2001.2.9) |
| Open Parties and Claims (Forge 1.20.1) | `IChunkProtectionAPI.onBlockInteraction(player, hand, held item, level, pos, face, breaking = false, messages = true[, targetExceptions = true])`: its block-interaction protection, party relations and exceptions; the player gets OPAC's usual message | forge-1.20.1-0.29.1 |

- **Insertion and extraction** are both block use, so the same check covers both scroll directions.
- **Several claim mods:** every installed one is asked and every one must allow; the first refusal wins.
- **Fail closed:** if a supported mod is installed but its adapter cannot bind to its API (for example after an API
  change), or a check throws, scroll interactions are **refused** (an error is logged, repeated failures at most once a
  minute with a count). Right clicks are not affected.
- **Right clicks are unchanged:** they remain protected by the claim mods' own Forge event handling.
- Athenaeum never fires Forge interaction events itself, and never changes your configuration.

At startup the server log says which checks are active, e.g.
`Scroll protection: checked by FTB Chunks, Open Parties and Claims`.

## Unsupported protection mods
**Cadmus (Odyssey Claims)** has no public check another mod can call. **Flan** has one, but it is not integrated: the
project supports the most widely used claim mods only (D-A52 amendment, 2026-12-06). The server log warns at startup
when either is installed. Other claim or protection systems are not detected. With any protection mod that is not in the table above,
scroll interactions **may bypass its claim protection**. Set

```toml
# config/athenaeum-common.toml
[interaction]
allow_scroll_interactions = false
```

Right clicks keep working; only sneak + scroll is disabled. Mods can also refuse individual interactions through
`InteractionEvent` (see API_CONTRACTS).

## Limitations
- Only the two mods above are integrated; there is no universal protection API on Forge 1.20.1.
- The checks use each mod's generic block-interaction permission. A claim mod setting that treats a specific Athenaeum
  block differently for right clicks (a per-block whitelist or exception) applies to scroll only as far as that mod's
  own check reads it (FTB Chunks' interact whitelist and OPAC's exceptions do).
- Tested versions are listed above (device scenarios, run 20261206-024514); other 1.20.1 versions with the same API work, and an API change fails closed.

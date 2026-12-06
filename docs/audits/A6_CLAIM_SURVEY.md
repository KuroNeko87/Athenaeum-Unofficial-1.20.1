# A6.5 – Claim and protection mods vs scroll interactions (D-A52 survey)

Status: **decided** (KuroNeko87, 2026-12-06): option C approved, implemented in A6.5 (DECISION_LOG D-A52, docs/PROTECTION.md). Author: KuroNeko87.

> **Outcome:** option C implemented for FTB Chunks and Open Parties and Claims; Flan dropped by the D-A52 amendment
> (2026-12-06) and listed as unsupported. See DECISION_LOG and docs/PROTECTION.md.

## 1. Question
Athenaeum's sneak + scroll interactions reach the server as Athenaeum's own packet. They pass the same validation as a
right click (block identity, reach, `Level#mayInteract`, hit point, obstruction, `canInteract`, cooldown) and the
cancellable `InteractionEvent`, and the server can turn them off (`interaction.allow_scroll_interactions`). A right click
additionally passes Forge's `PlayerInteractEvent.RightClickBlock` **before** Athenaeum sees it; a scroll request does not
(D-A32, AKI-18). Do claim mods protect scroll interactions, and if not, what is the right fix?

## 2. What the surveyed mods actually check (Forge 1.20.1)
| Mod | How it protects block use | Public check another mod can call | Sees Athenaeum's scroll today? |
|---|---|---|---|
| **FTB Chunks** (FTB; needs FTB Library, FTB Teams, Architectury) | Architectury interaction events, i.e. Forge `RightClickBlock` on Forge; per-claim `block_interact` / `block_edit` modes and whitelist tags | `FTBChunksAPI.api().getManager().shouldPreventInteraction(player, hand, pos, Protection.INTERACT_BLOCK, null)`: the same check FTB Chunks runs for a real right click (used that way by third-party mods) | **No**: protection only covers what reaches it as a player interaction event (stated by FTB Chunks add-on authors about Create's packets) |
| **Open Parties and Claims** (xaero96; LGPL) | Forge events plus mixins; per-claim protection levels and exception lists (`interact$`, `hand$`, ...) | `OpenPACServerAPI.get(server).getChunkProtection().onBlockInteraction(entity, hand, heldItem, level, pos, direction, breaking, messages, ...)`; its javadoc asks mods to prefer loader events "unless they aren't specific enough" | **No** (no loader event fires for a scroll) |
| **Flan** (flemmli97; server-side) | Forge events; per-claim permissions (`INTERACTBLOCK` and specific ones), datapack-defined custom permissions | `ClaimHandler#canInteract(ServerPlayer, BlockPos, ResourceLocation permission)`, documented for mod developers, with datapack-registered custom permissions | **No** |
| **Cadmus / Odyssey Claims** (Terrarium; MIT) | Forge events and mixins; block interaction protection | No documented public check found in this survey | **No** |
| Vanilla spawn protection, world border | `Level#mayInteract` | — | **Yes** (Athenaeum calls it) |

There is no cross-mod protection API on Forge 1.20.1: Patbox's "Common Protection API" exists only on Fabric (Flan
supports it there), and the Bukkit-side "ProtectorAPI" is plugin-only.

**Consequence today:** on a server with one of these mods, a player who is not allowed to right-click a device inside
someone else's claim can still take items out of it, or put items in, with sneak + scroll. Right clicks are protected.
This is the gap AKI-18 recorded; the survey confirms it for all four mods.

## 3. Options
| | Option | Covers | Cost / risk |
|---|---|---|---|
| A | **Status quo + documentation**: document the gap; server owners with claims set `allow_scroll_interactions = false` | everything, by disabling scroll | Loses the scroll feature on claim servers; easy to miss |
| B | **Fire a synthetic `RightClickBlock`** for each scroll request | every mod listening to it | **Excluded by D-A52** (never fire unrelated gameplay events): listeners would also act on it (open GUIs, place items, count clicks) |
| C | **Generic authorization hook + optional adapters**: Athenaeum asks "may this player use this block?" through a small internal provider list before a scroll runs; optional integration packages (as for CraftTweaker, loaded only when the mod is present) implement it with each claim mod's **own** public check: FTB Chunks `shouldPreventInteraction(INTERACT_BLOCK)`, OPAC `onBlockInteraction` (messages on), Flan `canInteract(INTERACTBLOCK)` | the three mods with a public check; any further mod or modpack through `InteractionEvent` | Three compile-only dependencies in isolated packages (IntegrationBoundaryHarness extended); adapters can break when a mod changes its API, so each one **fails closed** (scroll refused, logged once) if its call throws |
| D | **C plus a fail-safe default**: when a known claim mod is installed **without** a working adapter (e.g. Cadmus), scrolls are refused at claimed positions only if detectable, otherwise scroll stays as configured and the server log says so at startup | as C, plus visibility | Detection is per mod; for Cadmus there is no public check, so only the startup warning is realistic |

## 4. Recommendation
**Option C**, with the startup warning from D and the existing switch kept:
1. An internal authorization step in the scroll path, after `Level#mayInteract` and before `canInteract`: every
   registered provider must allow; a provider that throws counts as **deny** (logged once per provider).
2. Optional adapters in `integration.ftbchunks`, `integration.openpac`, `integration.flan`, registered through
   `IntegrationLoader` only when the mod is present; JEI/CraftTweaker rules apply (no other class refers to them,
   compile-only dependencies, nothing bundled).
3. Right clicks are unchanged (the claim mods already protect them through `RightClickBlock`).
4. Startup log line naming the claim mods found and whether scroll is protected for each; Cadmus and unknown claim
   mods are listed as "not covered, consider `allow_scroll_interactions = false`".
5. `InteractionEvent` stays the public extension point for everything else; documentation (API_CONTRACTS, a server
   owner section in the README) lists the supported mods, the limitation and the safe configuration.
6. Verification: one scripted dedicated-server check per adapter (claim a chunk for another player by command, the
   scripted actor's scroll must be refused there and allowed outside), runtime-only dependencies as for GameStages.
   FTB Chunks needs FTB Library, FTB Teams and Architectury at runtime; if a dependency does not resolve, that adapter
   is verified by its compile-time boundary checks only and the gap is recorded.

**Not recommended:** B (excluded by D-A52); making scroll default-off (it is a 1.12 feature and spawn protection,
world border and `InteractionEvent` already work).

## 5. Decision requested
Approve option C (with the startup warning), choose another option, or narrow the adapter list. Implementation starts
only after the decision.

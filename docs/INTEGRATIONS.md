# Athenaeum Unofficial: integrations

Which other mods Athenaeum works with, what it does with each, and which versions were tested. Every integration is
optional: Athenaeum requires only Minecraft 1.20.1 and Forge 47.3 or later, and bundles none of these mods.

| Mod | What Athenaeum does with it | Tested with | Evidence (TEST_MATRIX) |
|---|---|---|---|
| **CraftTweaker** | Script bindings `mods.athenaeum.StageRequirements`, `StageRequirement`, `RecipeInheritance`; script overrides of data registries for consumer bindings; recipes changed by scripts are post-processed and inherited like datapack recipes | 14.0.59 (Forge 1.20.1) | L-crafttweaker-*, L-both-*, scripted scenarios |
| **KubeJS** | No plugin needed: high-priority data (`ServerEvents.highPriorityData`) writes Athenaeum's data files; recipes added or removed by KubeJS are post-processed and inherited | 2001.6.5-build.16 (Rhino 2001.2.3-build.10, Architectury 9.2.14) | L-kubejs-*, L-both-*, scripted scenarios |
| **GameStages** | Stage provider for stage requirements (`Stages.allowed`); without it every requirement is met | 15.0.2 (Bookshelf 20.2.13) | stages scenarios |
| **FTB Chunks** | Scroll interactions are refused where FTB Chunks refuses block interaction | 2001.3.8 (FTB Teams 2001.3.1, FTB Library 2001.2.9) | C-ftbchunks |
| **Open Parties and Claims** | Scroll interactions are refused where OPAC refuses block interaction | forge-1.20.1-0.29.1 | C-openpac |
| **JEI** | Load ordering only (Athenaeum loads after JEI when both are present); JEI categories belong to the consumer mods | 15.20.0.130 | boot with and without JEI; Pyrotech JEI scenario |

Each row is covered by an automated run recorded in [TEST_MATRIX.md](TEST_MATRIX.md); the production client check of
the release candidate used Prism Launcher with JEI ([release/PRODUCTION_CLIENT_CHECK.md](release/PRODUCTION_CLIENT_CHECK.md)).
Newer versions of the same major line are expected to work; they are not tested until listed here.

## Unsupported
- **Flan** and **Cadmus (Odyssey Claims)**: claim mods without an integration. Right clicks stay protected by their own
  event handling, but **scroll interactions may bypass their claims**; the server log warns at startup when either is
  installed. Servers that need it can switch scroll interactions off (`interaction.allow_scroll_interactions = false`
  in `athenaeum-common.toml`). Details: [PROTECTION.md](PROTECTION.md).
- Other claim and protection mods are not detected. They can veto interactions through `InteractionEvent`
  ([API_CONTRACTS.md](API_CONTRACTS.md)).

## Known limitations (for players, pack makers and server owners)
From [KNOWN_ISSUES.md](KNOWN_ISSUES.md), which has the evidence:
- **Unsupported claim mods** (AKI-18): see above; scroll interactions can be switched off on the server.
- **Shader packs** (AKI-23): the held-item preview, the quantity number and the zone outline may look different or be
  missing under Oculus/Iris shader packs; stored items and gameplay are unaffected. `interaction.ghost_style =
  TRANSLUCENT` in `athenaeum-client.toml` helps with the preview. Not tested.
- **Config files edited by hand** (AKI-20): Forge may not notice the change while the game runs; restart to be sure.
- **Very large packs** (AKI-22): the first load of thousands of new recipe files is slow (file scanning, not Athenaeum);
  recipes with non-vanilla ingredients such as `forge:nbt` are checked on every lookup.
- **Not reproduced** (AKI-21): once, with GameStages and Bookshelf installed, a sneak + scroll was not taken; it passed
  in every other run. Reports with logs are welcome.

## For pack makers
- Scripting and data formats (datapack, KubeJS, CraftTweaker side by side): [SCRIPTING.md](SCRIPTING.md).
- What `/reload` rebuilds and in which order: [SCRIPTING.md](SCRIPTING.md) §1.
- Config files: `athenaeum-common.toml` (server rules, for example scroll interactions) and `athenaeum-client.toml`
  (display options); consumer mods add their own module toggles.

## For mod developers
Your own optional integrations: `IntegrationLoader` ([DEVELOPER_GUIDE.md](DEVELOPER_GUIDE.md) §9). Athenaeum's
integration code lives in `com.kuroneko87.athenaeum.integration..` (public, stable: the CraftTweaker bindings) and
`..internal.integration..` (adapters; not API).

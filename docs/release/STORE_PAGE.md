# Store page draft (CurseForge / Modrinth)

Draft for KuroNeko87 (A7.2, D-A57). Credits name only KuroNeko87.

| Field | Value |
|---|---|
| Name | Athenaeum Unofficial |
| Slug suggestion | `athenaeum-unofficial` |
| Summary (≤ 100 characters) | Unofficial 1.20.1 Forge port of codetaylor's Athenaeum library for interactive in-world devices. |
| Categories | Library / API |
| Game version | 1.20.1 |
| Loader | Forge 47.3 or newer |
| Environment | required on client and server |
| License | Apache-2.0 |
| Source / issues | https://github.com/KuroNeko87/Athenaeum-Unofficial-1.20.1 · …/issues |
| Dependencies | none required; optional: JEI, CraftTweaker, KubeJS, GameStages, FTB Chunks, Open Parties and Claims |

## Description
Athenaeum Unofficial is a library mod. It does nothing on its own; install it when a mod requires it.

It is an unofficial port of [codetaylor](https://github.com/codetaylor)'s Athenaeum (1.12.2 / 1.16) to Minecraft 1.20.1
Forge, rebuilt for the modern game. It provides other mods with:
- module toggles and registration helpers;
- synchronized block-entity data, inventories and capabilities;
- in-world interaction zones (right click and sneak + scroll on parts of a block), with item display and feedback;
- recipe post-processing and recipe inheritance, data registries and progression requirements (GameStages);
- optional CraftTweaker and KubeJS support, and claim protection with FTB Chunks and Open Parties and Claims.

**Not made, endorsed or supported by codetaylor.** Please report problems to this project, not to the original author.

Port by KuroNeko87. Licensed under Apache-2.0; see NOTICE for attribution.

Known limitations: see the project's KNOWN_ISSUES (for example, shader packs may draw the held-item ghost differently;
use `ghost_style = TRANSLUCENT`).

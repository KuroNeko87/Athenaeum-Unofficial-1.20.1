# Athenaeum Unofficial

An unofficial port of [codetaylor](https://github.com/codetaylor)'s **Athenaeum** library (1.12.2 / 1.16) to
**Minecraft 1.20.1 Forge**. It is a library mod: it does nothing on its own; install it when another mod requires it.

**Not made, endorsed or supported by codetaylor.** Please report problems to this project, not to the original author.

## Installation
- Minecraft 1.20.1, Forge 47.3 or newer, Java 17.
- Put the `athenaeum-1.20.1-<version>.jar` into the `mods` folder of the client **and** of the server.
- No other mod is required. Optional integrations activate when their mod is present: JEI, CraftTweaker, KubeJS,
  GameStages, FTB Chunks, Open Parties and Claims. Tested versions, unsupported claim mods and known limitations:
  [docs/INTEGRATIONS.md](docs/INTEGRATIONS.md).

## For pack makers and server owners
- Datapack, KubeJS and CraftTweaker formats: [docs/SCRIPTING.md](docs/SCRIPTING.md)
- Claim protection and the scroll-interaction switch: [docs/PROTECTION.md](docs/PROTECTION.md)
- Config files: `athenaeum-common.toml` (server rules) and `athenaeum-client.toml` (display options)

## What it provides to other mods
Module toggles and registration helpers; synchronized block-entity data, inventories and capabilities; in-world
interaction zones (right click and sneak + scroll on parts of a block) with item display and feedback; recipe
post-processing, recipe inheritance, data registries and progression requirements; CraftTweaker bindings.

## For developers
- **Start here:** [docs/DEVELOPER_GUIDE.md](docs/DEVELOPER_GUIDE.md) (Gradle and mods.toml setup, then every part of the
  API in one compiled example mod)
- Porting from Athenaeum 1.12.2: [docs/MIGRATING_FROM_1.12.md](docs/MIGRATING_FROM_1.12.md)
- Versioning, API tiers and the compatibility policy: [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md)
- API contracts: [docs/API_CONTRACTS.md](docs/API_CONTRACTS.md); scripting: [docs/SCRIPTING.md](docs/SCRIPTING.md)
- Building and releasing: [docs/RELEASING.md](docs/RELEASING.md)
- Known limitations: [docs/KNOWN_ISSUES.md](docs/KNOWN_ISSUES.md)

## Credits and licence
Port by KuroNeko87. Original Athenaeum © 2017–2020 Jason Taylor (codetaylor). Licensed under the Apache License 2.0
([LICENSE](LICENSE)); attribution and modification notice in [NOTICE](NOTICE).

Development of this unofficial port was assisted by Claude AI.

# Upstream Comparison: Athenaeum 1.12.2 vs 1.14 (develop) vs 1.16.4

Status: **A0 – complete** · 2026-12-03

## 1. Pinned upstream versions

| Version | Repository / branch | Pinned commit | Date | Tag | Platform | Java files | Lines |
|---|---|---|---|---|---|---|---|
| **1.12.2** (behavioural reference) | `codetaylor/athenaeum-1.12` `master` | `7b7ab6a` | 2024-08-16 | `1.12.2-1.19.6` +2 | Forge 14.23.5.2847, MCP snapshot_20171003 | 201 | 16,344 |
| 1.14 (abandoned dev) | `codetaylor/athenaeum` `develop/1.14` | `a9f46c4` | 2020-05-10 | — | Forge 1.14.x (unreleased) | 55 | 3,722 |
| **1.16.4** (latest official) | `codetaylor/athenaeum-1.16` `master` | `34442ed` | 2021-09-19 | `2.0.1` | Forge 1.16.4-35.1.0, ForgeGradle 3, MCP 20201028-1.16.3 | 80 | 5,871 |

Notes:
- `codetaylor/athenaeum` (the redirect target of the old URL) holds the same 1.12 history as `athenaeum-1.12` on `master`. Its `develop/1.14` branch is an early port that was never released. It is a subset of what later became 1.16 (network/inventory/util only).
- No official Athenaeum exists for 1.17 through 1.20. The probes `athenaeum-1.17` … `athenaeum-1.20` returned no repositories.
- The 1.16 CurseForge page describes the library as a GUI framework, a tile-entity networking framework, and utility classes, which matches the source exactly. The 1.12 page advertises modules with event routing, registration helpers, a JEI/CraftTweaker plugin system and utilities.
- **Prior art found:** "Oraculum", a third-party library described as a reset and refactor of Athenaeum 1.16 under Apache-2.0, updated to 1.20.1 Forge, providing a graphics library and network packet sending. Its source repository was not inspected during A0 (see D-A09). Because it derives from 1.16, it would also lack the interaction framework, registration and modules.

## 2. Subsystem presence

| Subsystem | 1.12.2 | 1.14 dev | 1.16.4 | Notes |
|---|---|---|---|---|
| Interaction framework / click zones | ✅ 19 classes (extracted *from Pyrotech* into Athenaeum on 2020-05-25, commit `efe12f1`) | ❌ | ❌ | **Never modernized upstream.** It is the largest Pyrotech-critical gap. |
| Tile data sync (`network.tile`) | ✅ 27 | ✅ (moved to `network.spi.tile` / `internal.network.tile`) | ✅ 24 of 27 | Public API kept almost 1:1. Only packaging changed and `onDataPacket` was removed. |
| Inventory & fluid abstractions | ✅ 14 | ✅ | ✅ 14/14 (`inventory.spi`) | `ObservableFluidTank` fill/drainInternal became fill/drain |
| Packet service | ✅ | ✅ | ✅ (`network.spi.packet`, `internal.network.packet`) | Rewritten over SimpleChannel: `sendToNear`, `sendToPlayer`, `sendToTrackingChunk`, `sendToTrackingEntity`, `registerMessage` |
| GUI element library | ✅ 20 | ❌ | ✅ 18 + matrix-stack fixes | Used by Artisan Worktables, not by Pyrotech |
| Module system + event routing | ✅ 6 | ❌ | ❌ | Removed. 1.16 mods use plain `@Mod` + event buses. |
| Registration helpers / strategies | ✅ 9 | ❌ | ❌ | Removed (DeferredRegister era) |
| Integration plugin loader (JEI/CT/GameStages) | ✅ | ❌ | ❌ | Removed |
| CraftTweaker helpers (MTLib), ZenDoc | ✅ | ❌ | ❌ | Removed |
| Recipe helpers | ✅ 4 | ❌ | ❌ | Removed |
| Item-string parser | ✅ 3 | ❌ | ❌ | Removed |
| Utilities | 33 | 5 | 11 (6 new: `ConfigHelper`, `JsonConfigHelper`, `KeyHelper`, `PathHelper`, `ReflectionHelper`, `TileHelper`) | |
| Texture packer (dev tool) | ✅ 17 | ❌ | ❌ | |

## 3. Answers to the brief's questions (§2)

| Question | Finding |
|---|---|
| Which systems were already modernized? | Tile data sync, inventory/fluid observables, packet service (SimpleChannel), GUI elements, and a few utilities. Together these are **40 of the 132 classes Pyrotech needs (3,123 of 10,663 lines)**. |
| Which APIs were removed or redesigned? | Removed: modules/event routing, registry and strategies, integration plugins (JEI/CT/GameStages), CT/MTLib helpers, ZenDoc, recipe helpers, item parser, `reference.EnumMaterial`, interaction framework, most utilities. Redesigned: `PacketService` (new send targets, `encode`/`decode` instead of `toBytes`/`fromBytes`), `ObservableFluidTank` (fill/drain), `TooltipHelper` (Component-based), `GuiHelper`. |
| Which abstractions remain useful? | `ITileData` / `TileDataService` (dirty-tracked BE sync), observable stack/fluid handlers, `IPacketService`, LIFO/dynamic/large stack handlers. The 1.16 shapes are a good transitional API. |
| Is 1.16 a better starting point? | **Partly.** It is the better starting point for tile sync, inventory and networking (already off the 1.12 FML networking and onto SimpleChannel/1.16 BE APIs, so the step to 1.20.1 is small). For everything Pyrotech needs beyond that (interaction, modules, registration, recipe helpers, utilities: 92 classes), 1.16 offers nothing, and 1.12 remains the only source. |
| Is functionality Pyrotech needs absent from 1.16? | Yes, **92 of 132** needed classes. That includes the entire interaction/click-zone framework, which Pyrotech uses in 186 files. |
| Should later upstream fixes be incorporated? | Yes. 1.12 received fixes after 1.16's last commit, and some fixes landed on both lines. Carry these forward (A0 audit §4): TileDataService memory leak (1.16 `a9ac839` / 1.12 `26e8d87`); TileDataTracker clearing the dirty flag on all data (`40a5b84`); InteractionRayTracer returning the correct non-origin `BlockPos` (`6b0e798`); DynamicStackHandler fixes (`84d39b7`, `47c5fde`); `TileDataString` (`547c587`); `TileDataItemStack` (`4cdb29e`); FluidUtil fix for pyrotech#375 (`7731c07`; re-check whether it still applies on 1.20.1); `StackHelper` addition (`0a09085`); EnchantmentHelper fix AW#264 (`d9a4200`). |

## 4. Consumers surveyed (design input only, no implementation authorized)

| Mod | Athenaeum classes used | Import sites | Notes |
|---|---|---|---|
| Pyrotech 1.12.2 | 96 direct / 132 transitive | 1,187 | Behavioural reference |
| Artisan Worktables 1.12 | 45 | 151 | GUI-heavy; CT helpers |
| Artisan Worktables 1.16 | 28 | 84 | Proves the 1.16 GUI/network/inventory API in practice |
| Artisan Workstumps 1.12 | 47 | 96 | **Uses the interaction framework**, so it validates genericity |
| Artisan Automation 1.12 | 46 | 103 | Uses the texture packer at runtime |
| Watercan 1.12 (`watercan` `master/1.12`) | 7 | 8 | Modules/registration only |
| Advanced Mortars (`advancedmortars` `master`) | 0 | 0 | The default branch predates Athenaeum (no usage) |

## 5. Conclusion
Use **1.12.2 as the behavioural and API reference**, **1.16.4 as the code starting point for A2** (sync, inventory, networking), and design the A3 interaction framework fresh against 1.20.1 while keeping 1.12 behaviour. Do not rebase the project on the 1.16 repository as a whole, because 70% of Pyrotech's needs are not in it.

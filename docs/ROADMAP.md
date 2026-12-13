# Athenaeum Roadmap + Coordinated Pyrotech Schedule

Every milestone ends with `docs/audits/Ax_AUDIT.md` covering: the change list, requirement coverage, **actual compilation status** (the Gradle output from the maintainer's machine, quoted or attached), tests executed and their results, deviations, and new decisions. Tag `aX-complete` after approval.

Complexity scale (same as Pyrotech): S ≤1 session · M 2–4 · L 5–10 · XL 10+.

## 1. Athenaeum milestones

| Milestone | Scope | Pyrotech classes delivered (of 132) | Complexity | Exit criteria |
|---|---|---|---|---|
| **A0** Upstream comparison, licensing, API audit, architecture | this document set | — | done | A0_AUDIT approved |
| **A1** Foundation & module infrastructure | FG6 project, mods.toml, config, `IModule`/`ModuleManager` + `athenaeum:module_enabled` conditions, `RegistryBundle`, integration loader, `IntegrationLoader`; **Gradle spike** (GRADLE_STRATEGY §6); **inheritance-hook spike** (RecipeManager post-processing ordering vs KubeJS/CT, Pyrotech KI-02); test-mod source set + GameTest wiring | 29 | **M** | builds standalone + via Pyrotech; both spikes recorded; dedicated server boots |
| **A2** Inventory, fluid, serialization, networking | port 1.16 `inventory.spi`, `network.spi.packet`, `TileDataService` + 1.12 fixes; codecs/serialization helpers; utilities (StackHelper, BlockHelper, WeightedPicker, TickCounter, AABB/Facing helpers, EnumMaterial→Tier helpers) | 66 | **M** (1.16 head start) | GameTests: sync round-trip, save/load, observable callbacks, no leak after chunk unload |
| **A3** Interaction & click-zone framework | ARCHITECTURE §4.6 full table; scroll packet; server re-trace; stage hook; test-mod reference blocks | 14 (used in 186 Pyrotech files) | **L** | Harness + GameTests through the vanilla click path; one scripted client against a dedicated server; manual feel check folded into the single post-A4 session (A3_PLAN §5, verification policy) |
| **A4** Rendering & client feedback | Plan: A4_PLAN.md. Generic interactable renderer, item display (solid, ghost, quantity), progress particles; fluid/sound/tooltip/GUI helpers with their first consumers | 10 | **M** | harness (transforms, orientation agreement, decision table), scripted client with screenshots, server class-loading; one mandatory manual session for the rack |
| **A5** Recipe infrastructure & optional integrations | **Done 2026-12-05** (audits/A5_AUDIT.md). Plan: A5_PLAN.md. recipe codecs, inheritance engine (from spike), `DataRegistry<T>`, `StageRequirement` + GameStages adapter, JEI helpers; ZenDoc/MTLib → documented native replacements | 15 (+ data registry framework) | **M** | GameTests: inheritance DAG/dedupe/reload; data registry replace/remove/errors; JEI optional (game boots without it) |
| **A6** API validation, automated tests, dedicated server | **Done 2026-12-06** (audits/A6_AUDIT.md). Plan: A6_PLAN.md. API review vs genericity checks (ARCHITECTURE §7), javadoc, full GameTest suite, dedicated-server and multiplayer checks (scripted, verification policy), performance (500 synced BEs, A4 render probe), **compatibility review backlog:** scroll vs protection mods (AKI-18), quantity-text box partly covered by the item (AKI-19), ghost rendering under shader packs (A4_PLAN §8) | — | **M** | all tests executed and recorded; no `pyrotech` references |
| **A7** Pyrotech integration proof & release packaging | **Plan proposed: A7_PLAN.md** (release readiness, D-A55–D-A60; scope revised by KuroNeko87 2026-12-06: artifacts, API freeze, RC validation, docs, Pyrotech transition). Original scope: Pyrotech vertical slice on Athenaeum (see §2), `-api` jar, publishing (local Maven/GitHub Packages), LICENSE/NOTICE, changelog, CurseForge/Modrinth metadata | — | **S–M** | Pyrotech slice green; Athenaeum 1.0.0 released |

Estimated total: **≈ 23–33 sessions** (A1 3–4 · A2 3–4 · A3 6–8 · A4 3–4 · A5 3–5 · A6 3–4 · A7 2–4).

## 2. Coordinated Pyrotech schedule (replaces the old Pyrotech M1)

Pyrotech **M1 becomes "Foundation + Athenaeum integration"**. Representative Pyrotech devices validate each Athenaeum milestone as soon as it lands, rather than after the whole library is finished (brief §9):

| Step | Athenaeum | Pyrotech in parallel (no dependency on unfinished Athenaeum work) | Pyrotech validation of the new Athenaeum milestone |
|---|---|---|---|
| 1 | A1 | M1a: Pyrotech Gradle project (consuming Athenaeum, GRADLE_STRATEGY), configs generated from the 787-key inventory, registries for **all non-device content** (materials, tools, food, building blocks), flattening, datagen, tags (ORE_DICTIONARY_MIGRATION), **Dropt replacement GLMs** (no Athenaeum dependency), worldgen | modules: Pyrotech's 12 modules on `ModuleManager`; conditional recipes via `athenaeum:module_enabled` |
| 2 | A2 | M2 non-device content (rocks/entities, tools, ignition items, torches without BE UI, food/berries) | **Drying rack (crude)** BE: inventory + tile-data sync |
| 3 | A3 | continue M2 (campfire logic minus interaction), recipe types + serializers for M3 devices | **Chopping block** (tool hit, wood-chip shovel, quantity) and **shelf** (oriented multi-slot zones) |
| 4 | A4 | M3 recipes/data; JEI category scaffolding | the same 3 devices reach visual parity |
| 5 | A5 | M3 continues | **Done differently (A5_PLAN, D-34):** the inheritance engine was validated with **drying rack ← crude drying rack** (stone kiln ← pit kiln comes with those devices); `DataRegistry` carries stage requirements, inheritance switches and biome speeds (materials/fuels in M5/M7); crude drying rack at full parity |
| 6 | A6–A7 | M3/M4 devices in volume | full Pyrotech M1 audit; Athenaeum 1.0.0 |

After A7, Pyrotech M2–M12 continue as in Pyrotech PORTING_ROADMAP, depending on `[1.20.1-1.0.0,1.20.1-2.0.0)`. Any Athenaeum gap found during Pyrotech work becomes an Athenaeum release in a coordinated change set (new API: minor; fix: patch; COMPATIBILITY.md) and is never worked around inside Pyrotech.

**Post-1.0 work, driven by consumers (A7.5).** Every 1.12 class now has a disposition (`audit/ath_status.csv`, PYROTECH_COVERAGE_MATRIX). Open items, each started only when its first consumer is ported (Pyrotech docs/ATHENAEUM_REUSE.md):

| Item | First consumer | Release |
|---|---|---|
| LIFO item handler (`LIFOStackHandler`) | Pyrotech campfire (M2) | minor: **1.1.0, in development** (`LifoItemHandler`, D-42) |
| Growing item handler (`DynamicStackHandler`) | compost bin, compacting bin (M3) | minor: **1.2.0** (`DynamicItemHandler`, stable, D-A68, D-A71) |
| Growing large-stack handler (`LargeDynamicStackHandler`) | pit kiln, pit ash (M3) | covered by `DynamicItemHandler` in **1.2.0** (D-A68) |
| Fluid-container zones (`InteractionBucketBase`) | soaking pot, barrel (M3) | minor: **1.2.0** (`FluidContainerInteraction`, D-A70) |
| Growing large handler with per-item limit (`LargeDynamicItemLimitedStackHandler`) | bags (M4) | minor |
| Promotion of experimental APIs (fluids, large stacks, zone renderers, sync diagnostics) | first Pyrotech device that uses each | fluids, `LargeItemHandler`, `DynamicItemHandler`, zone renderers: **1.2.0** (D-A69, D-A71); `LargeStacks` and `BlockEntitySync` stay experimental |
| A8 candidate: GUI library | only if Artisan Worktables is authorized | — |

The three resizable handlers are evaluated together for shared infrastructure when the first of them is needed, from the real consumer requirements and without a design fixed in advance (D-A62).

## 3. Complexity comparison: standalone library vs internal replacement

| Aspect | Internal replacement (previous D-05) | Standalone Athenaeum (this proposal) |
|---|---|---|
| Upfront library work | ≈ 12–16 sessions inside Pyrotech M1 (only what Pyrotech needs, with Pyrotech-shaped shortcuts allowed) | ≈ 23–33 sessions (generic API, test mod, separate release, docs) |
| Reuse of upstream 1.16 code | possible but would be copied into Pyrotech packages | natural: A2 ports 1.16 sync/inventory/network nearly 1:1 (40 classes, 3,123 lines) |
| Pyrotech device-port effort (M2–M6, 1,187 Athenaeum import sites) | each device re-targeted onto new internal APIs | lower: transitional class names and shapes keep many call sites mechanical. Estimated ~10–20% less effort across M2–M6, about 8–12 sessions |
| Risk | interaction framework is validated only through Pyrotech devices | framework validated independently (test mod plus GameTests) before mass device porting, so less rework if the design is wrong |
| Build/release overhead | none | two projects, version contract, toolchain check, two release pipelines (about 2–3 sessions once, then low) |
| Future ports (Artisan Workstumps/Worktables…) | must extract the library later, the most expensive path | already in place |

**Conclusion:** for **Pyrotech alone**, the standalone library does **not** reduce total effort. The extra ≈10–15 sessions are partly recovered (≈8–12) through cheaper device porting, so the net is roughly **break-even to slightly higher (+0–7 sessions)**. It **does** reduce risk (an independently validated interaction framework, cleaner boundaries, upstream 1.16 code reused instead of rewritten) and it is the cheaper path as soon as any second codetaylor port is authorized. Recommendation: proceed with the standalone library as KuroNeko87 requested, with scope limited to Pyrotech's actual needs plus generic API design (no speculative modules). The GUI library and texture packer stay deferred.

## Deferred (kept on the roadmap, not removed)
- **A8 candidate: GUI element library** (D-A06). 20 classes and 1,738 lines in 1.12 (`gui` package). It is needed by Artisan Worktables and Artisan Automation, and Pyrotech does not need it. It starts only if a GUI downstream port is authorized. Prerequisites: A2 (menus and sync must already work behind `AbstractContainerMenu`) and A4 (client rendering helpers). Scope then: menu and screen base classes, widget set, texture regions, ported onto vanilla `AbstractContainerScreen`/`GuiGraphics`.

## Status & downstream notes (updated 2026-12-04)
- **A1:** code complete.
  - The maintainer's first Gradle run passed the Athenaeum build and all 10 GameTests, and booted Pyrotech + Athenaeum.
  - Remaining checks run through `tools/verify/verify-a1.ps1` (A1_AUDIT_ADDENDUM_1).
  - `TileEntityBase` moved to A2 (D-A13).
- **A2:** planned in A2_PLAN.md (priorities, upstream fixes including the #8 leak, crude drying rack slice). Implementation is gated on V1–V9.
- **D-A14:** provisional. It is verified by the recipe-lifecycle suite (RECIPE_LIFECYCLE_TESTS.md).
- **Downstream interest (D-A15):** KuroNeko87 may port **Artisan Worktables** and **Advanced Mortars** later. Neither is authorized. Effects on planning:
  - The deferred GUI library (D-A06) becomes the first candidate for a post-A7 "A8: GUI library" milestone, if Artisan Worktables is authorized.
  - A3 (interaction) and A5 (recipes) should stay consumer-neutral, because Artisan Worktables and Advanced Mortars are their likely second consumers.


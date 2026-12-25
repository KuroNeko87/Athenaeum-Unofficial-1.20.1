# Athenaeum Unofficial: Project Status

**Last verified state (2026-12-06, runs 20261206-031727 + 20261206-115506): A6 is closed.** The full regression with every step passes (C-openpac on rerun after an environmental login stall, A6_AUDIT §9). A1–A6 are closed; next is A7.

| Milestone | Status | Audit | Compilation status |
|---|---|---|---|
| A0 Upstream comparison, licensing, API audit, architecture | ✅ complete | audits/A0_AUDIT.md | n/a |
| A1 Foundation & module infrastructure | ✅ closed: V1–V9 + lifecycle pass (run 20261204-103338) | audits/A1_AUDIT.md + A1_AUDIT_ADDENDUM_1.md | javac ✅ (cloud) · ForgeGradle ✅ (KuroNeko87, 2026-12-04) |
| D-A14 recipe hook | ✅ verified in all 4 scenarios; `api.recipe` stable | RECIPE_LIFECYCLE_TESTS.md | javac ✅ |
| A2 Block-entity data, sync, inventories, capabilities, networking | ✅ **closed 2026-12-04** (audits/A2_AUDIT.md): run 20261204-143226 (38/38 + 16/16 GameTests, restart, clients), dedicated server + two clients and manual rack checks (KuroNeko87), textures restored; D-A20–D-A22 approved |
| A3 Interaction & click zones | ✅ **closed 2026-12-05** (A3_PLAN.md; D-A10, D-A25–D-A32, Pyrotech D-30): full regression run 20261205-003310, 18/18 PASS (56/56 + 19/19 GameTests, V10 scripted client, all lifecycle scenarios) | audits/A3_AUDIT.md | javac ✅ (cloud) · ForgeGradle ✅ (KuroNeko87) |
| A4 Rendering & client feedback | ✅ closed 2026-12-05 (audits/A4_AUDIT.md) | V11 + RenderHarness 45 + RackRenderHarness 15 | full regression ✅, manual ✅ |
| A5 Recipe infrastructure & integrations | ✅ **complete** (closed 2026-12-05; A5.1–A5.6 accepted; full regression 20261205-214528 no failures; D-A39–D-A48) | audits/A5_AUDIT.md | javac ✅ · ForgeGradle ✅ (KuroNeko87) |
| A6 API validation, automated tests, dedicated server | ✅ **closed 2026-12-06** (A6.1–A6.6; full regression 20261206-031727 44/45, C-openpac environmental and PASS on rerun 20261206-115506; D-A49–D-A54, D-A52 amended) | audits/A6_AUDIT.md | javac ✅ · ForgeGradle ✅ (KuroNeko87) |
| A7 Release readiness, Athenaeum 1.0.0 | 🔨 plan approved (D-A55–D-A61); **A7.1–A7.3 complete** (API freeze, release artifacts with rc.1 byte-reproducible, RC validation incl. production client); repository published; A7.4 and A7.5 accepted; **A7 closed (2026-12-06): 1.20.1-1.0.0 built and verified** (run 20261206-211133; audits/A7_AUDIT.md; privacy re-audit clean); **published 2026-12-06** on GitHub (tag `v1.20.1-1.0.0`); CurseForge/Modrinth pending | A7_PLAN.md | javac ✅ · ForgeGradle ✅ |
| 1.1.0 | ✅ built and verified 2026-12-07 (D-A67; not tagged or published) | DECISION_LOG D-A67 | ForgeGradle ✅ |
| 1.2.0 | 🔨 **candidate `1.20.1-1.2.0-rc.1` prepared 2026-12-13** (approved P1–P5: fluid API stable with mutation listeners, outside rules and internal view; `FluidContainerInteraction`; `LargeItemHandler`, `DynamicItemHandler`, `ZoneRenderer`, `ZoneRenderers` stable; D-A69–D-A72). Pyrotech migrated (D-89). Implementation verified (run 20261213-014545: 84/84 Athenaeum and 279/279 Pyrotech GameTests, V9 against the candidate jar); candidate regression 20261213-021610 passed (no failures, byte-identical artifacts); production client check waived by the maintainer; **final `1.20.1-1.2.0` built and verified 2026-12-25** (runs 20261225-121117 + 20261225-123210); **published 2026-12-25** (tag `v1.20.1-1.2.0` on 7a9ece8, GitHub release marked Latest) | DECISION_LOG D-A69–D-A72 | javac ✅ (cloud) · apiCompat ✅ (cloud, both baselines) |
| A8 candidate: GUI library | deferred (kept on the roadmap) | — | — |

## Identity & toolchain
- **Identity:** mod id `athenaeum`, display name **Athenaeum Unofficial**, package `com.kuroneko87.athenaeum` (D-A01, D-A02 approved).
- **Toolchain:** Forge 47.3.0, MC 1.20.1, official mappings, ForgeGradle `[6.0.24,6.2)`, Gradle 8.8, JDK 17 at `C:/Modding/Minecraft/jdk`.
- **Dev wiring:** Pyrotech includes this folder as `:athenaeum` (D-A03), with the dev classpath carrying class folders only (D-A19).

## What exists
- **Stable API:** `api.module` (`IModule`, `ModuleSpec`, `ModuleManager`, `ModuleConditions`), `api.registry.RegistryBundle`, `api.integration.IntegrationLoader`, `api.block.PartialBlocks`.
- **Experimental API (1.2.0):** `LargeStacks`, `BlockEntitySync`. (`api.recipe` is stable since D-A14.)
- **Data conditions:** `athenaeum:module_enabled` for recipes and loot.
- **Test mod:** 14 GameTests (10 A1 + 4 lifecycle), a client/JEI lifecycle driver, and lifecycle fixtures.
- **Tools:**
  - `tools/harness` (Module, Core, ApiBoundary);
  - `tools/verify/verify-a1.ps1`;
  - `verifyReleaseJar`;
  - generated docs incl. DOWNSTREAM_COVERAGE.md.
- **Coverage:** 29 Pyrotech-needed A1 classes dispositioned (9 done, 15 native, 4 replaced, 1 moved to A2).

## Awaiting KuroNeko87
1. Run `powershell -ExecutionPolicy Bypass -File tools\verify\verify-a1.ps1` from this folder. Accept the EULA or add `-AcceptEula` for the server steps.
2. Review the proposals:
   - D-A16 (API tiers) and D-A17 (lifecycle harness);
   - the older D-A04 and D-A06–D-A11 items.

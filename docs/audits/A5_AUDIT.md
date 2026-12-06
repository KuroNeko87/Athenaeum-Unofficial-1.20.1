# A5 audit: recipe infrastructure, progression and integrations

Status: **CLOSED 2026-12-05** (full regression run 20261205-214528: every step PASS, no failures). Date: 2026-12-05.
Plan: A5_PLAN.md (approved 2026-12-05; requirements R1–R8, progress §10). Decisions: Athenaeum D-A39–D-A48; Pyrotech
D-33–D-40. Sub-milestones A5.1–A5.5 accepted by KuroNeko87 on 2026-12-05.

## 1. Verification status
| Layer | Evidence | Result |
|---|---|---|
| Cloud | javac Athenaeum main + testmod, Pyrotech main + gametest against Forge 47.3.0, JEI 15.20.0.130 API and CraftTweaker 14.0.59 (0 code warnings); DataRecipeHarness 57/57; StageHarness 22/22; InheritanceHarness 40/40; ApiBoundary main 1630 + testmod; IntegrationBoundaryHarness 8/8 (negative check on the gametest classes fails as intended); Pyrotech JeiBoundaryHarness 5/5 | PASS |
| Targeted device runs (A5.1–A5.5) | 20261205-142013 (A5.1); -152648, -153137, -154226 (A5.2); -164333, -171351 (A5.3); -181216 → fixes → -183649 (A5.4); -201655, -202844 (A5.5) | all green after the recorded fixes (TEST_MATRIX) |
| **Full regression** | Run 20261205-214528, `verify-a1.ps1` with every step (§1.1): V1, V2 64/64, V2R, V3, V4, V10 (6 server + 38 client checks), V11 (6/6 screenshots, 0 render errors), V12 (9 + 46), V5, V6 30/30, V6R, V13 (8/8 + 5/5), V7, V8, V9 (artifact mode, loaded from the jar, no sibling dirs); L-none/crafttweaker/kubejs/both server 64/64 and client PASS; P-* 4/4; J-textures; J-* 4/4 (7 or 9 phases, 4/4 screenshots each); registry ID warnings 0 | **PASS**, no failures |
| Manual | none required (verification policy; the maintainer's directive for A5.6) | — |

### 1.1 Full regression scope (one run, all steps)
| Step | Checks |
|---|---|
| build | V1 Athenaeum standalone: compile main + testmod, reobf, `verifyReleaseJar` (no test mod, lifecycle fixtures or scripts; **no bundled optional dependency or nested jar**, A5.6) |
| gametest | V2 Athenaeum GameTests (64), V2R restart persistence |
| server | V3 Athenaeum standalone dedicated server; V7 Pyrotech + Athenaeum dedicated server |
| client | V4 Athenaeum client; V8 Pyrotech client; L-*-client lifecycle clients with JEI |
| scripted | V10/V11 scripted client against a dedicated test server (interactions, rendering, screenshots) |
| stages | V12 the scripted pair with GameStages + Bookshelf |
| pyrotech | V5 sibling development build + Pyrotech `verifyReleaseJar` (extended in A5.6, §7); V6 GameTests (30), V6R; **V13 optional integration boundaries** in the compiled classes (A5.6) |
| maven | V9 Pyrotech built and run against the published Athenaeum jar |
| lifecycle | L-none/crafttweaker/kubejs/both GameTests (64 each) |
| pyrotech-lifecycle | P-none/crafttweaker/kubejs/both scripting walkthroughs |
| pyrotech-jei | J-textures; J-none/crafttweaker/kubejs/both JEI client checks with screenshots |

## 2. What A5 delivers
**Athenaeum (consumer-neutral):**
- `api.data`: `DataRegistry`/`DataEntry`, atomic snapshot publication, missing / disabled / malformed states, script overrides with `pending` (D-A40, D-A48).
- `api.recipe`: `RecipeJson`, `RecipeLookup` with `RecipeIds.ORDER` (D-A39, D-A47); `api.recipe.inherit`: rules, switches, report, engine (D-A45, D-A46).
- `api.stage`: `StageRequirement` + codec, `StageProvider`, `Stages.REQUIREMENTS`, client sync for hints; GameStages adapter by reflection (D-A41, D-A42).
- `integration.crafttweaker`: `mods.athenaeum.StageRequirement`, `StageRequirements`, `RecipeInheritance` (D-A43, D-A48). No JEI code (D-A44).
- Verification: lifecycle scenarios extended to inheritance and script bindings; verify steps `stages`, `pyrotech-lifecycle`, `pyrotech-jei`, V13.

**Pyrotech:** crude rack gating (D-33), the four-slot drying rack (D-34), per-recipe `inherit` (D-35), inheritance on the
engine with config switch and durations at use (D-37, D-38), the 1.12 CraftTweaker surface for both racks and KubeJS
without a plugin (D-39), JEI categories (D-40), biome speeds as data, docs SCRIPTING.md and RECIPE_ID_MIGRATION.md.

## 3. Decisions
| Id | Subject | State |
|---|---|---|
| D-A39 | Consumer-driven recipe helpers (`RecipeLookup`, `RecipeJson`) | approved, implemented |
| D-A40 | Minimal `DataRegistry` | approved; as built: malformed entries kept, consumer decides (note added in this audit) |
| D-A41, D-A42 | `StageRequirement`; requirement sync for client hints | approved, implemented |
| D-A43, D-A48 | One generic CraftTweaker binding set; pending script state | approved / implemented and accepted with A5.4 (`setRequirement`) |
| D-A44 | No Athenaeum JEI base | approved; confirmed by A5.5 |
| D-A45, D-A46 | Inheritance engine and its details (ordering, switches, malformed handling) | approved, implemented |
| D-A47 | Overlapping recipes: lowest id, no priorities; full-text order (A5.4 correction) | implemented, accepted |
| Pyrotech D-33 – D-40 | crude rack script surface, drying rack, `inherit` flag, item scale, COMMON switch and durations at use, final-state inheritance, script surface, JEI | approved (D-39 accepted with A5.4, D-40 approved with A5.5) |

## 4. Contracts: consistency check
| Contract | Authoritative text | Consistent in | Corrections made in this audit |
|---|---|---|---|
| Recipe selection | API_CONTRACTS §2.1; `RecipeIds`, `RecipeLookup` javadoc | Athenaeum SCRIPTING.md; Pyrotech SCRIPTING §5, RECIPE_ID_MIGRATION, DECISION_LOG D-38; JEI order (D-40) | Pyrotech RECIPE_ARCHITECTURE §2.4 "As built" note (its M0 proposal let a same-input recipe suppress a derived one) |
| Inheritance | `RecipeInheritance` javadoc; DECISION_LOG D-A45/D-A46; A5_PLAN R3 | Athenaeum SCRIPTING §3; Pyrotech SCRIPTING §1, `DryingRackInheritance` javadoc | ARCHITECTURE §4.9 rewritten "as built" (it still described data-defined rules) |
| Configuration precedence | Inheritance: consumer config switch (off wins) > script override > top-most datapack file > recipe `inherit`. Biome speeds: script > datapack > config. Duration modifiers: SERVER config, applied at use (D-37); common config installation-wide | Athenaeum SCRIPTING §1; Pyrotech SCRIPTING §1, §4, §6; CONFIGURATION_MIGRATION rule 8 | Athenaeum SCRIPTING "`set` replaces it" → `setRequirement`; Pyrotech SCRIPTING §1 pointed at §5 for config scope (now §6) |
| Reload | Everything rebuilt from scratch on every load: datapacks, then KubeJS, CraftTweaker, published registries, post-processing; caches follow `DataReloads`; clients resync, JEI rebuilds | RECIPE_LIFECYCLE_TESTS; SCRIPTING docs; D-40 | DATAPACK_REFERENCE "implemented semantics" paragraph (the M0 plan said malformed entries are skipped); KUBEJS_REFERENCE A5 outcome (the M0 plan assumed last-writer-wins) |
| Data registry semantics | API_CONTRACTS §2; `DataRegistry` javadoc | ARCHITECTURE §4.8 (rewritten as built) | DECISION_LOG D-A40 and D-A43 "as implemented" notes; A5_PLAN wording of D-A43 |

## 5. Crude drying rack: full feature parity
Every behaviour of the 1.12 crude drying rack (`BlockDryingRack` CRUDE, `TileDryingRackCrude`, `CrudeDryingRackRecipe`,
`ModuleTechBasicConfig.CRUDE_DRYING_RACK`, `ZenCrudeDryingRack`, its JEI category, its inheritance into the drying rack)
is ported and verified:

| 1.12 functionality | Port | Evidence |
|---|---|---|
| Block, hitbox, placement rules, sound, tool, flammability | `pyrotech:crude_drying_rack` (D-26) | M3 slice GameTests; hitbox and placement in the A2 manual check (Pyrotech audits/A2_MULTIPLAYER_CHECK.md, done 2026-12-04) |
| Slots, insertion rule, recipes, timer arithmetic, speed rule, persistence, sync, drops, no automation, module gating | M3 slice (D-27, D-28) | V6 GameTests, V6R, DryingSpeedHarness |
| Click interaction (insert, extract, sneak + scroll) | Athenaeum A3 | A3 audit, V10 |
| Item display, progress particles, client option | Athenaeum A4, D-31, D-32, D-36 | A4 audit and manual session |
| Config (speed, duration modifier, 11 conditional modifiers, biome speeds) | server TOML, 1.12 keys and defaults; biome speeds also as data | M3 review; A5.4 walkthroughs |
| GameStages gating | `pyrotech:crude_drying_rack` requirement (D-07, D-33) | A5.2: V6 `rackStageGating`, V12 |
| CraftTweaker `mods.pyrotech.CrudeDryingRack` (CT-127 – CT-132) and `Stages` (CT-180 – CT-183) | same names and arguments (D-33, D-39) | A5.4 P-crafttweaker / P-both |
| Inheritance of its recipes into the drying rack | engine rule, 1.12 ids (D-34, D-35, D-38) | A5.3, A5.4 |
| JEI category | D-40 | A5.5 J-* runs |

**Accounted for outside the device:** the WAILA/TOP provider (1.12 `DryingRackProvider`, both racks), the Patchouli
entries, and translations other than English are project-wide presentation features of Pyrotech M8
(FEAT-INFO-OVERLAYS, FEAT-GUIDEBOOK), ported for every device together; they are recorded for both racks in KI-18.
**Documented differences** (all approved): own block id instead of a metadata variant (D-26); latent item-loss bugs
fixed (D-27); fire-source detection by block tag and biome dictionary by tags (D-28); a crude recipe removed by script
no longer stays in the drying rack (D-38).

**Declaration:** the crude drying rack is at **full feature parity** with 1.12 Pyrotech (confirmed by the full regression
run 20261205-214528).

## 6. Drying rack: remaining parity gaps
Recorded in Pyrotech KNOWN_ISSUES **KI-18** with the milestone that resolves each: overlays and book entries (M8),
translations (M8), the stone-oven chain that consumes the `inherit` flag (M5), twine (M2), a client-side climb check
for the ladder (Athenaeum A6 scripted client, otherwise M12). Documented, deliberate differences: inherited ids carry
the `crude_drying/` folder, script-removed crude recipes leave the drying rack too (D-38).

## 7. Release artifacts, optional integrations, dedicated servers
- **Release jars:** both `verifyReleaseJar` tasks now also reject bundled optional dependencies (JEI, CraftTweaker /
  ZenCode, GameStages / Bookshelf, KubeJS / Rhino / Architectury packages), `META-INF/jarjar` and nested jars. Pyrotech's
  also rejects every dev fixture added in A5: `data/pyrotech_scripting/`, `pyrotech_jei_pack/`, `data/pyrotech_jei/`,
  `pyrotech-lifecycle`, gametest recipes and stage fixtures, `.zs` / `.js` files. Checked in V1 and V5.
- **Optional integrations:** JEI and CraftTweaker are compile-only; only `integration/jei/` and `integration/crafttweaker/`
  refer to them and only their own annotation scans load those packages; GameStages is bound by reflection; KubeJS needs
  no code. V13 runs `IntegrationBoundaryHarness` (both projects) and `JeiBoundaryHarness` (Pyrotech, incl. the dev JEI
  check) on the classes Gradle compiled. Every GameTest and dedicated-server run has no optional mod installed.
- **Dedicated servers:** V3 (Athenaeum), V7 (Pyrotech with Athenaeum) reach "Done"; V10–V12 run a scripted client
  against a dedicated server; client-only code (renderers, JEI) never loads there.
- **Consumption modes:** standalone Athenaeum (V1–V4), sibling development (V5–V8), published jar (V9).

## 8. Examples against the implemented APIs
- Every CraftTweaker call in Athenaeum SCRIPTING.md, Pyrotech SCRIPTING.md, CRAFTTWEAKER_REFERENCE.md,
  RECIPE_ID_MIGRATION.md and API_CONTRACTS.md was matched against the `@ZenCodeType.Method` names of the integration
  classes: no unknown method (the only hit, `RecipeInheritance.lastReport`, is the Java API).
- The KubeJS and datapack examples use the exact files and fields exercised by the lifecycle fixtures
  (`src/lifecycle`, `pyrotech_jei_pack`), which pass in every scenario.
- All 12 upstream CraftTweaker methods of the two racks and the 4 `Stages` methods exist with the 1.12 names.

## 9. Defects found and fixed during A5
Also corrected in this audit: Pyrotech TEST_MATRIX still listed the A2 manual and multiplayer check as "not run", although A2_MULTIPLAYER_CHECK.md records it done (2026-12-04).
 (from the device runs)
A5.2: stage step without teleport, reload checks before the reload (test defects). A5.3: float comparison and re-placement
in two GameTests (test defects). A5.4: `set` is a ZenCode keyword (defect); "lowest id" used path-first order (defect,
D-A47 correction). A5.5: tooltip lines hard to read (cosmetic defect; colour not confirmed on screen).
Environmental: one JVM access violation (Pyrotech KI-19), not reproduced.

## 10. Carried forward (not reopened)
- Informational: V11 frame time with 256 display shelves was 16.67 ms average, 18.00 ms p95 in this run (A4: 13.3 / 14.6–15.0 ms) at the same 120 fps cap with vsync; not a budget (A6 owns performance) and not investigated here.
- Athenaeum: AKI-18 scroll vs protection mods (A6 review), AKI-19 quantity text box (cosmetic, A6), AKI-20 config edits
  need a restart (Forge), AKI-21 scroll miss with GameStages (unclassified, not reproduced).
- Pyrotech: KI-17 config edits need a restart; KI-18 drying rack gaps (§6); KI-19 isolated JVM crash.
- Deferred by decision: recipe priorities (D-A47), Athenaeum JEI base (D-A44), stage providers other than GameStages,
  KubeJS plugin and recipe schemas (until a limitation requires them), the planned recipe codecs (D-A39), data-defined
  inheritance rules (Pyrotech M7), GUI library (D-A06).

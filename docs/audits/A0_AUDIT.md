# A0 Audit: Upstream Comparison, Licensing, API Audit & Architecture

Date: 2026-12-03 · Result: **PASS (awaiting approval of PROPOSED decisions)** · **Compilation status: not applicable – no source code exists yet (A1 creates the Gradle project).**

## 1. Changes / additions
| Area | Files |
|---|---|
| `reference/` | `athenaeum-1.12@7b7ab6a.zip` (with git history), `athenaeum-1.14-dev@a9f46c4.zip`, `athenaeum-1.16@34442ed.zip` (unmodified) |
| `audit/` | `ath_class_inventory.csv` (201 rows), `ath_method_inventory.csv` (657 rows), `ath_inventory_summary.json`; tools `ath_inventory.py`, `ath_gen_docs.py` |
| `docs/` | BRIEF, PROJECT_STATUS, ROADMAP, ARCHITECTURE, UPSTREAM_COMPARISON, SUBSYSTEM_INVENTORY, API_INVENTORY, PYROTECH_COVERAGE_MATRIX, GRADLE_STRATEGY, DECISION_LOG, LICENSE_AUDIT, TEST_MATRIX, KNOWN_ISSUES, CHANGELOG, audits/A0_AUDIT |
| root | LICENSE (Apache-2.0, upstream text), NOTICE (draft), .gitignore |
| Pyrotech (coordinated) | DECISION_LOG (D-05 superseded, D-21…D-23), ARCHITECTURE, PORTING_ROADMAP, PROJECT_STATUS, DEPENDENCY_AUDIT, KNOWN_ISSUES, CHANGELOG, regenerated ATHENAEUM_MIGRATION, `audits/M0_AUDIT_ADDENDUM.md` |

## 2. Requirement coverage (brief §10)
| Deliverable | Where | Status |
|---|---|---|
| Source statistics for both upstream versions (+1.14-dev) | UPSTREAM_COMPARISON §1, PROJECT_STATUS | ✅ |
| Licensing findings (per version) | LICENSE_AUDIT | ✅ |
| Subsystem inventory with Preserve/Modernize/Replace/Deprecate/Remove | SUBSYSTEM_INVENTORY + `ath_class_inventory.csv` | ✅ |
| Public API inventory (class + method level) | API_INVENTORY + `ath_method_inventory.csv` | ✅ |
| Pyrotech dependency coverage matrix | PYROTECH_COVERAGE_MATRIX | ✅ |
| 1.12.2 vs 1.16 comparison (the 6 questions in §2) | UPSTREAM_COMPARISON §2–3 | ✅ |
| Proposed modern architecture | ARCHITECTURE | ✅ |
| Gradle integration strategy | GRADLE_STRATEGY | ✅ (spike pending, A1) |
| Revised roadmap for both projects | ROADMAP §1–2, Pyrotech PORTING_ROADMAP | ✅ |
| Estimated complexity | ROADMAP §1, §3 | ✅ |
| Decisions requiring approval | DECISION_LOG | ✅ |
| Does standalone reduce complexity vs internal? | ROADMAP §3: **not for Pyrotech alone** (break-even to +7 sessions), but it lowers risk and pays off for any second port | ✅ |
| "Reuse M0 inventory, don't repeat research" | `ath_inventory.py` reuses the M0 Pyrotech source pin and its usage method; the Pyrotech-side numbers reconcile with M0 (96 classes and 1,187 sites here vs 97 symbols and 1,189 sites in M0: verified: M0 listed `ModelRegistrationHelper` twice (class import + a static-member import), so 97 symbols = 96 classes, and the 2 extra sites are files importing both forms) | ✅ |

## 3. Verification performed
1. **Determinism:** `ath_inventory.py` run 3× gives byte-identical CSVs.
2. **Relocatability:** run in a simulated `C:\Modding\Minecraft\Athenaeum` layout (`audit/tools`, `reference/`, `downstream/`) with identical outputs and docs.
3. **Class-level usage counts:** 12/12 random Pyrotech-used classes match an independent `grep` of import statements exactly.
4. **Method-level counts:** spot-checked. The check found double counting of static calls (static matches were also counted by the generic name matcher). **Fixed**: static-call sites are now removed before generic matching. Remaining heuristic variance is documented (AKI-04).
5. **Upstream facts** (commit hashes, dates, fix commits, package moves, method diffs 1.12→1.16) were taken from the git history of the pinned clones.
6. **Mislabel corrected:** M0 had labelled Athenaeum's `tools` package "Tool type helpers"; it actually holds **ZenDoc** CraftTweaker documentation annotations (85 Pyrotech import sites). M0 also had the `recipe` package as "timed recipe bases"; it actually holds CompoundIngredient, single-output interfaces and the fluid ingredient. Both were corrected in the Pyrotech generator and ATHENAEUM_MIGRATION was regenerated.

## 4. Upstream fixes to carry forward (A2/A3)
`26e8d87`/`a9ac839` TileDataService memory leak · `40a5b84` tracker dirty flags · `6b0e798` interaction tracer BlockPos · `84d39b7`, `47c5fde` DynamicStackHandler · `547c587` TileDataString · `4cdb29e` TileDataItemStack · `7731c07` FluidUtil (pyrotech#375; re-verify on 1.20.1) · `0a09085` StackHelper · `d9a4200` EnchantmentHelper (AW#264).

## 5. Open items
Gradle spike, inheritance-hook spike (A1); D-A01…D-A10 approval; Forge build confirmation.

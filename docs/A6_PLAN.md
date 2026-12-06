# A6 plan: API validation, automated tests, dedicated server and performance

Status: **APPROVED** by KuroNeko87 on 2026-12-05 with D-A49–D-A51, D-A53, D-A54 (clarifications in DECISION_LOG) and the D-A52
survey (its implementation decision follows the findings). A6 stays a hardening, compatibility, documentation and
release-readiness milestone: no speculative features. Progress: §10.
Roadmap row: ROADMAP §1 A6. Inputs: ARCHITECTURE §7 (genericity checks), API_CONTRACTS, API_INVENTORY,
DOWNSTREAM_COVERAGE, KNOWN_ISSUES AKI-18 – AKI-21, A4_PLAN §8 (shader note), Pyrotech KI-18 item 8, the verification
policy and audits A1–A5.

## 0. Summary
A6 proves that the library as built (A1–A5) is generic, documented, tested and fit for dedicated servers and for load,
so that A7 can package Athenaeum 1.0.0. It adds **no new feature API**. Where the review finds a problem, the fix is the
smallest one that keeps the contract (API_CONTRACTS) or, if a contract must change, a decision for KuroNeko87.

| Area | Already in place (reused) | New in A6 |
|---|---|---|
| Genericity | `ApiBoundaryHarness` (tiers, 1630 rule checks), `IntegrationBoundaryHarness` (V13); compiled Athenaeum classes contain no "pyrotech" string (checked 2026-12-05; 14 source files mention Pyrotech in comments only) | automated "no consumer reference" check on classes **and** resources; API usage report; downstream review |
| Documentation | javadoc on most `api` types; API_CONTRACTS §2 | javadoc completeness gate (doclint on `api`); contract rows linked to their tests |
| Tests | 64 Athenaeum GameTests, harnesses, lifecycle ×4, scripted client vs dedicated server (V10–V12) | contract-to-test map with gaps filled; a second scripted client (observer) for multiplayer sync; scripted ladder climb (Pyrotech KI-18 item 8) |
| Dedicated server | V3, V7 reach "Done"; V10–V12 | the scripted pair extended to two clients, late join and chunk re-entry |
| Performance | `/athenaeum sync_stats`; V11 frame-time probe (informational) | server tick and network cost with 500 synced block entities; `RecipeLookup` and inheritance at scale; reload time; budgets for KuroNeko87 to set |
| Compatibility backlog | AKI-18 mitigations (`Level#mayInteract`, cancellable `InteractionEvent`, `allow_scroll_interactions`); AKI-19 mitigation; D-A34 translucent ghost fallback | claim-mod review and guidance (AKI-18); AKI-19 decision; shader decision |

## 1. Requirements
| # | Requirement | Evidence |
|---|---|---|
| R1 | **No consumer references.** No class, string or resource of Athenaeum's main jar names Pyrotech or another consumer (ARCHITECTURE §7.1) | new check in `verifyReleaseJar` (class constant pools and resource paths/contents) + cloud harness; comment policy per D-A49 |
| R2 | **Every public API is used and tested generically** (§7.2): used by at least one Pyrotech device **and** one non-Pyrotech-shaped test-mod fixture, or explicitly justified | `ApiUsageReport` (bytecode scan of Athenaeum `api`, test mod and Pyrotech main): per public type and method, its users; unused members listed for D-A50 |
| R3 | **Downstream review** (§7.3): the needs of Artisan Workstumps (interaction) and Artisan Worktables 1.16 (sync, inventory) are expressible | written review in the A6 audit against DOWNSTREAM_COVERAGE, no implementation |
| R4 | **Javadoc complete** for the `api` packages (every public type, method and field; `package-info` with tier) | `javadoc -Xdoclint:all` on `api.*` as a build check (fails on missing docs in `api`); internal packages excluded |
| R5 | **Contracts covered by tests**: each API_CONTRACTS row names the GameTest, harness or scripted check that proves it; missing ones are added | contract-to-test table in API_CONTRACTS (new column) |
| R6 | **Multiplayer and dedicated server (scripted)**: a second, observing client sees the same synced state, receives deltas, gets the full state on late join and after leaving and re-entering the chunk range; hints follow stage changes for each player separately | V10/V12 extended with an observer client (D-A54); no manually controlled clients |
| R7 | **Performance measured** with fixed scenarios on the maintainer's machine: server tick time and sync traffic with 500 synced block entities (idle and changing), client frame time (existing probe), `RecipeLookup` with 10,000 recipes, inheritance with 5,000 sources, `/reload` duration | new verify step `perf` writing a report; budgets per D-A51 |
| R8 | **Compatibility backlog resolved or recorded**: AKI-18 (claim mods vs scroll), AKI-19 (quantity box), ghost under shader packs (A4_PLAN §8) | decisions D-A52, D-A53; guidance in docs; KNOWN_ISSUES updated |
| R9 | **Carried items**: Pyrotech KI-18 item 8 (client climbing the drying-rack ladder) through a scripted client; AKI-21 diagnostics kept, classification revisited only with new evidence | scripted check in Pyrotech (A6.3); AKI-21 unchanged unless it recurs |
| R10 | **Regression**: targeted runs during A6, one full regression at A6.6; A1–A5 not reopened without a regression | verification policy |

## 2. Approach per area
### 2.1 Genericity (R1–R3)
- **Consumer-reference check:** extend Athenaeum's `verifyReleaseJar` to scan class constant pools and resource paths and
  contents for `pyrotech` (and the other known consumer ids from DOWNSTREAM_COVERAGE). The same scan as a cloud harness.
- **Comments:** 14 main source files mention Pyrotech in javadoc, as the example consumer or as 1.12 history. Proposal
  D-A49: API javadoc uses neutral examples (a "drying rack" stays a generic example; ids like `pyrotech:...` become
  `examplemod:...`); 1.12 history notes may name the original mod. The compiled jar check is the gate.
- **API usage report:** a harness that maps every public member of `api.*` to its users in the test mod and in Pyrotech's
  compiled classes. Members with no generic test-mod use get one, or are justified in the audit; members with no use at
  all go to D-A50.
- **Downstream review:** check the A0 usage of Artisan Workstumps (interaction zones, tools, quantities) and Artisan
  Worktables 1.16 (synced data, inventories, capabilities) against today's API; record gaps as future work, never build
  them in A6.

### 2.2 Documentation (R4, R5)
- `javadoc` with doclint over `api` packages only, wired into `build` (V1). Missing docs are written; wording is checked
  against the implemented behaviour (the A5 audit found drift in design documents, not in javadoc).
- API_CONTRACTS gets a "Verified by" column; every row points at tests. Gaps get targeted GameTests or harness cases.

### 2.3 Multiplayer and dedicated server (R6, R9)
- **Observer client (D-A54):** the scripted pair gains a second scripted client (own folder and username, as the
  multiplayer instructions already allow) that only watches: it checks the shelf and synced test block states after each
  step of the acting client, joins late once, walks out of tracking range and back, and checks stage hints for a player
  without the stage while the actor has it. This replaces any manual multi-client session.
- **Ladder (Pyrotech KI-18 item 8):** a Pyrotech scripted client against a dedicated server climbs a two-rack column
  (forward + jump input), holds with sneak, descends, and the server checks positions and fall distance. Pyrotech owns
  the check; Athenaeum provides nothing new.
- Dedicated-server class loading: the V3/V7 servers additionally run with every optional mod present (JEI absent by
  nature; CraftTweaker, KubeJS, GameStages) once, to confirm no client class is reached.

### 2.4 Performance (R7)
- Fixtures in the test mod: a command that places N synced test blocks in a grid and a mode that changes one value per
  block every K ticks. Measurements: average and p95 server tick time (`MinecraftServer` tick times), packets and bytes
  per second from Athenaeum's sync counters, with one client connected (scripted pair).
- Harness microbenchmarks (cloud and device): `RecipeLookup.find` over 10,000 recipes of mixed ingredient kinds;
  inheritance over 5,000 sources with three chained rules; `DataRegistry` publication with 1,000 entries.
- `/reload` duration with the lifecycle fixtures and the Pyrotech fixtures.
- Budgets: D-A51 proposes recording the first run as the **baseline** and failing later runs only on a large regression
  (for example +50 %), because absolute numbers depend on the maintainer's machine. The frame-time probe stays informational.

### 2.5 Compatibility backlog (R8)
- **AKI-18:** survey how the common 1.20.1 claim mods (Open Parties and Claims, FTB Chunks, Cadmus) decide interaction
  (events used, `mayInteract`, fake-player handling) from their public sources; no runtime installation unless a
  question cannot be answered from the source. Options for D-A52: (a) keep the server switch and document it, (b) post a
  cancellable `PlayerInteractEvent.RightClickBlock` for scroll interactions too, (c) a small claim-check hook in
  `InteractionEvent` guidance. Recommendation follows the survey.
- **AKI-19:** decide (D-A53) between leaving the documented cosmetic issue, or moving the quantity text to its own render
  stage; a fix needs the scripted screenshot check (V11) and is only done if it is small.
- **Shader packs:** Oculus/Iris cannot be verified automatically. D-A53 proposes recording "ghost under shader packs" as a
  documented limitation with the existing translucent fallback, unless KuroNeko87 wants one manual visual check.

## 3. Milestones
| Step | Content | Verification |
|---|---|---|
| A6.1 | Consumer-reference check (jar + harness), javadoc neutral examples (D-A49), API usage report, downstream review | cloud harnesses; V1 |
| A6.2 | Javadoc completeness gate; API_CONTRACTS "Verified by"; missing tests added | V1, V2, harnesses |
| A6.3 | Observer client in the scripted pair; late join, tracking range, per-player hints; Pyrotech scripted ladder climb; dedicated servers with all optional mods | targeted `scripted`, `stages`, Pyrotech scripted step |
| A6.4 | Performance fixtures, `perf` verify step, microbenchmarks, baseline (D-A51) | `perf` on the maintainer's machine (informational on first run) |
| A6.5 | Compatibility backlog: AKI-18 survey and decision, AKI-19 and shader decisions, docs | as decided; V11 if rendering changes |
| A6.6 | A6 audit, full regression, close | `verify-a1.ps1` all steps + `perf` |

Order: genericity and docs first (they may move or rename public members before tests pin them), then tests and
multiplayer, then performance on the settled code, then the backlog, then the audit.

## 4. Testing strategy (verification policy)
- Automated first: harnesses in the cloud; GameTests and scripted clients on the maintainer's machine.
- Targeted runs during A6.1–A6.5; one full regression at A6.6.
- No manual gameplay, multiplayer or visual sessions unless a decision below asks for one (only the optional shader
  check in D-A53).
- Findings are classified (defect / test defect / environmental / defensive / limitation) with evidence before code
  changes; nothing unexecuted is marked passed.

## 5. Out of scope
- New feature APIs (GUI library D-A06 → A8 candidate; recipe codecs D-A39; recipe priorities D-A47; Athenaeum JEI base
  D-A44; other stage providers) unless the review shows a contract gap that blocks a current consumer.
- Packaging and publication (`-api` jar, Maven/GitHub Packages, CurseForge/Modrinth metadata): A7.
- Pyrotech device work beyond the ladder check.

## 6. Decisions for approval
| Id | Subject | Proposal |
|---|---|---|
| D-A49 | Consumer names in Athenaeum sources | Gate on the compiled jar (classes and resources); API javadoc uses neutral examples; 1.12 history notes may name Pyrotech |
| D-A50 | Public API members with no use | Keep only with a generic test-mod use or a written justification; otherwise move to `internal` before 1.0.0 (A7 freezes the API) |
| D-A51 | Performance budgets | First `perf` run is the baseline; later runs fail only on a large regression (proposed +50 %); frame time stays informational |
| D-A52 | Scroll interactions vs claim mods (AKI-18) | Decide after the source survey among: document the switch, post `RightClickBlock` for scroll too, or documented `InteractionEvent` guidance |
| D-A53 | AKI-19 and shader packs | AKI-19: fix only if small and screenshot-verified, else keep documented; shaders: documented limitation with the translucent fallback, optional single manual check |
| D-A54 | Observer client | Extend the scripted pair with a second scripted client instead of any manual multiplayer session |

## 7. Risks
| Risk | Mitigation |
|---|---|
| The usage report shows public members without a generic use, pushing changes into stable APIs | D-A50: internalize before 1.0.0, Pyrotech updated in the same change set; contract changes only with a decision |
| Two scripted clients on one machine are slower and may be flaky | one extra client only, observer role, own folder; timeouts and diagnostics as in V10/V12; AKI-21 rule applies |
| Performance numbers vary between runs | baseline plus relative threshold; three iterations per scenario, median reported |
| Claim mods differ widely | survey from source, guidance rather than per-mod code |

## 8. Compatibility with A1–A5
No completed milestone is reopened. Changes to stable APIs are limited to javadoc and, only with D-A50, moving unused
members to `internal`; Pyrotech is updated in the same coordinated change set (ROADMAP §2 rule).

## 9. Estimate
**M (3–4 sessions)**, as on the roadmap: A6.1–A6.2 about one session, A6.3 one, A6.4 about one, A6.5–A6.6 about one,
plus device runs.

## 10. Progress
| Step | State | Notes |
|---|---|---|
| A6.1 | **complete** (device runs 20261205-224334 → test fix → 20261205-225115: no failures) | `DependencyBoundaryHarness` (L1–L3, C1) + verify V14 on classes and release jar; release-jar rules for resource namespaces and mandatory dependencies; neutral API examples; `ApiUsageReport` → API_USAGE.md; review and downstream check in audits/A6_API_REVIEW.md; 3 members marked internal (no Pyrotech change needed); API_CONTRACTS §1 boundaries as built |
| A6.2 | **complete** (device runs 20261205-231506 → 3 constants documented → 20261205-233805: no failures) | Javadoc for every public/protected member of `api` and `integration` (contracts, side, lifecycle, ownership; callbacks marked); `apiDocCheck` Gradle gate in `check`/`build` and V1; API_CONTRACTS §2 complete with "Ownership and mutation" and "Verified by"; 9 new harness checks for documented contracts |
| A6.3 | **complete** (runs 20261205-235618 P-ladder, 20261206-002027 V3A/V7A, 20261206-004942 V10O/V12O; earlier failures were test, script and environment defects, TEST_MATRIX) | Observer client (`-Pathenaeum.scripted=observer`, `ScriptedObserverClient`, server barriers; V10O, V12O); Pyrotech scripted ladder pair (`-Ppyrotech.scripted`, P-ladder; 4-rack column so the descent starts above fall-damage height); one dedicated server per project with every optional mod (V3A, V7A); client build caches primed before any game starts |
| A6.4 | **complete** (run 20261206-014908; baseline recorded; earlier runs failed on a test defect, TEST_MATRIX; observations in AKI-22) | Verify step `perf`: dedicated perf server + one client (`-Pathenaeum.perf`, `PerfServer`, `PerfClient`): tick time baseline / 500 synced block entities idle / changing (warm-up 100 ticks, 3 windows of 200), delta traffic sent and received, initial-sync payload (update tags), reload / inheritance / `RecipeLookup` (index build and steady state) over a generated 10,000-recipe datapack with 5,000 inherited sources; report with machine, JVM and workload; first complete run = baseline, later runs ALARM above +50 % (with small absolute floors). Internal counters added (sent / received delta bytes, last post-processing duration) |
| A6.5 | **complete** (run 20261206-024514: C-ftbchunks, C-openpac PASS; V11 screenshot verifies AKI-19; Flan dropped by the D-A52 amendment after run 20261206-030721) | Scroll authorization for FTB Chunks and Open Parties and Claims (native APIs, all must allow, fail closed, rate-limited errors), startup report, warnings for Cadmus and Flan; verify step `claims`; ScrollProtectionHarness; docs/PROTECTION.md; AKI-18 updated; AKI-19 resolved; shader limitations documented (AKI-23) |
| A6.6 | **complete** (full regression 20261206-031727 44/45; C-openpac environmental, PASS on rerun 20261206-115506) | audits/A6_AUDIT.md: A6 **closed 2026-12-06** |

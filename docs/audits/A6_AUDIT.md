# A6 audit: API validation, automated tests, dedicated server

Status: **CLOSED 2026-12-06, accepted by KuroNeko87 the same day** (full regression run 20261206-031727: 44 of 45 checks PASS; the one failure, C-openpac,
was environmental and passed on rerun 20261206-115506, §9; no code changed between the two runs).
Date: 2026-12-06. Plan: A6_PLAN.md (approved 2026-12-05; progress §10). Decisions: D-A49–D-A54 (D-A52 decided
2026-12-06 and amended the same day). Sub-milestones A6.1–A6.5 completed and recorded in A6_PLAN §10; KuroNeko87 accepted
A6.4 and directed A6.5–A6.6 without a further approval cycle.

## 1. Verification status
| Layer | Evidence | Result |
|---|---|---|
| Cloud | javac Athenaeum main + testmod, Pyrotech main + gametest (0 code warnings); ApiBoundaryHarness; DependencyBoundary 5/5; IntegrationBoundary 8/8; ScrollProtectionHarness 19/19 with API stand-ins and 9/9 without; all A1–A5 harnesses; verify-a1.ps1 parse check | PASS |
| Targeted device runs (A6.1–A6.5) | 20261205-224334 → -225115 (A6.1); -231506 → -233805 (A6.2); -235618, 20261206-002027, -004942 (A6.3); -010958/-012050/-013121 → -014908 (A6.4); -024514, -030721 (A6.5) | all green after the fixes recorded in TEST_MATRIX |
| **Full regression** | Run 20261206-031727, `verify-a1.ps1` with every step (§1.1); rerun 20261206-115506 (`-Steps claims -Claims openpac`) | **45/45 PASS** (44 in the run, C-openpac on rerun) |
| Manual | none (verification policy; D-A53 shader check not taken) | — |

### 1.1 Full regression scope (one run, all steps)
| Step | Checks | Run 20261206-031727 |
|---|---|---|
| build | V1: compile, reobf, `verifyReleaseJar` (now also rejects claim-mod packages), `apiDocCheck` | PASS |
| gametest | V2 64/64, V2R | PASS |
| server | V3, V3A (every optional mod at once) | PASS |
| client | V4 | PASS |
| scripted | V10 (8 server + 41 client checks), V10O observer (5), V11 (6/6 screenshots, 0 render errors; frame time 13.34 ms avg, 14.92 ms p95, informational) | PASS |
| stages | V12 (11 + 50), V12O (6) | PASS |
| pyrotech | V5, V6 30/30, V6R, V14 consumer independence (classes and release jar), V13, V7, V7A, V8 | PASS |
| maven | V9 against the published jar | PASS |
| lifecycle | L-none/crafttweaker/kubejs/both, server 64/64 and client each | PASS |
| pyrotech-lifecycle | P-none/crafttweaker/kubejs/both | PASS |
| pyrotech-jei | J-textures, J-none/crafttweaker/kubejs/both | PASS |
| pyrotech-scripted | P-ladder (climb 3.42, no fall damage) | PASS |
| perf | P-perf; P-perf-baseline: no metric above +50 % (every timing at or below the baseline, traffic identical) | PASS |
| claims | C-ftbchunks 6/6 + 10 | PASS |
| | C-openpac | FAIL, environmental (§9); **PASS on rerun 20261206-115506** (6/6 + 10, 2 refusals logged) |

## 2. What A6 delivers
- **A6.1 consumer independence and API review (D-A49, D-A50):** `DependencyBoundaryHarness` and V14 on classes and the
  release jar; neutral API examples; `ApiUsageReport` → API_USAGE.md; three members internalized; review in
  A6_API_REVIEW.md.
- **A6.2 documentation (D-A50):** javadoc for every public and protected member of `api` and `integration`;
  `apiDocCheck` gate in `build`; API_CONTRACTS §2 with ownership and "Verified by".
- **A6.3 multiplayer and servers (D-A54):** observer client (late join, deltas, tracking range, per-player hints;
  V10O, V12O); Pyrotech scripted ladder pair (P-ladder, closes KI-18 item 8); servers with every optional mod (V3A, V7A).
- **A6.4 performance (D-A51):** `perf` step, recorded baseline, +50 % alarm; observations in AKI-22. No optimization
  was required.
- **A6.5 compatibility (D-A52, D-A53):** scroll authorization through the native APIs of FTB Chunks and Open Parties and
  Claims (all must allow, fail closed, rate-limited errors, startup report; warnings for Cadmus and Flan); verify step
  `claims`; docs/PROTECTION.md; AKI-19 fixed and screenshot-verified; shader limitations documented (AKI-23).

## 3. Decisions
| Id | Subject | State |
|---|---|---|
| D-A49 | Consumer names in Athenaeum sources | approved, implemented (V14) |
| D-A50 | Public members without use | approved, implemented (3 internalized, A6_API_REVIEW) |
| D-A51 | Performance budgets | approved; baseline recorded, alarm only |
| D-A52 | Scroll vs claim mods | decided (option C); **amended:** popular claim mods only, Flan dropped |
| D-A53 | AKI-19, shader packs | approved; AKI-19 resolved, shaders documented |
| D-A54 | Observer client | approved, implemented |

## 4. Contracts: consistency check
- `InteractionEvent` row of API_CONTRACTS, PROTECTION.md, DECISION_LOG D-A52 and KNOWN_ISSUES AKI-18 name the same
  supported mods (FTB Chunks, Open Parties and Claims) and the same unsupported ones (Cadmus, Flan). Corrected in A6.5
  after the amendment; no Flan reference left in code, build or verify script.
- The scroll path order (server validation, `mayInteract`, claim authorization, device gate, `InteractionEvent`) is the
  same in `InteractionExecutor`, PROTECTION.md and API_CONTRACTS.
- The verify script's step list and A6_PLAN agree (steps `perf` and `claims` included).

## 5. Release artifacts and dependency boundaries
- Athenaeum's release jar contains no test mod, fixtures, optional-mod classes or nested jars; `verifyReleaseJar`
  additionally rejects `dev/ftb/` and `xaero/` packages (V1).
- Claim adapters are internal, bound by reflection, loaded only when their mod is present; DependencyBoundary L3 limits
  their reflective names to their own packages (V14).
- Athenaeum never depends on Pyrotech (V14, C1).

## 6. Pyrotech
No Pyrotech feature work in A6 (plan §5). Added: the scripted ladder pair and the all-optional-mods server. Every
Pyrotech step of the regression passed (V5–V9, V13, P-*, J-*, P-ladder).

## 7. Defects and test defects found during A6
A6.1: a GameTest raced Forge's config watcher (test defect). A6.2: three record constants undocumented (defect, JDK 17
doclint). A6.3: midnight log rotation and archive selection in the script, observer watching an unsynced block, scrolls
landing on the pause screen, stale expected counts (test and script defects). A6.4: cold first load inside the timed
phase (test defect). A6.5: fluid-tank javadoc wrong about notification (doc defect); Flan's nested library kept SRG names
in the dev runtime (environmental) and its claim command created no claim (test defect), then Flan support dropped.

## 8. Carried forward (not reopened)
- AKI-18: claim mods other than FTB Chunks and Open Parties and Claims are unsupported; the documented setting is
  `allow_scroll_interactions = false`.
- AKI-20 config edits need a restart (Forge); AKI-21 scroll miss with GameStages (unclassified, not reproduced in A6); AKI-22 performance observations; AKI-23 shader packs.
- Pyrotech: KI-17, KI-18 (remaining drying-rack gaps owned by M2, M5, M8), KI-19.
- A7: packaging and publication, API freeze for 1.0.0.

## 9. Regression finding: C-openpac (run 20261206-031727)
- **Evidence:** the server reached Done with "Scroll protection: checked by Open Parties and Claims". The actor client
  connected at 03:56:57; the server started Forge's login handshake and sent all 23 handshake packets (03:56:57.4 –
  03:56:58.5). The client's debug log shows the connection opened but **no handshake packet received**. Thirty seconds
  later the connection dropped ("lost connection: Disconnected") and the client reported its connect timeout. No test
  command, claim or interaction ran; no Athenaeum code is in the login handshake.
- **Same configuration passed:** run 20261206-024514 (C-openpac 6/6 + 10); in that run the client logged the handshake
  packets 0.2 s after connecting. C-ftbchunks passed in the same regression a minute earlier.
- **Classification:** environmental (local network stall during login). No code change.
- **Rerun 20261206-115506:** C-openpac PASS: server checks 6/6, client 10 checks, observer PASS, both claim commands
  succeeded, 2 refusals by Open Parties and Claims logged. Not reproduced. KuroNeko87 (2026-12-06): kept as a non-reproduced incident with a suspected environmental cause; investigate only if it recurs.

## 10. Closure
A6 is closed. Every A6 requirement is implemented and verified on the maintainer's machine; decisions D-A49–D-A54 are
recorded; no completed milestone was reopened. Next: A7 (Pyrotech integration proof, packaging, API freeze for 1.0.0).

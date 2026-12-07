# A7 audit: release readiness of Athenaeum Unofficial 1.20.1-1.0.0

Status: **in progress (A7.6)**. Cloud checks done; the device regression on the release candidate and the final build
are pending. Nothing below is marked passed unless it ran; pending items say so.

## 1. Sub-milestones
| Step | State | Evidence |
|---|---|---|
| A7.1 API freeze | accepted | run 20261206-131656 (V1 `apiCompatCheck` OK) |
| A7.2 Release artifacts | accepted | runs 20261206-131656, -134959 (R-release byte-identical) |
| A7.3 Downstream validation | accepted | run 20261206-144511 (rc, clean-server; RC-pyrotech test defect fixed); production client check 15/15 (D-A60) |
| A7.4 Consumer documentation | accepted, pending device run of the new Gradle tasks | cloud: example mod compiles, 16/16 snippets equal |
| A7.5 Pyrotech transition review | accepted | 201/201 classes dispositioned; ATHENAEUM_REUSE.md; D-A62 |
| A7.6 Audit, regression, 1.0.0 | in progress | this document |

## 2. Requirements of the final audit
| Requirement (KuroNeko87, 2026-12-06) | How it is verified | Result |
|---|---|---|
| Examples source set and `exampleSnippetCheck` through the real Gradle build | V1 gates `> Task :compileExamplesJava` and `exampleSnippetCheck: DEVELOPER_GUIDE.md: 16 snippets` | **PASS** (run 20261206-165643) |
| All 16 snippets match their source | `exampleSnippetCheck` fails the build otherwise; cloud comparison with the same algorithm: 16/16 | **PASS** (V1, run 20261206-165643) |
| Example mod excluded from distributable artifacts | `verifyReleaseJar` (`com/example/`), `verifyReleaseArtifacts` (sources allow-list, javadoc `com/example/`), and the independent V1X scan of every jar in build/libs | **PASS** (V1, V1X: 0 entries in 3 jars) |
| Full release-candidate regression incl. release, rc, clean-server | `verify-a1.ps1 -AcceptEula` (all default steps) | run 20261206-165643: 6 FAIL, classified (F3–F6), ALARM F7; rerun of the affected steps pending |
| Corrected RC-pyrotech evidence pattern | RC-pyrotech `loaded from the jar=True` | **PASS** (run 20261206-165643) |
| Production client verification preserved | D-A60 PASS recorded (TEST_MATRIX 2026-12-06); not repeated (only metadata strings changed since: repository URL, description) | kept |
| API compatibility | `apiCompatCheck` in V1; cloud: `[apicompat] OK: self-test PASS, exposure 0, breaking 0, additions 0` | **PASS** (cloud and V1, run 20261206-165643) |
| Consumer independence | DependencyBoundary (cloud 5/5), ApiBoundary (cloud PASS, 1659 rule checks), V14 in the regression | **PASS** (cloud; V14 5/5 + 3/3) |
| Optional dependency boundaries | IntegrationBoundary (cloud 8/8), V13 and CS-athenaeum (Athenaeum alone on a production server) in the regression | **PASS** (cloud; V13 8/8 + 5/5; CS-athenaeum) |
| Licensing | full Apache-2.0 LICENSE and NOTICE in both repositories; modification notice in every Athenaeum source file (`licenseHeaderCheck`) and now every Pyrotech source file (finding F1); LICENSE/NOTICE in every jar (`verifyReleaseJar`, `verifyReleaseArtifacts`) | **PASS** (cloud; V1 licenseHeaderCheck, verifyReleaseJar, verifyReleaseArtifacts) |
| Documented limitations and deferred functionality retained | KNOWN_ISSUES AKI-18 to AKI-23 unchanged; INTEGRATIONS.md lists them for users; deferred: GUI library (A8 candidate), energy storage, texture packer; five post-1.0 gaps (ROADMAP §2, D-A62) | PASS (document review) |
| Public repository privacy and attribution cleanup intact | cloud scan of both working trees (personal name, e-mail, user paths, session links, co-author lines, AI mentions other than the README line): 0 findings; device: `consolidate-history.ps1 -AuditOnly` | cloud PASS; device pending |

## 3. Findings (classified before any change)
| # | Finding | Class | Action |
|---|---|---|---|
| F1 | Five Pyrotech source files (`Pyrotech`, `PyrotechModules`, three GameTest classes) lacked the Apache-2.0 modification notice that every other file carries | licensing documentation defect (Pyrotech is not distributed in A7) | header added; no code change |
| F2 | `mod_display_url` and `mod_issue_tracker` still pointed at the GitHub profile; `mod_description` still said interaction zones and sync came "in later milestones" | release metadata out of date | set to the published repositories and the current feature list **before** the candidate regression, so the validated candidate carries them and the final diff stays version-only |
| F3 | V10 (run 20261206-165643): ghost-scene check read `Minecraft.hitResult` one tick after aiming; the field is refreshed per rendered frame, so it still held the previous aim ("not on the shelf") | test defect (test mod, not distributed) | `pickIs` re-picks from the current rotation before reading |
| F4 | V12, V12O: the GameStages client's Gradle daemon (daemon-72688) logged "Accepted connection" at 17:06:38 and nothing after; no game log, no hs_err; the server waited | environmental (build tool) | rerun |
| F5 | V6R, P-crafttweaker-rc: `EXCEPTION_ACCESS_VIOLATION` in a C2 compiler thread of HotSpot 17.0.5, compiling JDK/Forge methods; no mod frames | environmental (JVM), AKI-25 | rerun; JDK update recommended after 1.0.0 |
| F6 | P-ladder-rc: client received none of the 23 login handshake packets; login timed out after 30 s | environmental, cause not established; second occurrence after A6.6 → AKI-24 | rerun; incident retained |
| F7 | P-perf-baseline ALARM: `lookup.indexBuildMs` 17.0 → 26.1 ms (+53 %) | measurement to review (D-A51: alarm, not budget); single cold timing, no lookup code changed since the baseline | perf rerun decides: variance if back within +50 % |
| F8 | P-perf-baseline evidence repeated 100 times with a wrong percentage | test defect (script: `-f` argument array multiplied by 100) | percentage computed separately |

## 4. Final build (after the candidate passes)
Pending: version change (`1.20.1-1.0.0`; Pyrotech `[1.20.1-1.0.0,1.20.1-2.0.0)`), `verify-a1.ps1 -Steps
build,clean-server,final -AcceptEula -CandidateDir <run>\release-2` (V1, V1X, CS-*, F-version, F-diff, F-pyrotech), final
SHA-256 and SHA-512 checksums, release record, checklist, closure.

## 5. Closure
Open.

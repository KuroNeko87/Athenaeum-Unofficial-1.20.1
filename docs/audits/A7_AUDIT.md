# A7 audit: release readiness of Athenaeum Unofficial 1.20.1-1.0.0

Status: **closed (2026-12-06)**. Athenaeum Unofficial 1.20.1-1.0.0 is built, verified and ready for publication by
KuroNeko87. Nothing below is marked passed unless it ran.

## 1. Sub-milestones
| Step | State | Evidence |
|---|---|---|
| A7.1 API freeze | accepted | run 20261206-131656 (V1 `apiCompatCheck` OK) |
| A7.2 Release artifacts | accepted | runs 20261206-131656, -134959 (R-release byte-identical) |
| A7.3 Downstream validation | accepted | run 20261206-144511 (rc, clean-server; RC-pyrotech test defect fixed); production client check 15/15 (D-A60) |
| A7.4 Consumer documentation | accepted; device-verified | V1 run 20261206-165643: compileExamplesJava, 16/16 snippets; V1X |
| A7.5 Pyrotech transition review | accepted | 201/201 classes dispositioned; ATHENAEUM_REUSE.md; D-A62 |
| A7.6 Audit, regression, 1.0.0 | **done** (final build PASS; privacy re-audit clean) | runs 20261206-165643, -201511, -211133 |

## 2. Requirements of the final audit
| Requirement (KuroNeko87, 2026-12-06) | How it is verified | Result |
|---|---|---|
| Examples source set and `exampleSnippetCheck` through the real Gradle build | V1 gates `> Task :compileExamplesJava` and `exampleSnippetCheck: DEVELOPER_GUIDE.md: 16 snippets` | **PASS** (run 20261206-165643) |
| All 16 snippets match their source | `exampleSnippetCheck` fails the build otherwise; cloud comparison with the same algorithm: 16/16 | **PASS** (V1, run 20261206-165643) |
| Example mod excluded from distributable artifacts | `verifyReleaseJar` (`com/example/`), `verifyReleaseArtifacts` (sources allow-list, javadoc `com/example/`), and the independent V1X scan of every jar in build/libs | **PASS** (V1, V1X: 0 entries in 3 jars) |
| Full release-candidate regression incl. release, rc, clean-server | `verify-a1.ps1 -AcceptEula` (all default steps) | run 20261206-165643: 6 FAIL, classified (F3–F6), ALARM F7; rerun 20261206-201511 of the affected steps: **PASS, no failures** → **candidate validated** |
| Corrected RC-pyrotech evidence pattern | RC-pyrotech `loaded from the jar=True` | **PASS** (run 20261206-165643) |
| Production client verification preserved | D-A60 PASS recorded (TEST_MATRIX 2026-12-06); not repeated (only metadata strings changed since: repository URL, description) | kept |
| API compatibility | `apiCompatCheck` in V1; cloud: `[apicompat] OK: self-test PASS, exposure 0, breaking 0, additions 0` | **PASS** (cloud and V1, run 20261206-165643) |
| Consumer independence | DependencyBoundary (cloud 5/5), ApiBoundary (cloud PASS, 1659 rule checks), V14 in the regression | **PASS** (cloud; V14 5/5 + 3/3) |
| Optional dependency boundaries | IntegrationBoundary (cloud 8/8), V13 and CS-athenaeum (Athenaeum alone on a production server) in the regression | **PASS** (cloud; V13 8/8 + 5/5; CS-athenaeum) |
| Licensing | full Apache-2.0 LICENSE and NOTICE in both repositories; modification notice in every Athenaeum source file (`licenseHeaderCheck`) and now every Pyrotech source file (finding F1); LICENSE/NOTICE in every jar (`verifyReleaseJar`, `verifyReleaseArtifacts`) | **PASS** (cloud; V1 licenseHeaderCheck, verifyReleaseJar, verifyReleaseArtifacts) |
| Documented limitations and deferred functionality retained | KNOWN_ISSUES AKI-18 to AKI-23 unchanged; INTEGRATIONS.md lists them for users; deferred: GUI library (A8 candidate), energy storage, texture packer; five post-1.0 gaps (ROADMAP §2, D-A62) | PASS (document review) |
| Public repository privacy and attribution cleanup intact | cloud scan of both working trees: 0 findings. Device: `consolidate-history.ps1 -AuditOnly` refuses once a remote exists (by design: it is the one-time consolidation tool), so the published repositories are audited read-only by a local script (same file rules on the committed tree, plus every commit's identity and message, and the local development notes untracked and excluded). First run: Pyrotech clean; Athenaeum 2 findings (F9, F10), both only in unpushed commits; fixed in the unpushed history; re-audit: **0 findings** in both repositories | **PASS** |

## 3. Findings (classified before any change)
| # | Finding | Class | Action |
|---|---|---|---|
| F1 | Five Pyrotech source files (`Pyrotech`, `PyrotechModules`, three GameTest classes) lacked the Apache-2.0 modification notice that every other file carries | licensing documentation defect (Pyrotech is not distributed in A7) | header added; no code change |
| F2 | `mod_display_url` and `mod_issue_tracker` still pointed at the GitHub profile; `mod_description` still said interaction zones and sync came "in later milestones" | release metadata out of date | set to the published repositories and the current feature list **before** the candidate regression, so the validated candidate carries them and the final diff stays version-only |
| F3 | V10 (run 20261206-165643): ghost-scene check read `Minecraft.hitResult` one tick after aiming; the field is refreshed per rendered frame, so it still held the previous aim ("not on the shelf") | test defect (test mod, not distributed) | `pickIs` re-picks from the current rotation before reading; rerun V10 41/41 |
| F4 | V12, V12O: the GameStages client's Gradle daemon (daemon-72688) logged "Accepted connection" at 17:06:38 and nothing after; no game log, no hs_err; the server waited | environmental (build tool) | rerun PASS (V12 11/11, V12O) |
| F5 | V6R, P-crafttweaker-rc: `EXCEPTION_ACCESS_VIOLATION` in a C2 compiler thread of HotSpot 17.0.5, compiling JDK/Forge methods; no mod frames | environmental (JVM), AKI-25 | rerun PASS; JDK update recommended after 1.0.0 |
| F6 | P-ladder-rc: client received none of the 23 login handshake packets; login timed out after 30 s | environmental, cause not established; second occurrence after A6.6 → AKI-24 | rerun PASS; incident retained |
| F7 | P-perf-baseline ALARM: `lookup.indexBuildMs` 17.0 → 26.1 ms (+53 %) | measurement to review (D-A51: alarm, not budget); single cold timing, no lookup code changed since the baseline | **resolved: variance** (rerun 17.9 ms vs baseline 17.0 ms; P-perf-baseline PASS) |
| F8 | P-perf-baseline evidence repeated 100 times with a wrong percentage | test defect (script: `-f` argument array multiplied by 100) | percentage computed separately |
| F9 | `forge-1.20.1-47.3.0-installer.jar.log` (1.2 MB, contains the maintainer's Windows user path) was committed: the clean-server step ran the Forge installer in the repository root, where the installer writes its log | privacy defect (verification tooling); in unpushed commits only | installer now runs inside the git-ignored `run\clean-server`; `*-installer.jar.log` ignored; the file is removed from every unpushed commit before anything is pushed |
| F10 | This audit's own privacy row named the local development-notes file | privacy wording defect (documentation), introduced in the unpushed release commit | reworded; the release commit is amended so no version of the line is published |

## 4. Final build
Version change: Athenaeum `mod_version=1.20.1-1.0.0`; Pyrotech `athenaeum_version=1.20.1-1.0.0`,
`athenaeum_version_range=[1.20.1-1.0.0,1.20.1-2.0.0)`. Nothing else changed in either build.

Run 20261206-211133 (`-Steps build,clean-server,final -CandidateDir verification\20261206-165643\release-2`): **no
failures**.
- V1 (incl. apicompat OK, examples, 16 snippets), V1X (0 leaked entries).
- Production smoke test on the 1.0.0 artifacts with Pyrotech's final declaration: CS-install, CS-athenaeum,
  CS-pyrotech (inheritance adds 5 recipes), CS-optional (all optional mods): Done, no errors from our mods, clean stop.
- F-version: 1.20.1-1.0.0; Pyrotech `athenaeum_version=1.20.1-1.0.0`, range `[1.20.1-1.0.0,1.20.1-2.0.0)`.
- F-diff against the validated candidate: 489 entries identical, 145 differ only by the version string (`META-INF/mods.toml`,
  `META-INF/MANIFEST.MF`, the POM, 142 javadoc pages whose titles carry the version), **0 other differences**. The
  sources jar is byte-identical to the candidate's.
- F-pyrotech: the built Pyrotech jar requires `[1.20.1-1.0.0,1.20.1-2.0.0)`.
- The full regression and the production client session were not repeated for the version change (as approved).

Final checksums (also in RELEASING.md §5 and `build/release`):

| File | SHA-256 | SHA-512 |
|---|---|---|
| athenaeum-1.20.1-1.0.0.jar | `bf9d6b369a7c74e9e492ba58aa71b9c23a35ca3ac75156aba3342fbfc528e97c` | `6cc3af963c1bce37c19aba537849578bc00b7849d802fd5c0c34b56ab61b7237780ebed59f483fcb5f13c150b41013c167b4e359b89cc11167d4ea52e9b1ca15` |
| athenaeum-1.20.1-1.0.0-sources.jar | `0d09b112952998bac5a943f2b0913c8fb2db79e4d1207179f7179f7a7932c89a` | `66dbdf3a600e79267b8686fa25e155876b1c08abdbe7a707fa97bbb4380f49d6a651556b92dc06122cde10b40d0342444e5503eacbba4bc0865cb581201246d1` |
| athenaeum-1.20.1-1.0.0-javadoc.jar | `d19aa788d33445bce4e45799bab6894b5ce100bcb6f70b855f2c9b7afd28d8b1` | `806fa7964973790be3c83a607e0ae84568b7b229f129e39edd38a03c66a624531612c54ec97366fdd9fc39d5aa83b65acbf265d46eddd38f55020e4bec771421` |
| athenaeum-1.20.1-1.0.0.pom | `8eaedb4a5456018cd5c64b5e5866824821578c5ca0a6948fab766420798cae2d` | `9aeb8a42dd6797387b1822a35722bd0fb30d8d2893d8acb58d39f5ef210b4eae6d7bd4716131b78d3a52e0e6a4c7a235de6e9c5ea4baaf1a256ee5c1bb2a4c28` |

F9 changes only the verification script and `.gitignore`; F10 only this document. Neither touches a build input, so the
artifacts above stand.

## 5. Closure
Retained: limitations AKI-18 to AKI-23 and the incidents AKI-24, AKI-25 (KNOWN_ISSUES.md; user-facing ones in
INTEGRATIONS.md); deferred functionality (GUI library as A8 candidate, energy storage, texture packer) and the five
post-1.0 gaps (ROADMAP §2, D-A62).

Privacy finalization (2026-12-06): the unpushed Athenaeum history was backed up as a verified bundle, the installer log
removed from all six unpushed commits and the release commit amended (F9, F10); afterwards no commit contains the log or
the reworded line. Read-only re-audit of both repositories (committed tree, every commit's identity and message, local
notes untracked and excluded): **0 findings** (Athenaeum 348 files, 7 commits; Pyrotech 196 files, 5 commits).

**A7 is closed.** Publication (tag `v1.20.1-1.0.0`, push, GitHub release, CurseForge/Modrinth) is KuroNeko87's decision
and is not part of A7 (RELEASE_CHECKLIST, section Publication).

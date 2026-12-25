# Release checklists: Athenaeum Unofficial

## 1.20.1-1.2.0 (prepared 2026-12-13 to 2026-12-25, D-A69–D-A72)
Items marked **KuroNeko87** are the maintainer's actions; nothing is tagged, pushed or published automatically.

### Candidate 1.20.1-1.2.0-rc.1
- [x] Implementation verified: run 20261213-014545 (84/84 Athenaeum, 279/279 Pyrotech GameTests, V9 against the candidate jar).
- [x] API: 0 breaking changes against `api/athenaeum-1.0.0.api` and `api/athenaeum-1.1.0.api` (both kept).
- [x] Pyrotech `athenaeum_version=1.20.1-1.2.0-rc.1`, range `[1.20.1-1.2.0-rc.1,1.20.1-2.0.0)`.
- [x] Release regression `verify-a1.ps1 -Steps build,release,gametest,server,client,maven,pyrotech,rc,clean-server -AcceptEula`: run 20261213-021610, no failures (34 checks).
- [~] Production client check: **waived by the maintainer** (2026-12-25; server-side and annotation-only changes, covered by RC-pyrotech and the clean servers).
- [x] `R-release`: byte-identical twice; checksums in RELEASING.md §5.

### Final 1.20.1-1.2.0
- [x] `mod_version=1.20.1-1.2.0`; CHANGELOG section `[1.20.1-1.2.0]` dated 2026-12-25.
- [x] `api/athenaeum-1.2.0.api` (1.0.0 and 1.1.0 kept); V1: baselines 3, breaking 0, additions 0.
- [x] Pyrotech `athenaeum_version=1.20.1-1.2.0`, range `[1.20.1-1.2.0,1.20.1-2.0.0)` (Pyrotech commit 3be6cf0).
- [x] `verify-a1.ps1 -Steps build,clean-server,final -AcceptEula -CandidateDir verification\20261213-021610\release-2`: run 20261225-121117 (F-version, F-diff version-only, F-pyrotech; CS-optional environmental on the fresh machine) + `clean-server` rerun 20261225-123210 (all PASS, same checksums).
- [x] `build/release` archived with SHA256SUMS and SHA512SUMS: `verification\20261225-121117\release-final`; RELEASING.md §5.
- [x] Release notes: docs/release/RELEASE_NOTES_1.2.0.md.
- [ ] Read-only privacy audit of both repositories (`git-backups\audit-public.ps1`) after the last commit, before any push: result not recorded here (run by the maintainer before publishing).
- [x] **KuroNeko87**: push Athenaeum `main`; tag `v1.20.1-1.2.0` on 7a9ece8; GitHub release with the four files, both checksum files and the release-notes text, marked Latest. Published 2026-12-25: https://github.com/KuroNeko87/Athenaeum-Unofficial-1.20.1/releases/tag/v1.20.1-1.2.0
- [ ] **KuroNeko87** (optional): CurseForge / Modrinth upload of the main jar only; Maven copy of `build/repo`.
- [ ] 1.1.0 is not published separately (superseded by 1.2.0, which carries its additions); its tag stays unused unless the maintainer decides otherwise.

---

## 1.20.1-1.1.0 (prepared 2026-12-07, D-A67)
Items marked **KuroNeko87** are the maintainer's actions; nothing is tagged, pushed or published automatically.

### Candidate 1.20.1-1.1.0-rc.1
- [x] `mod_version=1.20.1-1.1.0-rc.1`; CHANGELOG section `[1.20.1-1.1.0-rc.1]`.
- [x] API: 0 breaking changes against `api/athenaeum-1.0.0.api` (kept); `apiCompatCheck` now checks every kept baseline.
- [x] Pyrotech `athenaeum_version=1.20.1-1.1.0-rc.1`, `athenaeum_version_range=[1.20.1-1.1.0-rc.1,1.20.1-2.0.0)` (M2.1 needs 1.1.0 API).
- [x] Targeted release regression (D-A64): `verify-a1.ps1 -Steps build,release,gametest,server,client,maven,pyrotech,rc,clean-server -AcceptEula`: run 20261207-103913, no failures.
- [x] Production client check rows 1–18 (docs/release/PRODUCTION_CLIENT_CHECK.md; rows 16–18 are new for 1.1.0): all PASS, 2026-12-07.
- [x] `R-release`: byte-identical twice; checksums recorded in RELEASING.md §5.

### Final 1.20.1-1.1.0 (after the candidate is accepted)
- [x] `mod_version=1.20.1-1.1.0`; CHANGELOG section `[1.20.1-1.1.0]` with the date.
- [x] `gradlew apiBaseline` writes `api/athenaeum-1.1.0.api` (1.0.0 kept); `apiCompatCheck` passes against both (run 20261207-150148: baselines 2, breaking 0).
- [x] Pyrotech `athenaeum_version=1.20.1-1.1.0`, `athenaeum_version_range=[1.20.1-1.1.0,1.20.1-2.0.0)`.
- [x] `verify-a1.ps1 -Steps build,clean-server,final -AcceptEula -CandidateDir <candidate run>\release-candidate`: F-version, F-diff (version-only), F-pyrotech (run 20261207-150148, no failures).
- [x] `build/release` archived with SHA256SUMS and SHA512SUMS (`verification\20261207-150148\release-final`); RELEASING.md §5.
- [x] Read-only privacy audit of both repositories before any push: 0 findings (2026-12-07, after the release-record commit).
- [ ] **KuroNeko87**: tag `v1.20.1-1.1.0`, GitHub release with the four files and both checksum files.

---

## 1.20.1-1.0.0

Prepared in A7.2 (D-A57). Items marked **KuroNeko87** are the maintainer's actions; nothing here is published automatically.

## Before the release candidate is accepted
- [x] Full regression on the candidate passes (`verify-a1.ps1`, every step), TEST_MATRIX updated (runs 20261206-165643
      and rerun 20261206-201511).
- [x] Production client check done (D-A60, docs/release/PRODUCTION_CLIENT_CHECK.md; 15/15).
- [x] `R-release`: two clean builds compared; byte-identical, recorded in RELEASING.md §5.
- [x] A7 audit closed (2026-12-06).

## Final build (after acceptance)
- [x] `mod_version=1.20.1-1.0.0` in gradle.properties; CHANGELOG section `[1.20.1-1.0.0]` with the date.
- [x] Pyrotech `athenaeum_version=1.20.1-1.0.0`, `athenaeum_version_range=[1.20.1-1.0.0,1.20.1-2.0.0)`.
- [x] `verify-a1.ps1 -Steps build,clean-server,final -AcceptEula -CandidateDir <run>\release-2`: V1, V1X, the production
      smoke test (CS-*) on the final artifacts, F-version, F-diff (only the version string differs from the validated
      candidate), F-pyrotech (Pyrotech's jar requires `[1.20.1-1.0.0,1.20.1-2.0.0)`). Run 20261206-211133, no failures.
- [x] `build/release` archived with SHA256SUMS and SHA512SUMS (copy: `verification\20261206-211133\release-final`;
      checksums in RELEASING.md §5 and audits/A7_AUDIT.md §4). Rebuilding gives the same bytes.

## Publication (KuroNeko87)
- [x] Repository URL and issue tracker set to the published repository (`mod_display_url`, `mod_issue_tracker`; set before
      the A7.6 regression so the validated candidate already carries them).
- [x] Tag the release commit `v1.20.1-1.0.0` (annotated, on 0ad4b10; pushed 2026-12-06).
- [x] GitHub release: upload the four files and both checksum files from `build/release`; text from the CHANGELOG.
      Published 2026-12-06: https://github.com/KuroNeko87/Athenaeum-Unofficial-1.20.1/releases/tag/v1.20.1-1.0.0
- [ ] CurseForge / Modrinth (not yet published): project page from docs/release/STORE_PAGE.md; upload `athenaeum-1.20.1-1.0.0.jar` only;
      game version 1.20.1, loader Forge, environment client and server.
- [ ] Maven (optional): copy `build/repo` to the chosen host; consumers then use `com.kuroneko87:athenaeum:1.20.1-1.0.0`.
- [x] Pyrotech: commit the final dependency declaration.
- [x] Before pushing: read-only privacy audit of both repositories reports no findings (2026-12-06; repeat it if
      anything is committed before the push).

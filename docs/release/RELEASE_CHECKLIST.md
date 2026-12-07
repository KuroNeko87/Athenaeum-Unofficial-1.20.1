# Release checklist: Athenaeum Unofficial 1.20.1-1.0.0

Prepared in A7.2 (D-A57). Items marked **KuroNeko87** are the maintainer's actions; nothing here is published automatically.

## Before the release candidate is accepted
- [x] Full regression on the candidate passes (`verify-a1.ps1`, every step), TEST_MATRIX updated (runs 20261206-165643
      and rerun 20261206-201511).
- [x] Production client check done (D-A60, docs/release/PRODUCTION_CLIENT_CHECK.md; 15/15).
- [x] `R-release`: two clean builds compared; byte-identical, recorded in RELEASING.md §5.
- [ ] A7 audit closed (after the final build and the read-only privacy audit `git-backups\audit-public.ps1`).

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
- [ ] Tag the release commit `v1.20.1-1.0.0`.
- [ ] GitHub release: upload the four files and both checksum files from `build/release`; text from the CHANGELOG.
- [ ] CurseForge / Modrinth: project page from docs/release/STORE_PAGE.md; upload `athenaeum-1.20.1-1.0.0.jar` only;
      game version 1.20.1, loader Forge, environment client and server.
- [ ] Maven (optional): copy `build/repo` to the chosen host; consumers then use `com.kuroneko87:athenaeum:1.20.1-1.0.0`.
- [x] Pyrotech: commit the final dependency declaration.
- [ ] Before pushing: read-only privacy audit of both repositories reports no findings.

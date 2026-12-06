# Release checklist: Athenaeum Unofficial 1.20.1-1.0.0

Prepared in A7.2 (D-A57). Items marked **KuroNeko87** are the maintainer's actions; nothing here is published automatically.

## Before the release candidate is accepted
- [ ] Full regression on the candidate passes (`verify-a1.ps1`, every step), TEST_MATRIX updated.
- [ ] Production client check done (D-A60, docs/release/PRODUCTION_CLIENT_CHECK.md).
- [ ] `R-release`: two clean builds compared; result (byte-identical / normalized-equivalent) recorded in RELEASING.md §5.
- [ ] A7 audit closed.

## Final build (after acceptance)
- [ ] `mod_version=1.20.1-1.0.0` in gradle.properties; CHANGELOG section `[1.20.1-1.0.0]` with the date.
- [ ] Pyrotech `athenaeum_version=1.20.1-1.0.0`, `athenaeum_version_range=[1.20.1-1.0.0,1.20.1-2.0.0)`.
- [ ] `verify-a1.ps1 -Steps build,release` plus the production smoke test on the final artifacts.
- [ ] Diff of the final bundle against the validated candidate shows only version and release metadata changes.
- [ ] `build/release` archived with SHA256SUMS and SHA512SUMS.

## Publication (KuroNeko87)
- [ ] Confirm the repository URL and issue tracker (`mod_display_url`, `mod_issue_tracker` in gradle.properties; today
      the GitHub profile https://github.com/KuroNeko87). If they change, rebuild before publishing.
- [ ] Tag the release commit `v1.20.1-1.0.0`.
- [ ] GitHub release: upload the four files and both checksum files from `build/release`; text from the CHANGELOG.
- [ ] CurseForge / Modrinth: project page from docs/release/STORE_PAGE.md; upload `athenaeum-1.20.1-1.0.0.jar` only;
      game version 1.20.1, loader Forge, environment client and server.
- [ ] Maven (optional): copy `build/repo` to the chosen host; consumers then use `com.kuroneko87:athenaeum:1.20.1-1.0.0`.
- [ ] Pyrotech: commit the final dependency declaration.

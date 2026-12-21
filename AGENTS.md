# AGENTS.md

`nf-core-utils` is a Nextflow plugin. Pipelines call the `@Function` methods of `NfUtilsExtension`, which delegate to the classes beside it.

Run `mise run check` before you finish and fix what it reports; `mise run test <pattern>` runs one spec, and `mise doctor project` says what this machine can't run. The checks cover the exported API, beta marks, changelog format, snapshots and this file, so none of that is repeated here. What they cannot check:

- A test must be able to fail when the behavior is wrong. Do not assert a stub's own return value, restate the implementation, or re-check a setting the platform enforces.
- A user-visible change gets a `CHANGELOG.md` line under `## [Unreleased]` and an update to the function's page in `docs/`.
- Regenerate a validation snapshot only for an expected behavior change, and read its diff before you commit it.
- Never publish, tag or dispatch `.github/workflows/release.yml` without the maintainer's go-ahead for that exact version.
- After changing `[tools]` in `mise.toml`, run `MISE_LOCKED=0 mise lock`.

Before working on specs or validation workflows, read `src/test/AGENTS.md` or `validation/AGENTS.md`.

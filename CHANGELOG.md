# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Added the [migration guides](docs/migrations/index.md), starting with [Migrating to 1.0](docs/migrations/1.0.md) for pipelines on a 0.x release.
- Added the `nf-core-utils-migration` agent skill by Maxime U Garcia under `skills/`. It moved here from [maxulysse/nf-core-utils-migration](https://github.com/maxulysse/nf-core-utils-migration), and this repository is now its home. Its function map points to [Migrating from the template utilities](docs/migrations/template-utilities.md) instead of repeating it. Install it with `npx skills add nf-core/nf-core-utils --skill nf-core-utils-migration`.
- Added [Migrating from the template utilities](docs/migrations/template-utilities.md): replacing the pipeline template's helpers and utils subworkflows with plugin imports (checked on the generated template and nf-core/demo; a run against a 1.0 candidate is still to do).

## [0.8.0] - 2026-12-16

### Added

- Functions can ship as beta: outside the SemVer promise, marked in the docs and changelog, and warning once per run ([ADR-0003](docs/adr/0003-beta-functions.md)).
- Added `logColours(monochromeLogs)`: ANSI colour codes for terminal output, the same keys as the pipeline template.
- Beta: added `genomeExistsError()`: aborts with the available keys when `params.genome` is not in `params.genomes`, as in the pipeline template.
- `genomeExistsError()` takes the genome key as its one argument; passes with a `'null'` genome ([#148](https://github.com/nf-core/nf-core-utils/pull/148)).
- Beta: added `getReferences()` and `getReferenceNames()`: resolve and list the reference params named in a references schema ([#148](https://github.com/nf-core/nf-core-utils/pull/148)).
- Added `citationOutputs()`: citations as MultiQC HTML, BibTeX or CSL-JSON ([#111](https://github.com/nf-core/nf-core-utils/pull/111)).
- Citation map entries carry `info` (raw `meta.yml` tool map) and `version` ([#111](https://github.com/nf-core/nf-core-utils/pull/111)).
- Added ast-grep rules, run by pre-commit, that hold `CHANGELOG.md` to [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/) release headings and change types, and a hook that checks each release has its compare link at the bottom. Fixed the 0.1.0–0.3.0 links (tags have no `v` prefix) and added the missing 0.3.1 and 0.4.0 links. The 0.7.0 "Compatibility and migration" and "Known limitations" sections are now bold notes under the release heading.
- `collectVersions()`, `generateVersionReport()`, `generateComprehensiveReport()`, `toolsFromVersionsTopic()`, `citationsOnTheFly()` and the deprecated `processVersionsFromTopic()` / `processMixedVersionSources()` read versions topic records from typed processes, `record(process, tool, version)`, like `[process, tool, version]` tuples ([#137](https://github.com/nf-core/nf-core-utils/pull/137)).
- Rules for contributors and coding agents that used to be prose are now checks: `PublicApiContractTest` records every exported function as stable, beta or deprecated in `src/test/resources/public-api.txt` and checks the beta marks of ADR-0003; `ArchitectureRulesTest` stops new reads of the global Nextflow session, undocumented dependencies and specs without `@Title`; the snapshot hook rejects machine-specific values; a pull request that changes `src/main` needs a spec and a changelog entry. `AGENTS.md` is one 1 kB file that `CLAUDE.md` imports, held to a size budget by a hook; the docs it replaced are deleted.

### Changed

- The release process lives in [docs/releasing.md](docs/releasing.md). `mise run release-prep <version>` sets the version in `build.gradle`, every validation pin and, for a stable version, the changelog. Between releases `main` carries a `-dev` version, now `0.8.0-dev`. CI checks on every pull request that `build.gradle` and the pins agree, and `release.yml` takes its checks and release notes from the same script. This also fixes the stale `0.7.0-dev` pin in `citations-remote-modules`.
- Citations of a tool without a `homepage` link to its `documentation`, else its `tool_dev_url`, before falling back to its `description` ([#152](https://github.com/nf-core/nf-core-utils/issues/152)).
- Release approval now comes from the `plugin-release` environment's required reviewers: the workflow no longer checks team membership or needs `RELEASE_MEMBERS_READ_TOKEN`, and relies on that environment's settings ([ADR-0002](docs/adr/0002-release-approval-through-environment-reviewers.md)).
- Replaced prettier with oxfmt in the pre-commit hooks.
- Bibliography lists render a publication once when several tools share it.
- `methodsDescriptionText()` no longer modifies the `meta` map it is given ([#111](https://github.com/nf-core/nf-core-utils/pull/111)).
- Set `locked = true` in `mise.toml`, replacing `mise install --locked`.
- `processCitationsFromTopic()`, `generateModuleToolCitation()` and `autoToolCitationText()` cite tools like `citationsOnTheFly()`.
- `citationsOnTheFly()` and `getCitation()` accept `meta.yml` paths as `Path`.
- Unset `AGENT` and `CLAUDECODE` in `mise.toml` `[env]`: they turn on Nextflow agent mode, which breaks validation snapshots.
- Added uv 0.13.7 to `mise.toml` for the `website-docs` task.
- Removed the mise workspace graph (`monorepo_root`, `[monorepo]`, `gradle::`): with one Gradle project, `--affected` runs every task.
- Pinned GitHub Actions by commit SHA at their latest releases, and mise 2026.11.5 in CI.
- Added a `CI pass` job to `validation.yml`, the single required check.
- Added Renovate with the nf-core preset. It does not update Nextflow, which is bumped by hand.
- Refreshed the Nextflow pins to the newest stable patches: 25.10.9, 26.04.9 and 26.10.6 in the CI matrix, 26.10.6 for development.
- Deprecated version helpers delegate to `collectVersions()`; missing versions files log a warning ([#108](https://github.com/nf-core/nf-core-utils/pull/108)).
- The `NfcoreReportingUtils` reference page no longer documents `workflowSummaryMQC()` and `sectionLogs()`: they are internal helpers that a pipeline cannot import.

### Deprecated

- `getReferenceMetadata()` and `getReferenceAttribute()`: use `getReferences()` ([#148](https://github.com/nf-core/nf-core-utils/pull/148)).

### Fixed

- `completionEmail()` attaches the MultiQC report when it arrives as a nested list, as the pipeline template passes it (`[[path]]`). It logged `Could not read the MultiQC report` and sent the e-mail without it.
- Citations put each `meta.yml` text field on one line, so a `description`, author or title over several lines no longer breaks the YAML of the MultiQC methods description ([#152](https://github.com/nf-core/nf-core-utils/issues/152)).
- `getReferenceMetadata()` drops the empty lists nf-schema gives missing datasheet fields ([#148](https://github.com/nf-core/nf-core-utils/pull/148)).
- Fixed `collectVersions()` turning a legacy `versions.yml` version such as `1.20` into `1.2` ([#129](https://github.com/nf-core/nf-core-utils/pull/129), [nf-core/tools#4500](https://github.com/nf-core/tools/issues/4500)).
- Fixed `collectVersions()` dropping a single versions `Path`, local or remote ([#108](https://github.com/nf-core/nf-core-utils/pull/108)).
- Fixed `methodsDescriptionText()` and the report helpers failing on remote methods templates ([#110](https://github.com/nf-core/nf-core-utils/pull/110)).
- Fixed `collectVersions()` parsing remote path strings (`s3://`) as YAML ([#110](https://github.com/nf-core/nf-core-utils/pull/110)).
- Citations ignore, with a warning, a `doi` that is not a bare DOI ([#116](https://github.com/nf-core/nf-core-utils/pull/116)).
- `checkConfigProvided()` names the pipeline by its manifest name in its warning, as the pipeline template does, instead of the script name of a local run (`[main.nf]`) ([#163](https://github.com/nf-core/nf-core-utils/pull/163)).
- Fixed `completionEmail()`, `completionSummary()` and `checkProfileProvided()` rejecting `--monochrome_logs` and `--plaintext_email` given on the command line: they now accept `true`/`false` text ([#94](https://github.com/nf-core/nf-core-utils/issues/94)).
- Fixed `completionEmail()` ignoring the email templates of a pipeline on a remote file system ([#139](https://github.com/nf-core/nf-core-utils/pull/139)).
- Fixed `generateYamlFromEvalSyntax()` rejecting an `includeWorkflow` flag given on the command line: it now accepts `true`/`false` text ([#140](https://github.com/nf-core/nf-core-utils/pull/140)).
- Fixed `imNotification()`, `generateModuleToolCitation()`, `convertMetaYamlToTopicFormat()`, `getCitation()` and `processVersionsFromFile()` ignoring a file on a remote file system given as a `Path` or a URI string such as `s3://...` ([#141](https://github.com/nf-core/nf-core-utils/pull/141)).
- `citationsOnTheFly()` and `filterCitationsByTools()` match a tool whose versions name the conda package, such as `bioconductor-edger`, to its `meta.yml` tool key, such as `edgeR`, without case or the `bioconductor-` or `r-` prefix ([#151](https://github.com/nf-core/nf-core-utils/issues/151)).

## [0.7.0] - 2026-10-30

**Compatibility and migration:**

- **Nextflow:** requires 25.10.4 or newer; upgrade older runtimes before loading the plugin.
- **References:** replace removed `getReferencesFile()` / `getReferencesValue()` calls with `getReferencePath()`, `getReferenceMetadata()` or `getReferenceAttribute()` as appropriate.
- **Startup checks:** loading the plugin no longer validates pipeline startup. Call `checkConfigProvided()` and `checkProfileProvided(args)` explicitly during initialization, or retain equivalent pipeline-local checks.
- **Mail:** `completionEmail()` uses Nextflow's `sendMail()` transports; the removed `emailCommands()` / `runEmailCommand()` helpers and `assets/sendmail_template.txt` are no longer needed. Platform launches skip nf-core mail unless the Boolean `params.force_completion_email = true` is set; enable Platform notifications separately when relying on them ([#81](https://github.com/nf-core/nf-core-utils/pull/81)).
- **Citation metadata:** reads nested `publication.author`, `publication.year`, `publication.title` and `publication.source`. When no `publication` map is present, legacy flat `author`, `year`, `title` and `journal` fields remain supported; modules do not need to migrate in lockstep. DOI-only entries retain the tool name, and DOI/homepage links remain available ([#51](https://github.com/nf-core/nf-core-utils/pull/51)).
- **Citation artifacts:** `toolCitationText()` returns HTML for MultiQC, not plain text. The citations-on-the-fly example now writes `auto_citations.html` rather than `auto_citations.txt`; open the file in a browser and copy rendered text for manuscripts. This release retains the existing citation APIs; it does not introduce CSL-JSON output.

**Known limitations:**

- Versions-topic-driven citations cannot discover tools that do not emit to that topic, including the registry MultiQC module. Its citation and bibliography coverage remain tracked in [#89](https://github.com/nf-core/nf-core-utils/issues/89); the existing `extraTools` argument can select such tools manually, without a version segment. Do not add MultiQC to the same versions topic: its upstream module warns that this can deadlock the workflow.

### Added

- Added `getReferencePath()`, `getReferenceMetadata()` and `getReferenceAttribute()` to resolve reference parameters from a references datasheet, with `params.genomes` as fallback.
- Enabled the mise workspace project graph for this single-root Gradle plugin (`monorepo_root`, `config_roots`, and an explicit `gradle::` project) so `mise tasks graph` and `mise run --affected` work without literal `include` directives in `settings.gradle`.
- Configured Gradle toolchain detection to use mise's `JAVA_HOME` via `org.gradle.java.installations.fromEnv` in `gradle.properties`.
- Added the `website-docs` mise file task, which writes the user docs as pages of the nf-core website with their frontmatter, including an "Edit this page" link to the docs here. The website runs it on each release, as for the nf-core/tools API docs.
- Added a manually triggered release workflow that validates the plugin, publishes to the Nextflow Plugin Registry, verifies a fresh download, creates the GitHub release, and dispatches the documentation update.
- Added the `releasing-nf-core-utils` agent skill for guarded release preparation, partial-release recovery, and read-only GitHub/registry comparison ([#42](https://github.com/nf-core/nf-core-utils/pull/42)).
- Added full end-to-end CI validation for every supported stable Nextflow line (25.10, 26.04, and 26.10), retaining 25.10.4 as an additional startup-validation regression target.

### Changed

- `completionEmail()` now skips `email` and `email_on_fail` delivery on Seqera Platform launches (non-empty `TOWER_WORKFLOW_ID`), while preserving HTML/text summary reports and avoiding attachment access. CLI monitoring alone is unchanged. To retain nf-core email on Platform, set the boolean `params.force_completion_email = true` and configure a head-job mail transport; otherwise enable Platform's own notifications separately. This default does not detect Platform's notification toggle.
- `completionEmail()` now sends through Nextflow's built-in `sendMail()` instead of running `sendmail`/`mail` itself, so `--email` and `--email_on_fail` honour the `mail` config scope (SMTP), `NXF_ENABLE_AWS_SES` and the other transports used by `nextflow run -N`; without any of them Nextflow still falls back to the local `sendmail` or `mail` command. The HTML email has the text template as plain-text alternative, the pipeline logo inline as `cid:nfcorepipelinelogo`, and the MultiQC report attached below `max_multiqc_email_size`. A delivery failure is logged as a warning and does not fail the run. Pipelines no longer need `assets/sendmail_template.txt`, and the unused `emailCommands()` and `runEmailCommand()` helpers were removed ([nf-core/tools#112](https://github.com/nf-core/tools/issues/112)).
- Where `AWS_REGION` or `AWS_DEFAULT_REGION` is set and `nf-amazon` is loaded, completion email now uses AWS SES unless `mail.smtp` is configured. The launch machine's IAM principal needs `ses:SendRawEmail`, and `mail.from` must be an SES-verified identity. Explicit `NXF_ENABLE_AWS_SES=true` takes precedence over SMTP.
- Raised the minimum required Nextflow version to 25.10.4 so the declared compatibility floor matches the version tested in CI. Runs on older Nextflow versions must upgrade before loading the plugin.
- Improved citation formatting to follow [nf-core/modules Harvard style recommendation](https://github.com/nf-core/modules/blob/master/modules/meta-schema.json): short citations use `Author (year)` format (e.g. `Andrews (2010)`), italic `<em>et al.</em>`, DOI/homepage linking, and cleaner bibliography format ([#51](https://github.com/nf-core/nf-core-utils/pull/51)).
- The citations-on-the-fly example now writes `auto_citations.html` instead of `auto_citations.txt`, matching the HTML returned by `toolCitationText()`. Open the file in a browser and copy the rendered text for use in a manuscript; the example logs output paths rather than raw markup ([#51](https://github.com/nf-core/nf-core-utils/pull/51)).

### Removed

- Removed `getReferencesFile()` and `getReferencesValue()`.

### Fixed

- Corrected short citations for Harvard-style single authors (`Andrews, S.`) and compound surnames (`van der Walt, S.`), while retaining support for legacy author lists and flat citation metadata ([#51](https://github.com/nf-core/nf-core-utils/pull/51)).
- Restored the bibliography homepage link for tools with publication metadata but no DOI, including older flat-field metadata. DOI links still take precedence when available ([#51](https://github.com/nf-core/nf-core-utils/pull/51)).
- Fixed fresh Amp orbs missing validation tools: setup now installs mise, the locked Java/Nextflow/nf-test toolchain, and checksum-verified Miniforge with validation's Conda channels, and exposes them in subsequent login shells.
- Restored a 30-second wait limit for `completionEmail()` attachment preparation and delivery through Nextflow's mailer. A blocked SMTP connection or local mail command no longer holds up pipeline shutdown; timeouts warn without retrying, and temporary attachments remain owned by the sender until it exits ([#80](https://github.com/nf-core/nf-core-utils/pull/80)).
- Corrected completion-email examples to resolve the collected MultiQC reports only when bound, preventing an aborted run from blocking before the plugin's delivery deadline starts ([nf-core/tools#4486](https://github.com/nf-core/tools/pull/4486)).
- Removed observer-owned startup validation to avoid duplicate warnings when pipelines call exported or template-local checks. Pipelines relying only on the observer must explicitly call `checkConfigProvided()` and `checkProfileProvided(args)` during initialization. Profile validation now aborts with one `ERROR` label instead of two; loading the plugin alone no longer attempts validation whose errors Nextflow swallows ([#73](https://github.com/nf-core/nf-core-utils/issues/73)).
- Fixed `completionEmail()` renaming remote MultiQC attachments to generated temporary filenames. Attachments keep their original basename, and plaintext emails or runs without an email recipient no longer read/download reports or render the sendmail template. Temporary copies and their directories are cleaned up without changing summary report persistence ([#74](https://github.com/nf-core/nf-core-utils/issues/74)).
- Fixed parameter types such as `List<String>` showing as `List` in the docs, on GitHub and nf-co.re, where `<String>` was taken for an HTML tag.

## [0.6.0] - 2026-10-17

### Added

- Added `citationsOnTheFly()` and `toolsFromVersionsTopic()` to build tool citations from the `versions` topic (the tools that actually ran), resolved from module `meta.yml` — no per-module changes or hand-maintained tool list. Short citations are publication-ready, `tool (version, Author et al. year)`, with graceful fallback to DOI/url. Tools that never emit a version (e.g. MultiQC plugins like `multiqcsav`) can be added manually via `extraTools` ([#43](https://github.com/nf-core/nf-core-utils/pull/43)).

### Changed

- Renamed the prek configuration and its CI workflow back to the standard nf-core `.pre-commit-config.yaml` and `pre-commit.yml`, with the same hooks ([#38](https://github.com/nf-core/nf-core-utils/issues/38)).
- The docs are published on nf-co.re on each release, with admonitions written in the nf-core website syntax, without emojis, and with shorter headings for the table of contents.
- Enabled Gradle build caching, managed CI caches with `setup-gradle`, and added cache warming for Amp orbs.
- Replaced Make commands with `mise run` tasks and a shared, locked Java 21, Nextflow, and nf-test toolchain for development and CI.

### Fixed

- Fixed the workflow version of `collectVersions()`, `completionEmail()` and the other version reports missing the `-g<sha>` commit suffix of runs from a repository: `getWorkflowVersion()` without arguments now adds the commit of the run, as the template helpers did ([#68](https://github.com/nf-core/nf-core-utils/issues/68)).
- Fixed the startup config checks warning on every run: the profile and config files are read from the session, where Nextflow keeps them, and the positional argument check looks at the arguments of the script instead of the command line, which starts with `nextflow` ([#66](https://github.com/nf-core/nf-core-utils/issues/66)).
- Fixed the warnings, errors and completion summary of the plugin never reaching the console: the plugin logs under `nextflow.nfcore`, as the console only shows the loggers under `nextflow` ([#67](https://github.com/nf-core/nf-core-utils/issues/67)).
- Fixed `completionEmail()` never attaching the MultiQC report with an object storage work directory (`s3://`, `gs://`, `az://`): the report is copied locally for the sendmail template, which reads it with `new File()`, and `getSingleReport()` keeps the file system of a report given as a string. A remote `outdir` no longer creates a local `s3:` directory ([#65](https://github.com/nf-core/nf-core-utils/issues/65)).
- Fixed `Nextflow: unknown` in the version reports without a Nextflow version given or `NXF_VER` set: they fall back to the version of the running Nextflow.
- Fixed `completionEmail()` ignoring `plaintext_email`: a plaintext e-mail is sent as text with `mail`, and a failure to send the e-mail is a warning instead of an error in `onComplete`.
- Fixed `completionEmail()` aborting on an unwritable, unused `.sendmail_tmp.html` file and reporting success before the mail command finished: it now supplies input through a temporary file, checks the exit status, and terminates commands after 30 seconds before trying the fallback. Reports are saved before delivery, failed attachment copies are cleaned up, and cleanup errors remain warnings ([#71](https://github.com/nf-core/nf-core-utils/pull/71)).
- Removed webhook URLs and potentially credential-bearing response bodies and exception messages from notification logs. Notification validation no longer depends on real webhook or mail delivery ([#71](https://github.com/nf-core/nf-core-utils/pull/71)).
- Fixed malformed HTML tag (`</a>` → `</span>`) in `paramsSummaryMultiqc()`.
- Fixed broken links: the README link to the `NfCorePipelineExtension` docs, deleted with `NfcorePipelineUtils`, and the links to moved pages of the nf-core website in the utility docs.

## [0.5.0] - 2026-05-22

### Added

- Added a `PipelineExecutionContext` seam and focused validation, version, and reporting adapters to keep Nextflow extension functions thin.
- Added `SoftwareVersionReport` as the canonical implementation for merging heterogeneous software-version inputs.
- Added `ReferenceSelection` for genome/reference lookup and `igenomes_base` substitution.

### Changed

- Updated reporting orchestration to use explicit execution context data, including workflow metadata for methods-description templates.
- Migrated pre-commit configuration to `prek.toml` and added validation snapshot checks.

### Fixed

- Fixed `dumpParametersToJSON()` to serialize Nextflow parameter types and copy parameter reports through Nextflow file handling for cloud/remote paths.

## [0.4.0] - 2025-10-31

### Added

- Updated Nextflow Gradle plugin from version 1.0.0-beta.9 to 1.0.0-beta.12 for improved plugin development support
- New `getGenomeAttribute()` function to retrieve genome attributes from `params.genomes` for the selected genome

### Changed

- Changed pipeline start/complete messages from `log` to `TRACE` level to reduce console noise in normal operation
- Simplify and improve validation tests by using nft-utils for snapshots
- Enhanced `softwareVersionsToYAML()` to support mixed input sources including YAML strings, file paths, topic tuples, and maps ([#24](https://github.com/nf-core/nf-core-utils/pull/24))
- Improved Nextflow version detection in `workflowVersionToYAML()` with fallback to `NXF_VER` environment variable

### Fixed

- Fix versions needed for build and tests

## [0.3.1] - 2025-09-12

### Changed

- Updated Nextflow Gradle plugin from version 0.0.1-alpha3 to 1.0.0-beta.9 for improved plugin development support
- Simplified publishing configuration to use standard Nextflow plugin registry format

## [0.3.0] - 2025-08-27

### Added

- Topic channel citation management system for automatic citation collection ([#4](https://github.com/nf-core/nf-core-utils/issues/4), [#8](https://github.com/nf-core/nf-core-utils/pull/8))
- Comprehensive citation management with topic channel support ([#8](https://github.com/nf-core/nf-core-utils/pull/8))
- Topic-based version utilities for progressive migration ([#7](https://github.com/nf-core/nf-core-utils/pull/7))
- Color formatting for profile validation error messages ([#5](https://github.com/nf-core/nf-core-utils/issues/5), [#14](https://github.com/nf-core/nf-core-utils/pull/14))
- Comprehensive validation test suites with nf-test and snapshot testing

### Changed

- Standardized parameter naming from snake_case to camelCase
- Restructured documentation with modular organization ([#15](https://github.com/nf-core/nf-core-utils/pull/15))
- Optimized NfcoreNotificationUtils for better performance and code quality

### Fixed

- Notification system null pointer exceptions
- Pipeline utilities implementation issues
- Validation race conditions and improved YAML serialization

## [0.2.0] - 2025-06-23

### Changed

- Rename `nf-utils` to `nf-core-utils` ([#127](https://github.com/nextflow-io/plugins/pull/127))

## [0.1.0] - 2025-05-21

### Added

- Port Nextflow Pipeline Utils functions
- Port nf-core Pipeline Utils functions
- Port references Utils functions

[unreleased]: https://github.com/nf-core/nf-core-utils/compare/0.8.0...HEAD
[0.8.0]: https://github.com/nf-core/nf-core-utils/compare/0.7.0...0.8.0
[0.7.0]: https://github.com/nf-core/nf-core-utils/compare/0.6.0...0.7.0
[0.6.0]: https://github.com/nf-core/nf-core-utils/compare/0.5.0...0.6.0
[0.5.0]: https://github.com/nf-core/nf-core-utils/compare/0.4.0...0.5.0
[0.4.0]: https://github.com/nf-core/nf-core-utils/compare/0.3.1...0.4.0
[0.3.1]: https://github.com/nf-core/nf-core-utils/compare/0.3.0...0.3.1
[0.3.0]: https://github.com/nf-core/nf-core-utils/compare/0.2.0...0.3.0
[0.2.0]: https://github.com/nf-core/nf-core-utils/compare/0.1.0...0.2.0
[0.1.0]: https://github.com/nf-core/nf-core-utils/releases/tag/0.1.0

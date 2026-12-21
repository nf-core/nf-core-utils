# nf-core-utils plugin

The nf-core-utils plugin provides utility functions used by nf-core pipelines.

## Features

- [NextflowPipelineExtension](docs/NextflowPipelineExtension.md)
- [ReferencesExtension](docs/ReferencesExtension.md)
- [NfCore Utilities](docs/NfCoreUtilities.md)
- [Migration guides](docs/migrations/index.md)

## Agent skills

`skills/nf-core-utils-migration` is a skill that walks a coding agent through moving an nf-core pipeline onto this plugin. Install it into a pipeline with the [skills CLI](https://github.com/vercel-labs/skills):

```bash
npx skills add nf-core/nf-core-utils --skill nf-core-utils-migration
```

## Development setup

Install [mise](https://mise.jdx.dev/getting-started.html), then from the repository root:

```bash
mise install
mise tasks ls
```

`mise.toml` defines the development commands and tools: Temurin Java 21 (required
by the Gradle plugin), Nextflow 26.10.6, nf-test 0.9.5, and uv 0.13.7. `mise.lock` records exact
versions and checksums for Linux and macOS on x64 and ARM64. CI uses the same
configuration via `jdx/mise-action`.

Make is no longer used: replace `make <target>` with `mise run <target>`.
Available tasks are `assemble`, `test`, `clean`, `install`, `validate`,
`update-snapshots`, `website-docs`, and `release`. The Gradle
wrapper still manages Gradle itself.

`mise run website-docs --release <tag> [--output <dir>]` writes the user docs
as nf-core website pages. This file task requires [uv](https://docs.astral.sh/uv/),
which supplies Python and the script's inline dependencies. By default it writes
to `../sites/docs/src/content/docs/nf-core-tools/nf-core-utils`, for use when this
repository is checked out inside the website repository.

Use `mise exec -- <command>` for tools outside a task (for example,
`mise exec -- nextflow -version`), or optionally
[activate mise in your shell](https://mise.jdx.dev/getting-started.html#activate-mise).
Put personal overrides in the ignored `mise.local.toml`. After changing tool
versions, run `mise lock --platform linux-x64,linux-arm64,macos-x64,macos-arm64`
and commit both configuration and lockfile.

`gradle.properties` sets `org.gradle.java.installations.fromEnv=JAVA_HOME` so
Gradle's [toolchain detection](https://mise.jdx.dev/lang/java.html#gradle-toolchains-detection)
offers mise's selected JDK as a candidate. Confirm with
`mise exec -- ./gradlew -q javaToolchains` (run `mise exec -- ./gradlew --stop`
first if a daemon was started before that property was set). When Gradle itself
runs on that JDK, the listing shows `Detected by: Current JVM` for the same
home; `fromEnv` still registers it for toolchain resolution when the daemon JVM
differs.

## Building

To build the plugin:

```bash
mise run assemble
```

Run unit tests with `mise run test` (or `mise run test '*CitationUtilsTest'` for one
spec) and end-to-end tests with `mise run validate`. `mise run check` runs what CI
runs on a pull request apart from validation, and `mise doctor project` reports
what your machine is missing for these tasks, such as Conda or network access.
Validation installs the plugin first. Regenerate snapshots only for intended
behavior changes with `mise run update-snapshots`.

### Nextflow compatibility

The plugin requires Nextflow 25.10.4 or newer, as declared in `build.gradle`.
CI runs the full end-to-end suite, including startup warning counts and exit
statuses, on every supported stable release line: 25.10, 26.04, and 26.10.
The [validation matrix](.github/workflows/validation.yml) pins the latest patch of
each line (25.10.9, 26.04.9, and 26.10.6), plus the minimum 25.10.4 for the
startup-validation regression. Keep this matrix current when adopting a new stable release line or
changing the minimum supported version; edge releases are not part of it.

The examples in `docs/` use the strict syntax (`params {}` blocks and
`onComplete:`/`onError:` workflow sections). It is the default from Nextflow
26.04; on 25.10, run them with `export NXF_SYNTAX_PARSER=v2`.

To run the same suite against a matrix version locally, override the Nextflow
runtime without changing the locked development toolchain:

```bash
NXF_VER=25.10.4 mise run validate
```

### Build caching

Gradle's local build cache is enabled by default for builds and unit tests. Unchanged,
cacheable tasks can restore their outputs even after `./gradlew clean`; Gradle
invalidates entries when their declared inputs change. Use `--no-build-cache` to
disable reuse for a run, or `--rerun-tasks` to force task execution.

The build and validation workflows use `gradle/actions/setup-gradle` to cache
Gradle distributions, dependencies, and build outputs between GitHub Actions runs.
Only runs on the default branch write caches; pull requests restore them read-only.
The action's job summary reports cache usage. Configuration caching is not enabled.

For Amp orbs, `.agents/setup` installs mise and runs `mise install` for
Java 21, Nextflow, nf-test, and uv. It also installs checksum-verified Miniforge
26.9.4-1 with the `conda-forge` and `bioconda` channels required by validation.
The tools remain on `PATH` in subsequent login shells without interactive shell
activation. Setup builds and unit-tests the plugin through mise to warm the
Gradle cache; run `mise run validate` for end-to-end validation.

## Testing with Nextflow

The plugin can be tested without a local Nextflow installation:

1. Build and install the plugin to your local Nextflow installation: `mise run install`
2. Run a pipeline with the plugin, at the `version` set in `build.gradle`: `mise exec -- nextflow run hello -plugins nf-core-utils@<version>`

## Publish a release

[docs/releasing.md](docs/releasing.md) is the release process: preparing a version
with `mise run release-prep`, publishing through the
[Publish plugin release workflow](.github/workflows/release.yml), and recovering
from a partial release.

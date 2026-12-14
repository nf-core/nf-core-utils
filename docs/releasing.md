# Releasing nf-core-utils

Releases are stable `X.Y.Z` versions, published from `main` by the
[Publish plugin release workflow](../.github/workflows/release.yml). It takes two
people: one dispatches the run, and a required reviewer of the `plugin-release`
environment, who is someone else, approves it. The [release access controls](release-access-control.md)
explain that approval model and its limits.

There are no `-rc` tags. To try out a large release, publish a small stable release
first (for example 0.8.0 before 1.0.0) and test that.

A published version is never replaced, retagged or deleted. Fix a bad release with
a new patch version.

## Cut a release

1. **Pick the version.** Compare `main` with the latest release. New public
   functions get a minor version and compatible fixes a patch version. From 1.0.0
   on, removing or changing an exported function needs a major version.
2. **Prepare it.**

   ```bash
   mise run release-prep 0.8.0
   ```

   This sets `version` in `build.gradle`, moves every `nf-core-utils@` pin under
   `validation/` from `0.8.0-dev` to `0.8.0`, turns the changelog's Unreleased
   section into a dated `## [0.8.0]` section and updates the compare links. Read
   the new section and add any compatibility or migration notes by hand.

3. **Merge it.** Open a pull request named `chore(release): prepare nf-core-utils 0.8.0`
   and merge it through the usual review. CI runs the same file checks the release
   workflow runs at dispatch. Validation installs the local build first, so pins to
   a version that is not in the registry yet still pass.
4. **Dispatch** on `main`, with the merge commit of the release-prep pull request:

   ```bash
   gh workflow run release.yml --repo nf-core/nf-core-utils --ref main \
     -f version=0.8.0 -f expected_sha=<full merge commit SHA>
   ```

   If `main` has moved on since, the run stops before anything is published. Check
   the new commits and dispatch again with the current SHA.

5. **Approve.** A required reviewer other than the dispatcher reads the selected
   commit and approves the `plugin-release` deployment.
6. **Check the result.** The release run is green, the registry lists the version as
   `PUBLISHED`, the GitHub release exists, and the separate `website-docs.yml` run
   is green. The website pull request it opens still has to merge before the docs
   are live.

7. **Open the next development version.** In a small pull request, run
   `mise run release-prep 0.9.0-dev`. It moves `build.gradle` and the pins and
   leaves the changelog alone. Between releases `main` always carries a `-dev`
   version, so a local `mise run install` never lands in the folder of a
   published version, and `release.yml` refuses to publish it.

The workflow refuses a version that already has a tag, a GitHub release or a
registry entry. It builds and tests, publishes, checks the registry's SHA-512
against the built zip, reinstalls the plugin from the registry into an empty cache
and validates that copy, then tags the tested commit, creates the GitHub release
from the changelog section, and asks the website to update its docs. It keeps the
zip, test results, registry record and release notes as the `release-evidence`
artifact.

Before 1.0.0, also meet the release gates tracked in
[issue 56](https://github.com/nf-core/nf-core-utils/issues/56).

## When a release fails

First find out whether the version reached the registry:

```bash
curl --fail --silent --show-error \
  'https://registry.nextflow.io/api/v1/plugins/nf-core-utils/<version>'
```

- **Not published (404):** fix the cause and dispatch again. To retry the same run,
  use **Re-run all jobs**; re-running only the failed job cannot reuse the earlier
  approval.
- **Published, but a later step failed:** do not dispatch again. Using the failed
  run's commit and `release-evidence`, confirm the registry checksum and run the
  fresh-download validation, then create the missing GitHub release at that commit.
  If the evidence is missing or does not match, stop and ask the other maintainers.
- **Present but not `PUBLISHED`:** stop and ask the registry maintainers.
- **Only the docs step failed:** rerun `website-docs.yml` with the release tag as
  `ref_name`.

## Setup and testing the controls

The `plugin-release` environment needs at least one required reviewer, self-review
prevention, no admin bypass, and deployments from `main` only. Keep `NPR_API_KEY`
as a secret of that environment alone, entered through GitHub's secret input. The
docs dispatch also needs the `nf_core_bot_auth_token` secret.

To test the approval without publishing, dispatch with `-F dry_run=true`. The
version is ignored, approval is still required, and the job holds no publishing
credential.

Publish from a laptop only if CI is unavailable and the other maintainers agree.
`mise run release` uploads the zip and nothing else: no tests, tag or GitHub
release, so run the same checks and steps by hand.

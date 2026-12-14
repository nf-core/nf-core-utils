# DRAFT: not approved. Release gates and rollback rules for 1.0.0 (#56)

This is a proposed gate checklist and rollback policy for tagging 1.0.0. Nothing here is
approved or in force. Current status, approvers and evidence are tracked in #56. How to
cut a release, and how to recover when a release run fails, is in
[`docs/releasing.md`](../../releasing.md).

## 1. Gates

Every gate needs a linked artifact (run URL, command output or PR) at the final SHA. A
skipped or no-op check does not count.

| Gate                | Requirement                                                                                                                                                                                                                                                |
| ------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| G1 Scope            | Every generic template utility maps to an existing export (the migration guide `docs/migrations/template-utilities.md`, #145, #55). The generated template runs success and failure paths against the candidate zip (#119, #60).                           |
| G2 Build            | Fresh `mise run assemble`, `mise run test` and `mise run validate` on the final SHA, with test counts shown and no skipped suite. CI Plugin Validation is green on every supported stable Nextflow line in `validation.yml` at that SHA.                   |
| G3 Reports          | The completion report persists without recipients and on delivery failure. Failure-only mail, attachments, remote paths and Platform suppression work. MultiQC integration does not write MultiQC into the versions topic (#89). No live external sends.   |
| G4 Docs             | Every public example calls a real export with real values, is executed and not only linted, and states its runtime and parser requirements (#61).                                                                                                          |
| G5 Candidate        | The candidate consumers, reviewers and promotion approver are named in #60, with the sha512 of the candidate zip they ran. Evidence comes from the generated template, nf-core/rnaseq and nf-core/createpanelrefs.                                         |
| G6 Release controls | Read-back of the `plugin-release` environment: required reviewers, no self-review, no admin bypass, `main` only, `NPR_API_KEY` scoped to the environment. A dry-run dispatch is recorded (#59).                                                            |
| G7 Consistency      | The `build.gradle` version, the validation pins and a dated CHANGELOG section with 1.0 migration notes agree, and the `release.yml` prerequisites pass. The selected SHA has green CI.                                                                     |
| G8 Post-publish     | Registry status is `PUBLISHED` and sha512 equals the built zip. A fresh-cache nf-test passes. The GitHub release and tag point at the tested SHA. The release-evidence artifact is kept. The website-docs run is green and the website PR is merged (#61). |
| G9 Pin-back         | A known-good combination is documented and tested: plugin 0.7.0 with the template pinned to it, and the template commit that uses 1.0.0.                                                                                                                   |
| G10 Review bypass   | The temporary admin bypass on `main` and the `1.0.0` tag block are removed before `release.yml` is dispatched with `version=1.0.0` (#135).                                                                                                                 |

## 2. Rollback rules

Rules R2-R5, for a release run that fails part way, are the recovery steps in
[`docs/releasing.md`](../../releasing.md#when-a-release-fails).

| Rule | Policy                                                                                                                                                                                                                                                                                 |
| ---- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| R1   | Published versions, tags and GitHub releases are immutable. Never delete, overwrite, retag or re-upload. Fix defects with a new patch version (1.0.1).                                                                                                                                 |
| R6   | Defective 1.0.0 after publish: callers pin back to the known-good version (`nf-core-utils@0.7.0` or the last good 1.0.x) in `nextflow.config`. The template owners revert the template pin PR. Publish 1.0.1 through the same guarded path. The CHANGELOG notes the withdrawn version. |
| R7   | No data migration exists. If a future version writes state, amend this policy before that release.                                                                                                                                                                                     |
| R8   | Never loosen release controls (broad credentials, bypass) to speed recovery. Pause and repair the policy.                                                                                                                                                                              |

## 3. Open questions for the maintainers

1. Who is the 1.0.0 promotion approver, and who is the second environment approver?
2. May a defective release be marked "do not use" while immutable releases are off?
3. Is a lasting tag ruleset in scope for 1.0, or deferred to the access-control follow-up?
4. Do you approve G1-G10 and R1, R6-R8 as written?

# Extraction inventory for the 1.0.0 pipeline template (#55)

This file keeps what maintainers need and pipeline authors do not: the plugin gaps
found when mapping the nf-core pipeline template onto `nf-core-utils`, and where the
plugin behaves differently from the template code it replaces.

- The template-to-plugin function map is the migration guide,
  `docs/migrations/template-utilities.md` (#145). It is the one users read and the
  website publishes.
- The export list, with each function's stable, beta or deprecated status, is
  `src/test/resources/public-api.txt`, checked by `PublicApiContractTest`.
- Progress and open verification items are tracked as a checklist in #55.

Functions are cited by name. Template references (`T:`) are to
`nf-core/tools` `nf_core/pipeline-template` at `9ae33b4`, and modules references (`M:`)
to `nf-core/modules` `subworkflows/nf-core` at `1fdaa84`.

## 1. Plugin gaps

Gap IDs use `X` so they are not confused with the release gates (G1-G10) in
`release-gates.md`.

| ID  | Gap                                                                                                                                                      | Decision                                                                                                                                              |
| --- | -------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------- |
| X1  | Legacy `versions.yml` versions such as `1.20` were loaded as floats and written as `1.2` (nf-core/tools#4500). M:83-95 uses `yaml.compose`.              | Fix in 1.0 (#129): legacy text such as `1.20` is kept.                                                                                                |
| X2  | Version quoting and shape differ from the template: numeric-looking versions are quoted, output is one merged string, and the Workflow block comes last. | Keep: `collectVersions()` quotes numeric-looking versions (`'1.17'`); legacy floats keep their text and render unquoted. The shape is pinned by #130. |
| X3  | `logColours` was not exported.                                                                                                                           | Exported in 1.0 (#128).                                                                                                                               |
| X4  | `genomeExistsError` had no plugin equivalent.                                                                                                            | Added in 1.0 as a beta function that takes the genome key (#128, #148; ADR-0003).                                                                     |
| X5  | Docs named functions that are not exports: `sectionLogs`, `workflowSummaryMQC`, `getSingleReport`.                                                       | They stay internal; the docs no longer list them as callable (#112).                                                                                  |
| X6  | No packaged default email template, and no pipeline-name binding.                                                                                        | For 1.0, email templates stay in the pipeline's `assets/` and are not bundled (#118). Slack and Teams JSON templates are not bundled either.          |
| X7  | `completionEmail`, `completionSummary` and `checkProfileProvided` mishandled text flags such as `"true"` and `"false"`.                                  | Narrow fix in 1.0 with no renames (#127). The wider redesign (#113, #114, #121) stays in 2.0.                                                         |

## 2. Behaviour differences from the template

These are deliberate or harmless, but a reviewer comparing a migrated pipeline with the
template should expect them.

- `dumpParametersToJSON(outdir, params)` takes `params` explicitly, writes its temp file
  in `java.io.tmpdir`, and logs errors instead of throwing them.
- `checkCondaChannels` returns a boolean and also warns when no conda channels are found.
- `checkProfileProvided` throws `AbortOperationException` instead of calling `error()`,
  with the same `ERROR ~` text. `monochromeLogs` defaults to true.
- `collectVersions` replaces `workflowVersionToYAML`, `softwareVersionsToYAML` and the
  topic `branch`/`groupTuple` wiring with one call on a `.toList()`'d channel. It returns
  one YAML string, not a channel of per-process strings. The Nextflow version comes from
  config `nextflow.version`, then `NXF_VER`, then the running version; the template uses
  `workflow.nextflow.version`.
- `paramsSummaryMultiqc` closes the N/A span with `</span>`; the template has a `</a>`
  typo.
- `methodsDescriptionText` defaults `tool_citations` to "No tools used in the workflow."
  and `tool_bibliography` to "No bibliography entries found."; the template defaults
  both to an empty string.
- `getGenomeAttribute` reads `session.config.params`, not live `params`, and needs a
  String `genome`.
- `completionEmail`:
  1. A missing template file logs a warning and falls back to the body
     `Default email content` (see X6).
  2. It sends through `Nextflow.sendMail`, with a 30 second delivery timeout, so
     `assets/sendmail_template.txt` is no longer used.
  3. It honours `plaintext_email`. T:307-309 builds an exception and never throws it.
  4. It skips sending for Seqera Platform launches (`TOWER_WORKFLOW_ID`) unless
     `params.force_completion_email` is true.
  5. It writes the report files before sending, and only when called.
  6. Its template bindings are `version`, `runName`, `success`, `dateComplete`,
     `duration`, `exitStatus`, `errorMessage`, `errorReport`, `commandLine`,
     `projectDir` and `summary`.

## 3. The nf-schema boundary

The template calls nf-schema directly: `PIPELINE_INITIALISATION` includes `paramsHelp`,
`paramsSummaryLog`, `paramsSummaryMap`, `samplesheetToList` and `validateParameters` from
`plugin/nf-schema` (nf-core/tools#3870). The `UTILS_NFSCHEMA_PLUGIN` wrapper subworkflow
is dropped in 1.0, and the template's `modules.json` no longer tracks it, so an
nf-schema update is a bump of the `nf-schema@x.y.z` pin in `nextflow.config`, with no
modules release or subworkflow update.

A possible follow-up, not decided: `nf-core-utils` could declare nf-schema as a plugin
dependency, the way one Nextflow plugin can require another, so pipelines get a
compatible nf-schema with the plugin.

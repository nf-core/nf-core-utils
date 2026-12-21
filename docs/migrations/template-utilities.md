# Migrating from the template utilities

This guide is for pipelines built from the nf-core pipeline template that carry their own copies of the template helpers (`getWorkflowVersion`, `dumpParametersToJSON`, `completionEmail`, `getGenomeAttribute` and others) and the `utils_nextflow_pipeline`, `utils_nfcore_pipeline` and `utils_nfschema_plugin` subworkflows. It replaces those copies with imports from nf-core-utils 1.0. Most call sites keep their shape; a few change, and a few behave differently. Each section below shows the template code, the plugin call, and what differs.

Pipelines that already load a 0.x release of the plugin should read [Migrating to 1.0](1.0.md) instead.

:::warning{title="Pending a verified run"}
The examples have been run on the generated template and nf-core/demo with the plugin built from `main` (see Verified runs), but not yet against an installed 1.0 candidate (nf-core/nf-core-utils#119).
:::

## Requirements

- Nextflow 25.10.4 or newer. CI tests the minimum and every supported stable release line (25.10, 26.04 and 26.10).
- nf-core-utils 1.0 in `nextflow.config`:

```groovy
plugins {
    id 'nf-core-utils@1.0.0'
}
```

0.8.0 already has every function and behaviour this guide describes, so you can migrate on `nf-core-utils@0.8.0` now and change only the version for 1.0.

The template migration itself is carried by nf-core/tools#3870.

:::note{title="Migrating with an agent"}
The [`nf-core-utils-migration`](https://github.com/nf-core/nf-core-utils/tree/main/skills/nf-core-utils-migration) skill walks a coding agent through this migration on a real pipeline: inventory, signatures from the pinned plugin, the replacements, external `plugins {}` blocks, verification and the PR. Install it into the pipeline with the [skills CLI](https://github.com/vercel-labs/skills):

```bash
npx skills add nf-core/nf-core-utils --skill nf-core-utils-migration
```

:::

## Updating your pipeline

Import from the plugin in the file that calls the function:

```nextflow
include { checkConfigProvided; checkProfileProvided; getWorkflowVersion; dumpParametersToJSON; checkCondaChannels; collectVersions; paramsSummaryMultiqc; methodsDescriptionText; completionEmail; completionSummary; getGenomeAttribute; genomeExistsError; logColours } from 'plugin/nf-core-utils'
```

The "before" blocks show the shape of the template code, not a verbatim copy. The template at nf-core/tools `9ae33b4` is the reference.

:::note{title="Template pins lag nf-core/modules"}
The template pins older copies of the utils subworkflows than nf-core/modules master. Compare against the pin in your `modules.json`.
:::

### Startup checks

Before, in the `utils_nfcore_pipeline` subworkflow:

```nextflow
UTILS_NFCORE_PIPELINE(nextflow_cli_args)
```

After, call the checks directly in the initialisation subworkflow:

```nextflow
workflow PIPELINE_INITIALISATION {
    take:
    nextflow_cli_args

    main:
    checkConfigProvided()
    checkProfileProvided(nextflow_cli_args, params.monochrome_logs)
}
```

`checkConfigProvided()` returns a boolean. `checkProfileProvided(List args, Object monochromeLogs = true)` throws an `AbortOperationException` with the template's message. Nextflow prints it as `ERROR ~ ...`, where the template's `error()` printed the message without the `ERROR ~` prefix. Note the `monochromeLogs` default is `true`.

:::note{title="One set of startup messages"}
Keep the call where the template made it, and call it once, so startup messages appear once.
:::

### Parameter help, summary and validation

The `UTILS_NFSCHEMA_PLUGIN` wrapper is removed in 1.0. Call the nf-schema functions directly, as nf-core/tools#3870 does in the template. Before:

```nextflow
UTILS_NFSCHEMA_PLUGIN(workflow, validate_params, null, help, help_full, show_hidden, before_text, after_text, command, null)
```

After, with `paramsHelp`, `paramsSummaryLog` and `validateParameters` included from `plugin/nf-schema`:

```nextflow
if (help || help_full) {
    log.info(paramsHelp(
        [
            beforeText: before_text,
            afterText: after_text,
            command: command,
            showHidden: show_hidden,
            fullHelp: help_full,
        ],
        (help instanceof String && help != "true") ? help : "",
    ))
    System.exit(0)
}

log.info(before_text)
log.info(paramsSummaryLog(workflow))
log.info(after_text)

if (validate_params) {
    validateParameters()
}
```

These are nf-schema functions, not nf-core-utils ones: their behaviour is unchanged. If the old call passed `cast_cli_params: false` or a parameters schema, pass the same to `validateParameters()`.

### Workflow version

Before:

```nextflow
def getWorkflowVersion() {
    def version_string = "" as String
    if (workflow.manifest.version) {
        def prefix_v = workflow.manifest.version[0] != 'v' ? 'v' : ''
        version_string += "${prefix_v}${workflow.manifest.version}"
    }
    if (workflow.commitId) {
        version_string += "-g${workflow.commitId[0..6]}"
    }
    return version_string
}
```

After, `getWorkflowVersion(String version = null, String commitId = null)`:

```nextflow
def version = getWorkflowVersion()
```

The `v` prefix and the `-g<7-character sha>` suffix are the same.

### Parameters as JSON

Before:

```nextflow
dumpParametersToJSON(params.outdir)
```

After, `dumpParametersToJSON(String outdir, Map params)`. **The params map is now an explicit second argument:**

```nextflow
dumpParametersToJSON(params.outdir, params)
```

A null `outdir` returns without writing. Errors are logged, not thrown, and the temporary file is written under `java.io.tmpdir`. Parameters whose value is null are left out of the file, where the template wrote them as `null`.

### Conda channels

Before:

```nextflow
checkCondaChannels()
```

After, `checkCondaChannels()` returns a boolean and adds a warning when no channels are found. When conda can't be run, it warns and returns `true`, so the check never stops a run:

```nextflow
def channels_ok = checkCondaChannels()
```

The decision to run the check when a conda profile is active stays in the pipeline.

### Software versions

Before, topic tuples grouped and written per process:

```nextflow
topic_versions = channel.topic('versions')
    .map { process, tool, version -> [process, "${tool}: ${version}"] }
    .unique()
    .map { process, line -> "${process}:\n  ${line}" }
```

After, `collectVersions(Object input, Object nextflowVersion = null)`. **Collect the channel to a list first;** one call handles topic tuples, records from typed processes, `Path` objects and strings:

```nextflow
channel.topic('versions')
    .toList()
    .map { collected -> collectVersions(collected) }
```

:::warning{title="Output differs"}
The result is **one merged YAML string**, not a channel of per-process strings. Name and store the file in the pipeline (the template's `collectFile` name and `storeDir` stay pipeline-owned). The `Workflow` block comes last, and the Nextflow version resolves from `nextflow.version` in config, then `NXF_VER`, then the running version.
:::

:::warning{title="Version quoting"}
`collectVersions()` writes YAML with SnakeYAML, which quotes numeric-looking versions (`fastqc: '2.0'`, `ten: '1.10'`). The template writes topic versions bare. It also sorts the tools listed for each process, where the template kept the order of each `versions.yml`. Migrated pipelines will see a one-time change in the versions file and in nf-test snapshots.

Since 0.8.0, versions read from a legacy `versions.yml` keep their text: `1.20` stays `1.20` instead of becoming `1.2` (nf-core/tools#4500). Those values render unquoted, as before.
:::

### MultiQC parameter summary

Before:

```nextflow
def paramsSummaryMultiqc(summary_params) {
    // builds the MultiQC YAML from the grouped parameter map
}
```

After, `paramsSummaryMultiqc(Map summaryParams)`:

```nextflow
def summary_params = paramsSummaryMap(workflow, parameters_schema: 'nextflow_schema.json')
def summary_yaml = paramsSummaryMultiqc(summary_params)
```

`paramsSummaryMap` comes from nf-schema and stays. The only difference is cosmetic: the plugin closes the `N/A` span correctly.

### Methods description

Before, a local function that fills `assets/methods_description_template.yml`:

```nextflow
def methodsDescriptionText(mqc_methods_yaml) {
    // reads the template and fills it from workflow metadata
}
```

After, `methodsDescriptionText(Object mqcMethodsYaml, Map collectedCitations = [:], Map meta = [:])`:

```nextflow
def methods_text = methodsDescriptionText(file("${projectDir}/assets/methods_description_template.yml"), [:], [tool_citations: '', tool_bibliography: ''])
```

The plugin defaults `tool_citations` to `No tools used in the workflow.` and `tool_bibliography` to `No bibliography entries found.`, where the template defaults both to an empty string. Pass the `meta` override above to keep the template output. If your pipeline filled in its own `toolCitationText()` and `toolBibliographyText()`, pass those instead of the empty strings, or the methods description loses its tools and references:

```nextflow
include { toolCitationText; toolBibliographyText } from '../subworkflows/local/utils_nfcore_<pipeline>_pipeline'

def methods_text = methodsDescriptionText(file("${projectDir}/assets/methods_description_template.yml"), [:], [tool_citations: toolCitationText().replaceAll(', \\.', '.').replaceAll('\\. \\.', '.').replaceAll(', \\.', '.'), tool_bibliography: toolBibliographyText()])
```

The template file itself stays in the pipeline, and may be on a remote file system.

### Completion handlers

Before:

```nextflow
completionEmail(summary_params, email, email_on_fail, plaintext_email, outdir, monochrome_logs, multiqc_report.toList())
completionSummary(monochrome_logs)
```

After, the same calls with the plugin signatures `completionEmail(Map summaryParams, String email, String emailOnFail, Object plaintextEmail, String outdir, Object monochromeLogs, List multiqcReports)` and `completionSummary(Object monochromeLogs)`. The flag arguments accept a Boolean or the text `true` or `false` (any case), so values set on the command line work. Any other value logs a warning and uses the default. Nothing is renamed.

In `PIPELINE_COMPLETION`, keep the template's `take:` inputs and use them in the handler. Inside `workflow.onComplete { }`, `params` is null:

```nextflow
workflow.onComplete {
    if (email || email_on_fail) {
        completionEmail(summary_params, email, email_on_fail, plaintext_email, outdir, monochrome_logs, multiqc_reports)
    }
    completionSummary(monochrome_logs)
}
```

`imNotification(Map summaryParams, String hookUrl)` is not used by the template, so there is nothing to migrate.

:::warning{title="Behavior differences"}

- **`plaintext_email` is honored.** The template built an exception and never threw it, so it always sent HTML. The plugin sends plain text when asked.
- **Mail is suppressed on Seqera Platform launches** (non-empty `TOWER_WORKFLOW_ID`), unless `params.force_completion_email = true`. Reports are still written.
- Delivery goes through Nextflow's `sendMail()` with a 30-second limit, configured by the `mail` scope (SMTP or SES) as for `nextflow run -N`. A delivery failure is a warning, not a failure.
- **No mail program is no longer fatal.** On a machine with neither `sendmail` nor `mail`, the template's handler failed (`Failed to invoke workflow.onComplete`) and wrote no pipeline report. The plugin warns and still writes `pipeline_report.html` and `.txt`.
- The plugin renders the pipeline's own `assets/email_template.txt` and `assets/email_template.html`, with the same variables as the template. Without them it falls back to placeholder content.
:::

:::note{title="Keep your email templates"}
In 1.0 the email templates stay in the pipeline (nf-core/nf-core-utils#118). Keep `assets/email_template.html` and `assets/email_template.txt`, and edit them there to change the email. The plugin does not bundle default templates in 1.0. Bundled defaults may follow in a later minor release, with the pipeline's files still taking precedence, so nothing you keep now has to change.
:::

### Genome attributes and references

Before:

```nextflow
def getGenomeAttribute(attribute) {
    if (params.genomes && params.genome && params.genomes.containsKey(params.genome)) {
        if (params.genomes[params.genome].containsKey(attribute)) {
            return params.genomes[params.genome][attribute]
        }
    }
    return null
}
```

After, `getGenomeAttribute(String attribute)`:

```nextflow
params.fasta = getGenomeAttribute('fasta')
```

The plugin reads `params` from the session config and needs `genome` to be a string.

For reference datasheets, `getReferences(Map args)` and `getReferenceNames(Map args)` (both beta) and `getReferencePath(Map args)` have no template equivalent. `getReferenceMetadata()` and `getReferenceAttribute()` are deprecated in favour of `getReferences()`. See [ReferencesExtension](../ReferencesExtension.md).

### Genome check and log colours

- Replace the local `genomeExistsError()` with the plugin's `genomeExistsError(params.genome)`. It takes the genome key, reads `params.genomes` from the session and throws an `AbortOperationException` with the template's message when the key is missing. A null or `'null'` genome, or an empty `genomes` map, passes. It is **beta**: its arguments may change in a minor release, and its first call in a run logs a warning. The template calls it at every start, so every run of a migrated pipeline logs that warning ([ADR-0003](https://github.com/nf-core/nf-core-utils/blob/main/docs/adr/0003-beta-functions.md)). Keep the local copy if you need a fixed signature.
- Replace the local `logColours(params.monochrome_logs)` with the same call imported from the plugin. `logColours(Object monochromeLogs = true)` returns the template's map of colour names to escape codes, all empty when `monochromeLogs` is true. Like the completion flags, it takes a Boolean or the text `true` or `false`.

`sectionLogs`, `workflowSummaryMQC` and `getSingleReport` stay internal. Keep local copies if you use them.

### Citations

The template's `toolCitationText()` and `toolBibliographyText()` are hard-coded prose stubs and stay pipeline-owned. To generate citations from module `meta.yml` files, use the opt-in functions `toolCitationText(Map collectedCitations)`, `autoToolCitationText(List topicCitations = [])`, `citationsOnTheFly(List topicVersions, List metaFilePaths, List<String> extraTools = [])` and `citationOutputs(Map citations, List<String> formats = ['html'], Object mqcMethodsYaml = null)`. `toolCitationText()` returns HTML, so write citation files as `.html`.

## What stays pipeline-owned

The plugin does not replace these:

- **nf-schema:** `validateParameters`, `paramsHelp`, `paramsSummaryLog`, `paramsSummaryMap` and `samplesheetToList`, now called directly from `plugin/nf-schema` (see above).
- **Samplesheet checks:** `validateInputSamplesheet` and the endedness check.
- **Startup control flow:** the `--version` early exit, the help exit, the profile-conditional conda check and the ordering of initialisation.
- **Completion wiring:** the `email || email_on_fail` guard, the `onError` log and handler registration.
- **Channel collection:** the topic branch, `collectFile` name and `storeDir` for the versions file, and the MultiQC wiring.
- **Pipeline-specific content:** `assets/methods_description_template.yml`, `assets/email_template.html` and `assets/email_template.txt`, the pipeline logo, `conf/igenomes*.config` and the citation prose for your tools.

## Removing the copied code

Once your pipeline calls the plugin, delete the local copies, the `utils_nextflow_pipeline`, `utils_nfcore_pipeline` and `utils_nfschema_plugin` subworkflows and their `modules.json` entries, and `assets/sendmail_template.txt`. Keep `assets/email_template.html` and `assets/email_template.txt`. Check `nf-core pipelines lint` afterwards. Until nf-core/tools includes nf-core/tools#3870, lint still expects `assets/sendmail_template.txt`: list it under `lint: files_exist:` and `lint: files_unchanged:` in `.nf-core.yml`.

## Verified runs

:::warning{title="TODO: run against a 1.0 candidate"}
Partly done. The template generated at nf-core/tools `9ae33b4` and nf-core/demo `master` were migrated with this guide and run before and after with `-profile test,conda` on Nextflow 25.10.4 and 26.10.7, with the plugin built from `main` at `af8031e` ([review on #145](https://github.com/nf-core/nf-core-utils/pull/145#pullrequestreview-6224855707)). Output files, the versions file, the MultiQC workflow summary, `--version`, the positional-argument warning and the unknown-genome message were the same before and after. The differences found are described in this guide. These runs used a build of `main`, not an installed 1.0 candidate (nf-core/nf-core-utils#119). It is also not yet confirmed that the plugin registry accepts pre-release versions such as `1.0.0-rc.1`. Candidate evidence will come from the generated template, nf-core/rnaseq and nf-core/createpanelrefs, and verified run evidence (candidate commit, Nextflow version, observable outputs) will replace this note.
:::

## Going back

To return to the template helpers, revert the migration commit so the local copies and subworkflows return, and remove the plugin from `nextflow.config` or pin the release you had.

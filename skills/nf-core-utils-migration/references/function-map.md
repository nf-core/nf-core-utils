# Function map: vendored helpers to plugin calls

The call-by-call map is the migration guide, [Migrating from the template utilities](https://github.com/nf-core/nf-core-utils/blob/main/docs/migrations/template-utilities.md). Read it before replacing anything: for each template helper and utils subworkflow it gives the template code, the plugin or nf-schema call, and how the behaviour differs. Fetch it with:

```bash
gh api repos/nf-core/nf-core-utils/contents/docs/migrations/template-utilities.md -H 'Accept: application/vnd.github.raw'
```

The guide targets nf-core-utils 1.0. For an older pin, read the signatures from the plugin you pin (SKILL.md step 2) before using a call from it.

This file keeps only what the guide does not cover: wiring that stays in the pipeline, and helpers copied from pipelines other than the template.

## UTILS_NEXTFLOW_PIPELINE wiring

The guide lists the `--version` exit and the conda check as pipeline-owned control flow. Inlined, the subworkflow becomes:

```groovy
// before
UTILS_NEXTFLOW_PIPELINE(
    version,
    true,
    outdir,
    workflow.profile.tokenize(',').intersect(['conda', 'mamba']).size() >= 1,
)

// after
if (version) {
    log.info("${workflow.manifest.name} ${getWorkflowVersion()}")
    System.exit(0)
}
if (outdir) {
    dumpParametersToJSON(outdir, params)
}
if (workflow.profile.tokenize(',').intersect(['conda', 'mamba']).size() >= 1) {
    checkCondaChannels()
}
```

## nf-schema overloads

nf-schema 2.x has `paramsSummaryLog(Map, WorkflowMetadata)` and `paramsSummaryLog(WorkflowMetadata)`, and the same for `paramsSummaryMap`. nf-schema 3.x drops the `WorkflowMetadata` argument (`paramsSummaryLog(Map)`, `paramsSummaryLog()`). Match the calls in the guide to the nf-schema version you pin.

## Helpers from other pipelines

| Local helper                                                          | Plugin call                                                                                                                                                                                    |
| --------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Reference resolution copied from sarek, bamtofastq or createpanelrefs | `getReferences(schema: schema, rows: rows, params: params)`, beta: pass `params` whole; `rows` is the `samplesheetToList()` output of a references datasheet, or null to read `params.genomes` |
| `processVersionsFromFile` (rnavar#233 era)                            | `collectVersions(...)`, as for `softwareVersionsToYAML` in the guide                                                                                                                           |

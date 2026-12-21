#!/usr/bin/env nextflow

/*
 * E2E validation of the nf-core template wiring for software versions:
 * collect the versions topic, collectVersions(), then collectFile() the report.
 */

include { collectVersions } from 'plugin/nf-core-utils'

workflow {

    PIPELINE()

    channel.topic('versions')
        .toList()
        .map { versions -> collectVersions(versions) }
        .collectFile(name: 'nf_core_test_software_mqc_versions.yml', storeDir: "${params.outdir}/pipeline_info", sort: true, newLine: true)
}

// A named workflow, so task.process is a full name such as PIPELINE:LEGACY_TOOL
workflow PIPELINE {
    FASTQC_LIKE(channel.of('sample'))
    LEGACY_TOOL('sample')
}

process FASTQC_LIKE {
    input:
    val sample

    output:
    tuple val(task.process), val('fastqc'), eval("printf '%s' '0.12.1'"), topic: versions
    tuple val(task.process), val('samtools'), eval("printf '%s' '1.17'"), topic: versions

    script:
    """
    true
    """
}

process LEGACY_TOOL {
    input:
    val sample

    output:
    path 'versions.yml', topic: versions

    script:
    """
    cat > versions.yml <<END_VERSIONS
    "${task.process}":
        legacy: 1.20
    END_VERSIONS
    """
}

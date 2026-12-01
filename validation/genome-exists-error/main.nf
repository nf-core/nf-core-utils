include { genomeExistsError } from 'plugin/nf-core-utils'

workflow {
    genomeExistsError(params.genome)
    println("genomeExistsError OK")
}

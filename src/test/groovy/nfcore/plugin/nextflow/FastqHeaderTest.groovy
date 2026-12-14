package nfcore.plugin.nextflow

import spock.lang.Issue
import spock.lang.Narrative
import spock.lang.Specification
import spock.lang.TempDir
import spock.lang.Title

import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.GZIPOutputStream

@Title("FastqHeader reads the Illumina fields of a FASTQ file's first read header")
@Narrative("""
Pipelines such as sarek, rnadnavar and demultiplex build read groups from the
flowcell, lane and index of the first read. Each kept its own copy of the header
parsing; a file it cannot read must give nulls and a warning, never stop the run.
""")
@Issue("https://github.com/nf-core/nf-core-utils/issues/32")
class FastqHeaderTest extends Specification {

    static final String CASAVA = '@A00123:8:HFWCNDSXX:1:1101:1000:1000 1:N:0:ACGT+TTGA'

    @TempDir
    Path tempDir

    def "parse reads #layout"() {
        expect:
        FastqHeader.parse(header) == [instrument: instrument, run: run, flowcell: flowcell, lane: lane, index: index]

        where:
        layout                         | header                                              || instrument      | run  | flowcell    | lane | index
        'CASAVA 1.8+ with dual index'  | CASAVA                                              || 'A00123'        | '8'  | 'HFWCNDSXX' | '1'  | 'ACGT+TTGA'
        'CASAVA 1.8+ with one index'   | '@M00001:12:000000000-A1B2C:1:1101:15589:1331 1:N:0:GATTACA' || 'M00001' | '12' | '000000000-A1B2C' | '1' | 'GATTACA'
        'a sample number, no barcode'  | '@A00123:8:HFWCNDSXX:2:1101:1000:1000 1:N:0:1'      || 'A00123'        | '8'  | 'HFWCNDSXX' | '2'  | null
        'no description'               | '@A00123:8:HFWCNDSXX:3:1101:1000:1000'              || 'A00123'        | '8'  | 'HFWCNDSXX' | '3'  | null
        'the older five fields'        | '@HWUSI-EAS100R:6:73:941:1973#ACGT/1'               || 'HWUSI-EAS100R' | null | null        | '6'  | 'ACGT'
        'five fields, no barcode'      | '@HWUSI-EAS100R:6:73:941:1973#0/1'                  || 'HWUSI-EAS100R' | null | null        | '6'  | null
    }

    def "parse gives null for a header with neither Illumina layout"() {
        expect:
        FastqHeader.parse(header) == null

        where:
        header << ['@SRR001666.1 071112_SLXA-EAS1_s_7:5:1:817:345 length=36', '>chr1', '', null]
    }

    def "read takes the first header of a #compression file"() {
        given:
        def fastq = tempDir.resolve(name)
        def content = "${CASAVA}\nACGT\n+\nFFFF\n".bytes
        Files.write(fastq, gzip ? gzipped(content) : content)

        expect:
        FastqHeader.read(fastq).flowcell == 'HFWCNDSXX'

        where:
        compression              | name               | gzip
        'gzipped'                | 'reads.fastq.gz'   | true
        'plain'                  | 'reads.fastq'      | false
        'gzipped, oddly named'   | 'reads.fastq'      | true
    }

    def "read gives every field as null for #problem"() {
        expect:
        FastqHeader.read(path(tempDir)) == [instrument: null, run: null, flowcell: null, lane: null, index: null]

        where:
        problem                    | path
        'a missing file'           | { Path dir -> dir.resolve('missing.fastq.gz') }
        'no path'                  | { Path dir -> null }
        'an empty file'            | { Path dir -> Files.createFile(dir.resolve('empty.fastq')) }
        'a FASTA file'             | { Path dir -> Files.writeString(dir.resolve('ref.fa'), '>chr1\nACGT\n') }
        'a header with no fields'  | { Path dir -> Files.writeString(dir.resolve('sra.fastq'), '@SRR001666.1 length=36\nACGT\n+\nFFFF\n') }
    }

    private static byte[] gzipped(byte[] content) {
        def bytes = new ByteArrayOutputStream()
        new GZIPOutputStream(bytes).withStream { it.write(content) }
        return bytes.toByteArray()
    }
}

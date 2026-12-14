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
parsing; a file it cannot read must give an empty map and a warning, never stop the run.
""")
@Issue("https://github.com/nf-core/nf-core-utils/issues/32")
class FastqHeaderTest extends Specification {

    static final String CASAVA = '@A00123:8:HFWCNDSXX:1:1101:1000:1000 1:N:0:ACGT+TTGA'

    @TempDir
    Path tempDir

    def "parse reads #layout"() {
        expect:
        FastqHeader.parse(header) == [instrument: instrument, run: run, flowcell: flowcell, lane: lane, read: read, index: index, umi: umi].findAll { it.value != null }

        where:
        layout                         | header                                                         || instrument      | run  | flowcell          | lane | read | index       | umi
        'CASAVA 1.8+ with dual index'  | CASAVA                                                         || 'A00123'        | '8'  | 'HFWCNDSXX'       | '1'  | '1'  | 'ACGT+TTGA' | null
        'CASAVA 1.8+ with one index'   | '@M00001:12:000000000-A1B2C:1:1101:15589:1331 2:N:0:GATTACA'   || 'M00001'        | '12' | '000000000-A1B2C' | '1'  | '2'  | 'GATTACA'   | null
        'a UMI after the position'     | '@A00123:8:HFWCNDSXX:1:1101:1000:1000:ACGTACGT 1:N:0:ACGT'     || 'A00123'        | '8'  | 'HFWCNDSXX'       | '1'  | '1'  | 'ACGT'      | 'ACGTACGT'
        'a dual UMI'                   | '@A00123:8:HFWCNDSXX:1:1101:1000:1000:ACGT+TTGA 2:N:0:ACGT'    || 'A00123'        | '8'  | 'HFWCNDSXX'       | '1'  | '2'  | 'ACGT'      | 'ACGT+TTGA'
        'a sample number, no barcode'  | '@A00123:8:HFWCNDSXX:2:1101:1000:1000 1:N:0:1'                 || 'A00123'        | '8'  | 'HFWCNDSXX'       | '2'  | '1'  | null        | null
        'no description'               | '@A00123:8:HFWCNDSXX:3:1101:1000:1000'                         || 'A00123'        | '8'  | 'HFWCNDSXX'       | '3'  | null | null        | null
        'the older five fields'        | '@HWUSI-EAS100R:6:73:941:1973#ACGT/1'                          || 'HWUSI-EAS100R' | null | null              | '6'  | '1'  | 'ACGT'      | null
        'five fields, no barcode'      | '@HWUSI-EAS100R:6:73:941:1973#0/2'                             || 'HWUSI-EAS100R' | null | null              | '6'  | '2'  | null        | null
        'five fields, no read number'  | '@HWUSI-EAS100R:6:73:941:1973#ACGT'                            || 'HWUSI-EAS100R' | null | null              | '6'  | null | 'ACGT'      | null
        'Element AVITI'                | '@AV240001_AVITI:run1:2345678901:2:10102:0123:0456:ACGT+TTGA 1:N:0:ACGTACGT+GGTTCCAA' || 'AV240001_AVITI' | 'run1' | '2345678901' | '2' | '1' | 'ACGTACGT+GGTTCCAA' | 'ACGT+TTGA'
    }

    def "parse gives null for a header with neither Illumina layout"() {
        expect:
        FastqHeader.parse(header) == null

        where:
        header << [
            '@SRR001666.1 071112_SLXA-EAS1_s_7:5:1:817:345 length=36',
            '@AV240001_AVITI:run1:2345678901:A1:1:0123:0456:42:1:1:7 1:N:0:1', // Element cell screening
            '>chr1',
            '',
            null,
        ]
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

    def "read gives an empty map for #problem"() {
        expect:
        FastqHeader.read(path(tempDir)) == [:]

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

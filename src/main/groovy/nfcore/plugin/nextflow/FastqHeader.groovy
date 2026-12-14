/*
 * Copyright 2026, nf-core
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package nfcore.plugin.nextflow

import groovy.transform.CompileStatic
import groovy.util.logging.Slf4j

import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.GZIPInputStream

/**
 * The Illumina fields of a FASTQ file's first read header, for read groups.
 *
 * <pre>
 * CASAVA 1.8+: @instrument:run:flowcell:lane:tile:x:y[:umi] read:filtered:control:index
 * Older:       @instrument:lane:tile:x:y#index/read
 * </pre>
 */
@Slf4j(category = 'nextflow.nfcore.FastqHeader')
@CompileStatic
class FastqHeader {

    private static final List<String> FIELDS = ['instrument', 'run', 'flowcell', 'lane', 'read', 'index', 'umi']
    // A sample number such as 1 takes the index's place when the run had no barcodes
    private static final String BARCODE = /[ACGTN]+(\+[ACGTN]+)?/

    /**
     * Read the header fields of a gzipped or plain FASTQ file.
     *
     * @return Every key of FIELDS; null for a field the header lacks, and for all of them,
     *         with a warning, when the file cannot be read or has no Illumina header
     */
    static Map<String, String> read(Path path) {
        def line = firstLine(path)
        def fields = parse(line)
        if (fields == null && line != null) {
            log.warn("FASTQ file ${path}: no Illumina read header on its first line, ${line.take(80)}")
        }
        return fields ?: empty()
    }

    /**
     * Split a read header into its Illumina fields.
     *
     * @return The fields, or null when the header has neither Illumina layout
     */
    static Map<String, String> parse(String header) {
        if (!header?.startsWith('@')) return null
        def parts = header.substring(1).trim().split(/\s+/, 2)
        def id = parts[0].split(':')
        if (id.size() >= 7) {
            def description = parts.size() > 1 ? parts[1].split(':') : new String[0]
            def read = description.size() >= 1 ? description[0] : null
            def index = description.size() >= 4 ? description[3] : null
            return fields(id[0], id[1], id[2], id[3], read, index, id.size() >= 8 ? id[7] : null)
        }
        if (id.size() == 5) {
            def index = id[4] =~ /#([^\/]+)/
            def read = id[4] =~ /\/(\d+)$/
            return fields(id[0], null, null, id[1], read.find() ? read.group(1) : null, index.find() ? index.group(1) : null, null)
        }
        return null
    }

    private static Map<String, String> fields(String instrument, String run, String flowcell, String lane, String read, String index, String umi) {
        return [
            instrument: instrument,
            run       : run,
            flowcell  : flowcell,
            lane      : lane,
            read      : read != null && read ==~ /\d+/ ? read : null,
            index     : index != null && index ==~ BARCODE ? index : null,
            umi       : umi != null && umi ==~ BARCODE ? umi : null,
        ] as Map<String, String>
    }

    private static Map<String, String> empty() {
        return FIELDS.collectEntries { [(it): null] } as Map<String, String>
    }

    /** The first line, empty for an empty file, or null with a warning when the file cannot be read */
    private static String firstLine(Path path) {
        if (path == null) {
            log.warn("FASTQ file: no path given")
            return null
        }
        try {
            return new BufferedInputStream(Files.newInputStream(path)).withCloseable { BufferedInputStream input ->
                // gzip and bgzip files start with these two bytes, whatever their name
                input.mark(2)
                def gzipped = input.read() == 0x1f && input.read() == 0x8b
                input.reset()
                def stream = gzipped ? new GZIPInputStream(input) : input
                new BufferedReader(new InputStreamReader(stream, 'ASCII')).readLine() ?: ''
            }
        } catch (IOException e) {
            log.warn("FASTQ file ${path}: cannot be read, ${e.message}")
            return null
        }
    }
}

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
import java.util.regex.Pattern
import java.util.zip.GZIPInputStream

/**
 * The Illumina fields of a FASTQ file's first read header, for read groups.
 */
@Slf4j(category = 'nextflow.nfcore.FastqHeader')
@CompileStatic
class FastqHeader {

    // A sample number such as 1 takes the index's place when the run had no barcodes
    private static final String BARCODE = /[ACGTN]+(?:\+[ACGTN]+)?/

    // Each layout: a pattern for the whole header, and the field each of its groups holds.
    // A header with more fields, such as Element's 11-field cell-screening one, matches neither.
    private static final Map<Pattern, List<String>> LAYOUTS = [
        // CASAVA 1.8+ and Element: @instrument:run:flowcell:lane:tile:x:y[:umi] read:filtered:control:index
        (~/@([^:\s]+):([^:\s]+):([^:\s]+):([^:\s]+):[^:\s]+:[^:\s]+:[^:\s]+(?::(?:($BARCODE)|[^:\s]*))?(?:\s+(\d+):[^:\s]*:[^:\s]*:(?:($BARCODE)|\S*))?(?:\s.*)?/):
            ['instrument', 'run', 'flowcell', 'lane', 'umi', 'read', 'index'],
        // Older: @instrument:lane:tile:x:y#index/read
        (~/@([^:\s]+):([^:\s]+):[^:\s]+:[^:\s]+:[^:#\/\s]+(?:#(?:($BARCODE)|[^\/\s]*))?(?:\/(\d+))?(?:\s.*)?/):
            ['instrument', 'lane', 'index', 'read'],
    ]

    /**
     * Read the header fields of a gzipped or plain FASTQ file.
     *
     * @return The fields the header holds; an empty map, with a warning, when the file
     *         cannot be read or has no Illumina header
     */
    static Map<String, String> read(Path path) {
        if (path == null) {
            log.warn("FASTQ file: no path given")
            return [:]
        }
        String line
        try {
            line = firstLine(path)
        } catch (IOException e) {
            log.warn("FASTQ file ${path}: cannot be read, ${e.message}")
            return [:]
        }
        def fields = parse(line)
        if (!fields) {
            log.warn("FASTQ file ${path}: no Illumina read header on its first line, ${line.take(80)}")
        }
        return fields
    }

    /**
     * Split a read header into its Illumina fields.
     *
     * @return The fields the header holds, or an empty map when it has neither Illumina layout
     */
    static Map<String, String> parse(String header) {
        for (layout in LAYOUTS) {
            def m = layout.key.matcher(header ?: '')
            if (m.matches()) {
                def names = layout.value
                return (0..<names.size()).findAll { int i -> m.group(i + 1) != null }
                    .collectEntries { int i -> [(names[i]): m.group(i + 1)] } as Map<String, String>
            }
        }
        return [:]
    }

    /** The first line, or an empty string for an empty file */
    private static String firstLine(Path path) throws IOException {
        return new BufferedInputStream(Files.newInputStream(path)).withCloseable { BufferedInputStream input ->
            // gzip and bgzip files start with these two bytes, whatever their name
            input.mark(2)
            def gzipped = input.read() == 0x1f && input.read() == 0x8b
            input.reset()
            def stream = gzipped ? new GZIPInputStream(input) : input
            new BufferedReader(new InputStreamReader(stream, 'ASCII')).readLine() ?: ''
        }
    }
}

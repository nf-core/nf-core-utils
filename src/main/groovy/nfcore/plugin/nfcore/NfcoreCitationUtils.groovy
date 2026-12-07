/*
 * Copyright 2025, nf-core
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

package nfcore.plugin.nfcore

import groovy.util.logging.Slf4j
import nextflow.Session
import nextflow.script.types.Record
import nfcore.plugin.nextflow.NextflowPipelineUtils
import java.nio.file.Files
import java.nio.file.FileSystems
import java.nio.file.Path
import org.yaml.snakeyaml.Yaml

/**
 * Utility functions for nf-core citations
 * Supports both legacy meta.yml files and new topic channel approach
 */
@Slf4j(category = 'nextflow.nfcore.NfcoreCitationUtils')
class NfcoreCitationUtils {

    private static final List<String> CITATION_FORMATS = ['html', 'bibtex', 'csl_json']

    /**
     * Generate citation for a tool from meta.yml at the module level
     * @param metaFilePath Path to the meta.yml file (String, File or Path)
     * @return Map containing tool citations for the module
     */
    static Map generateModuleToolCitation(Object metaFilePath) {
        // Read through the Path: new File() loses the file system of a remote path
        Path file = metaFilePath instanceof File ? metaFilePath.toPath() : NextflowPipelineUtils.toPath(metaFilePath)
        if (file == null || !Files.exists(file)) {
            // A remote path's toString() drops its scheme and host; its URI keeps them
            def location = file?.fileSystem == FileSystems.default ? file.toAbsolutePath() : file?.toUri()
            throw new IllegalArgumentException("meta.yml file not found at: ${location}")
        }
        def yaml = new Yaml()
        Map meta
        file.withInputStream { is ->
            meta = yaml.load(is)
        }
        def tools = meta?.tools ?: []
        def moduleCitations = [:]

        tools.each { toolEntry ->
            toolEntry.each { toolName, toolInfo ->
                moduleCitations[toolName] = NfcoreCitationFormats.citationEntry(toolName as String, toolInfo instanceof Map ? toolInfo as Map : [:])
            }
        }

        return moduleCitations
    }

    /**
     * Generate methods description for MultiQC using collected citations
     * @param collectedCitations Map containing all tool citations from modules
     * @return Formatted citation string for tools used in the workflow; HTML when built from short citations
     */
    static String toolCitationText(Map collectedCitations) {
        if (collectedCitations.isEmpty()) {
            return "No tools used in the workflow."
        }

        def toolCitations = collectedCitations.values().collect { it.citation }
        return "Tools used in the workflow included: " + toolCitations.join(', ') + "."
    }

    /**
     * Generate bibliography text from collected citations
     * @param collectedCitations Map containing all tool citations from modules
     * @return Formatted bibliography HTML for tools used in the workflow
     */
    static String toolBibliographyText(Map collectedCitations) {
        if (collectedCitations.isEmpty()) {
            return "No bibliography entries found."
        }

        def bibEntries = collectedCitations.values()
                .findAll { it.bibliography }
                .collect { it.bibliography }
                .unique()  // tools sharing one publication render its entry once

        return bibEntries.join(" ")
    }

    /**
     * Process citations from topic channel format
     * Handles the new eval syntax: [module, tool, citation_data]
     *
     * @param topicData List containing [module, tool, citation_data] tuples
     * @return Map of tool citations
     */
    static Map processCitationsFromTopic(List<List> topicData) {
        def citations = [:]
        topicData.each { tuple ->
            if (tuple.size() >= 3) {
                def module = tuple[0]
                def tool = tuple[1]
                def citationData = tuple[2]

                // Convert citation data to standard format
                if (citationData instanceof Map) {
                    citations[tool] = NfcoreCitationFormats.citationEntry(tool as String, citationData as Map)
                } else {
                    // Handle simple string citations
                    citations[tool] = [
                        citation: citationData.toString(),
                        bibliography: "<li>${citationData}</li>"
                    ]
                }
            }
        }
        return citations
    }

    /**
     * Process citations from citations_file topic (legacy meta.yml files)
     * Handles the old meta.yml file path output style
     *
     * @param citationFileData List containing file paths to meta.yml files
     * @return Map of tool citations
     */
    static Map processCitationsFromFile(List<String> citationFileData) {
        def allCitations = [:]
        citationFileData.each { filePath ->
            try {
                def citations = generateModuleToolCitation(filePath)
                allCitations.putAll(citations)
            } catch (Exception e) {
                log.warn("Could not process citation file ${filePath}: ${e.message}")
            }
        }
        return allCitations
    }

    /**
     * Process mixed citation sources (topic channels and file-based)
     * Combines data from both 'citations' and 'citations_file' topics
     *
     * @param topicCitations List of [module, tool, citation_data] from 'citations' topic
     * @param citationFiles List of file paths from 'citations_file' topic
     * @return Combined map of all citations
     */
    static Map processMixedCitationSources(List<List> topicCitations, List<String> citationFiles) {
        def combinedCitations = [:]

        // Process new topic format
        if (topicCitations) {
            def topicCitationMap = processCitationsFromTopic(topicCitations)
            combinedCitations.putAll(topicCitationMap)
        }

        // Process legacy file format
        if (citationFiles) {
            def fileCitationMap = processCitationsFromFile(citationFiles)
            combinedCitations.putAll(fileCitationMap)
        }

        return combinedCitations
    }

    /**
     * Convert legacy meta.yml data to new topic channel format
     * Transforms meta.yml tools data to [module, tool, citation_data] tuples
     *
     * @param metaFilePath Path to meta.yml file
     * @param moduleName Name of the module (defaults to filename)
     * @return List of [module, tool, citation_data] tuples
     */
    static List<List> convertMetaYamlToTopicFormat(String metaFilePath, String moduleName = null) {
        try {
            Path file = NextflowPipelineUtils.toPath(metaFilePath)
            if (file == null || !Files.exists(file)) {
                return []
            }

            if (!moduleName) {
                moduleName = file.parent?.fileName?.toString() ?: 'unknown'
            }

            def yaml = new Yaml()
            Map meta
            file.withInputStream { is ->
                meta = yaml.load(is)
            }

            def result = []
            def tools = meta?.tools ?: []

            tools.each { toolEntry ->
                toolEntry.each { toolName, toolInfo ->
                    result.add([moduleName, toolName, toolInfo])
                }
            }

            return result
        } catch (Exception e) {
            log.warn("Could not convert meta.yml to topic format: ${e.message}")
            return []
        }
    }

    /**
     * Generate methods description text using collected citations
     * @param mqc_methods_yaml MultiQC methods YAML file, local or remote
     * @param collectedCitations Map containing all tool citations from modules (optional)
     * @param meta Additional metadata (optional); copied, not modified
     * @return Formatted methods description HTML
     */
    static String methodsDescriptionText(Path mqc_methods_yaml, Map collectedCitations = [:], Map meta = [:]) {
        // Convert to a named map so can be used as with familiar NXF ${workflow} variable syntax in the MultiQC YML file
        meta = meta ? new LinkedHashMap(meta) : [:]
        def session = (Session) nextflow.Nextflow.session
        if (!meta.containsKey("workflow")) {
            meta.workflow = session.getWorkflowMetadata()?.toMap() ?: [:]
        }
        if (!meta.containsKey("manifest_map")) {
            meta["manifest_map"] = session.getManifest()?.toMap() ?: [:]
        }
        // Pipeline DOI
        if (meta.manifest_map?.doi) {
            def temp_doi_ref = ""
            def manifest_doi = meta.manifest_map.doi.tokenize(",")
            manifest_doi.each { doi_ref ->
                temp_doi_ref += "(doi: <a href='https://doi.org/${doi_ref.replace('https://doi.org/', '').replace(' ', '')}'>${doi_ref.replace('https://doi.org/', '').replace(' ', '')}</a>), "
            }
            meta["doi_text"] = temp_doi_ref[0..-3]
        } else {
            meta["doi_text"] = ""
        }
        meta["nodoi_text"] = meta.manifest_map?.doi ? "" : "<li>If available, make sure to update the text to include the Zenodo DOI of version of the pipeline used. </li>"
        // Generate tool citations and bibliography if not already provided
        if (!meta.containsKey("tool_citations")) {
            meta["tool_citations"] = toolCitationText(collectedCitations)
        }
        if (!meta.containsKey("tool_bibliography")) {
            meta["tool_bibliography"] = toolBibliographyText(collectedCitations)
        }
        def engine = new groovy.text.SimpleTemplateEngine()
        def description_html = engine.createTemplate(mqc_methods_yaml.text).make(meta)
        return description_html.toString()
    }

    /**
     * Extract citation from meta.yml file for topic channel emission
     * Used by processes to emit citation data at runtime
     *
     * @param metaYmlPath Path to the module's meta.yml file (String or Path, typically "${moduleDir}/meta.yml")
     * @return List in topic channel format [module_name, tool_name, citation_data] or empty list if error
     */
    static List getCitation(Object metaYmlPath) {
        try {
            Path metaFile = NextflowPipelineUtils.toPath(metaYmlPath)
            if (metaFile == null || !Files.exists(metaFile)) {
                log.warn("meta.yml not found at ${metaYmlPath}")
                return []
            }

            // Extract module name from path (e.g., "modules/nf-core/fastqc/meta.yml" -> "FASTQC")
            def moduleName = extractModuleNameFromPath(metaFile.toString())

            // Parse meta.yml and extract tools
            def yaml = new Yaml()
            Map meta
            metaFile.withInputStream { is ->
                meta = yaml.load(is)
            }

            def tools = meta?.tools ?: []
            def citations = []

            // Convert each tool to topic channel format
            tools.each { toolEntry ->
                toolEntry.each { toolName, toolInfo ->
                    if (toolInfo instanceof Map) {
                        citations << [moduleName, toolName, toolInfo]
                    }
                }
            }

            return citations

        } catch (Exception e) {
            log.warn("Failed to extract citation from ${metaYmlPath}: ${e.message}")
            return []
        }
    }

    /**
     * Flatten nested topic citation structures into a list of [module, tool, data] tuples
     * Handles both direct tuples and nested lists of tuples from topic channel collection
     *
     * @param topicCitations Raw citation data from topic channel
     * @return Flattened list of [module, tool, data] tuples
     */
    private static List<List> flattenTopicCitations(List topicCitations) {
        def allCitations = []
        topicCitations.each { item ->
            if (item instanceof List) {
                if (item.size() == 3) {
                    // This is already a [module, tool, data] tuple
                    allCitations.add(item)
                } else {
                    // This might be a list of tuples, flatten it
                    item.each { subItem ->
                        if (subItem instanceof List && subItem.size() == 3) {
                            allCitations.add(subItem)
                        }
                    }
                }
            }
        }
        return allCitations
    }

    /**
     * Extract module name from meta.yml file path
     * Handles various path patterns commonly used in nf-core
     *
     * @param metaYmlPath Path to meta.yml file
     * @return Module name in uppercase format
     */
    private static String extractModuleNameFromPath(String metaYmlPath) {
        try {
            def pathParts = metaYmlPath.split('/')
            def metaIndex = pathParts.findLastIndexOf { it == 'meta.yml' }

            if (metaIndex > 0) {
                // Extract module name from parent directory
                def moduleName = pathParts[metaIndex - 1]
                return moduleName.toUpperCase()
            }

            // Fallback: extract from current directory or default
            def currentDir = new File('.').getAbsolutePath()
            def dirName = new File(currentDir).name
            return dirName.toUpperCase()

        } catch (Exception e) {
            return "UNKNOWN_MODULE"
        }
    }

    /**
     * Automatically collect citations from the 'citation' topic channel and generate citation text
     * This function works with the topic channel pattern where processes emit citations
     *
     * @param topicCitations List of citation data from topic channel (typically collected via channel.topic('citation').collect())
     * @return Formatted citation text ready for use in reports
     */
    static String autoToolCitationText(List topicCitations = []) {
        if (!topicCitations || topicCitations.isEmpty()) {
            return "No tools used in the workflow."
        }

        def allCitations = flattenTopicCitations(topicCitations)
        def processedCitations = processCitationsFromTopic(allCitations)
        return toolCitationText(processedCitations)
    }

    /**
     * Automatically collect citations from the 'citation' topic channel and generate bibliography
     * This function works with the topic channel pattern where processes emit citations
     *
     * @param topicCitations List of citation data from topic channel (typically collected via channel.topic('citation').collect())
     * @return Formatted bibliography HTML ready for use in reports
     */
    static String autoToolBibliographyText(List topicCitations = []) {
        if (!topicCitations || topicCitations.isEmpty()) {
            return "No bibliography entries found."
        }

        def allCitations = flattenTopicCitations(topicCitations)
        def processedCitations = processCitationsFromTopic(allCitations)
        return toolBibliographyText(processedCitations)
    }

    // --- Versions-topic-driven citations (automatic, runtime-accurate) ---

    /**
     * Extract the unique set of tool names that actually executed, from
     * collected 'versions' topic data.
     *
     * Every nf-core module already emits [process, tool, version] tuples to the
     * 'versions' topic when it runs, so this yields the tools used in a run with
     * no per-module changes — the basis for citations that match what ran.
     *
     * Expects each entry to be a [process, tool, version] tuple, i.e. the topic
     * collected with {@code .collect(flat: false)}, or a record(process, tool, version)
     * as emitted by typed processes.
     *
     * @param topicVersions Collected 'versions' topic data ([process, tool, version] tuples or records)
     * @return Sorted, de-duplicated list of tool names (never null)
     */
    static List<String> toolsFromVersionsTopic(List topicVersions) {
        if (!topicVersions) return []
        def converted = versionTuples(topicVersions)
        def incompleteRecords = [topicVersions, converted].transpose().count { entry, tuple -> entry instanceof Record && tuple == null }
        if (incompleteRecords) {
            log.warn("toolsFromVersionsTopic skipped ${incompleteRecords} versions record(s) without process, tool and version fields")
        }
        def tuples = converted.findAll { it instanceof List && it.size() >= 2 }
        if (tuples.isEmpty() && topicVersions.size() > incompleteRecords) {
            log.warn("toolsFromVersionsTopic received ${topicVersions.size()} item(s) but no [process, tool, version] tuples — collect the versions topic with .collect(flat: false) to preserve tuples")
        }
        return tuples.collect { it[1]?.toString()?.trim() }.findAll { it }.unique().sort()
    }

    /**
     * Map each tool that ran to its version, from collected 'versions' topic data.
     *
     * Keeps the first version seen per tool (tool names preserved as emitted).
     *
     * @param topicVersions Collected 'versions' topic data ([process, tool, version] tuples or records)
     * @return Map of tool name -> version (never null)
     */
    static Map toolVersionsFromTopic(List topicVersions) {
        def versions = [:]
        versionTuples(topicVersions).each { entry ->
            if (entry instanceof List && entry.size() >= 3 && entry[1] != null) {
                def tool = entry[1].toString().trim()
                def ver = entry[2]?.toString()?.trim()
                if (tool && ver && !versions.containsKey(tool)) versions[tool] = ver
            }
        }
        return versions
    }

    private static List versionTuples(List topicVersions) {
        return (topicVersions ?: []).collect { entry ->
            entry instanceof Record ? SoftwareVersionReport.versionRecordTuple((Record) entry) : entry
        }
    }

    /**
     * Reduce a name-keyed map to only the tools that actually ran.
     *
     * Matching is exact first, then case-insensitive, so versions-topic names
     * (e.g. "FastQC") line up with meta.yml tool keys (e.g. "fastqc"), then also
     * without a conda {@code bioconductor-} or {@code r-} package prefix (e.g.
     * "bioconductor-edger" and "edgeR"). Tools that ran but have no entry are
     * logged so authors can add them. Value-agnostic: works on formatted-citation
     * maps or raw meta.yml info maps alike.
     *
     * @param allCitations Map keyed by tool name (formatted citations or raw info)
     * @param toolsUsed Tool names that executed (e.g. from {@link #toolsFromVersionsTopic})
     * @return Subset of {@code allCitations} for the tools that ran
     */
    static Map filterCitationsByTools(Map allCitations, List<String> toolsUsed) {
        if (!allCitations || !toolsUsed) return [:]

        def byLowerName = allCitations.collectEntries { name, _entry -> [name.toString().toLowerCase(), name] }
        def byToolKey = allCitations.collectEntries { name, _entry -> [toolKey(name), name] }

        def selected = [:]
        toolsUsed.each { tool ->
            def key = allCitations.containsKey(tool) ? tool : byLowerName[tool.toString().toLowerCase()] ?: byToolKey[toolKey(tool)]
            if (key != null) {
                selected[key] = allCitations[key]
            } else {
                log.warn("No citation metadata found for tool '${tool}' — add it to the module's meta.yml 'tools:' section")
            }
        }
        return selected
    }

    /**
     * A tool name without case or a conda {@code bioconductor-} or {@code r-} package
     * prefix: versions usually name the conda package, meta.yml the tool.
     */
    private static String toolKey(Object name) {
        return name.toString().trim().toLowerCase().replaceFirst(/^(bioconductor|r)-/, '')
    }

    /**
     * Citations on the fly: build citations for ONLY the tools that ran,
     * resolved from module meta.yml.
     *
     * Intersects the 'versions' topic (what executed) with citations parsed from
     * the supplied meta.yml files (the citation source). Each short citation is
     * formatted as {@code tool (version, Author et al. year)} — version from the
     * topic, author/year/doi/url from meta.yml. The result plugs directly into
     * {@link #toolCitationText}, {@link #toolBibliographyText} and
     * {@link #methodsDescriptionText}.
     *
     * {@code extraTools} lets you add tools that never emit to the versions topic
     * (e.g. a MultiQC plugin like {@code multiqcsav}); they are resolved from
     * meta.yml just like the rest, with no version segment.
     *
     * @param topicVersions Collected 'versions' topic data ([process, tool, version] tuples or records)
     * @param metaFilePaths Paths to module meta.yml files (String or Path)
     * @param extraTools Extra tool names to cite even though they did not emit a version
     * @return Citations map (tool -> [citation, bibliography, info, version]) for tools that ran
     */
    static Map citationsOnTheFly(List topicVersions, List metaFilePaths, List<String> extraTools = []) {
        def toolsUsed = (toolsFromVersionsTopic(topicVersions) + (extraTools ?: [])).unique().sort()
        def versions = toolVersionsFromTopic(topicVersions)
        def versionByLower = versions.collectEntries { tool, ver -> [tool.toString().toLowerCase(), ver] }
        def versionByToolKey = versions.collectEntries { tool, ver -> [toolKey(tool), ver] }
        def toolInfo = collectToolInfo(metaFilePaths)
        def selected = filterCitationsByTools(toolInfo, toolsUsed)

        return selected.collectEntries { tool, info ->
            def version = versionByLower[tool.toString().toLowerCase()] ?: versionByToolKey[toolKey(tool)]
            [(tool): NfcoreCitationFormats.citationEntry(tool.toString(), info as Map, version)]
        }
    }

    /**
     * Render a citations map in the chosen formats.
     *
     * @param citations Citations map, e.g. from {@link #citationsOnTheFly}
     * @param formats Any of {@code html} (MultiQC {@code tool_citations} and {@code tool_bibliography}), {@code bibtex}, {@code csl_json}
     * @param mqcMethodsYaml MultiQC methods description template; adds {@code methods_description} to {@code html}
     * @return Map with the output keys of each requested format
     */
    static Map citationOutputs(Map citations, List<String> formats = ['html'], Path mqcMethodsYaml = null) {
        def unknown = formats - CITATION_FORMATS
        if (unknown) {
            throw new IllegalArgumentException("Unknown citation format(s): ${unknown.join(', ')}; expected ${CITATION_FORMATS.join(', ')}")
        }
        if (mqcMethodsYaml && !('html' in formats)) {
            throw new IllegalArgumentException("A MultiQC methods template needs the 'html' citation format")
        }
        def outputs = [:]
        if ('html' in formats) {
            outputs = [tool_citations: toolCitationText(citations), tool_bibliography: toolBibliographyText(citations)]
            if (mqcMethodsYaml) outputs.methods_description = methodsDescriptionText(mqcMethodsYaml, citations, outputs)
        }
        if ('bibtex' in formats) outputs.bibtex = NfcoreCitationFormats.bibtex(citations)
        if ('csl_json' in formats) outputs.csl_json = NfcoreCitationFormats.cslJson(citations)
        return outputs
    }

    /**
     * Collect raw meta.yml tool info keyed by tool name, reusing {@link #getCitation}
     * for parsing (handles missing/malformed files gracefully).
     */
    private static Map collectToolInfo(List metaFilePaths) {
        def info = [:]
        metaFilePaths?.each { path ->
            getCitation(path).each { tuple ->
                if (tuple.size() >= 3 && tuple[2] instanceof Map && !info.containsKey(tuple[1])) {
                    info[tuple[1]] = tuple[2]
                }
            }
        }
        return info
    }
}

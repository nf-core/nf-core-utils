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

package nfcore.plugin

import groovy.util.logging.Slf4j
import groovyx.gpars.dataflow.DataflowReadChannel
import groovyx.gpars.dataflow.DataflowWriteChannel
import nextflow.Session
import nextflow.Nextflow
import nextflow.plugin.extension.Function
import nextflow.plugin.extension.PluginExtensionPoint
import nfcore.plugin.nextflow.FastqHeader
import nfcore.plugin.nextflow.NextflowPipelineUtils
import nfcore.plugin.nfcore.BooleanParam
import nfcore.plugin.nfcore.NfcoreConfigValidator
import nfcore.plugin.nfcore.NfcoreVersionUtils
import nfcore.plugin.nfcore.NfcoreCitationUtils
import nfcore.plugin.nfcore.NfcoreReportingOrchestrator
import nfcore.plugin.nfcore.PipelineExecutionContext
import nfcore.plugin.nfcore.ValidationAdapter
import nfcore.plugin.nfcore.VersionAdapter
import nfcore.plugin.nfcore.ReportingAdapter
import nfcore.plugin.ReferencesUtils
import nfcore.plugin.references.ReferenceDatasheet
import nfcore.plugin.references.ReferenceSelection

/**
 * Thin extension point — delegates to focused adapter modules initialized
 * with {@link PipelineExecutionContext}.
 *
 * @see docs/adr/0001-prioritize-deep-modules-around-execution-context-and-reporting.md §5
 */
@Slf4j(category = 'nextflow.nfcore.NfUtilsExtension')
class NfUtilsExtension extends PluginExtensionPoint {

    private Session session
    private PipelineExecutionContext ctx
    private ValidationAdapter validationAdapter
    private VersionAdapter versionAdapter
    private ReportingAdapter reportingAdapter

    @Override
    protected void init(Session session) {
        this.session = session
        this.ctx = PipelineExecutionContext.fromSession(session)
        this.validationAdapter = new ValidationAdapter(ctx)
        this.versionAdapter = new VersionAdapter(ctx)
        this.reportingAdapter = new ReportingAdapter(ctx)
    }

    /**
     * Get a genome attribute from params.genomes for the selected genome.
     * Delegates to ReferencesUtils.getGenomeAttribute().
     *
     * @param attribute The attribute name to retrieve (e.g. 'fasta', 'gtf')
     * @return The attribute value or null
     */
    @Function
    Object getGenomeAttribute(String attribute) {
        return ReferencesUtils.getGenomeAttribute(configParams(), attribute)
    }

    /**
     * Abort the pipeline if genome is not a key of params.genomes.
     * Beta (ADR-0003): its arguments may change in a minor release.
     * @param genome The genome key. Passes when it is unset or 'null', or params.genomes is empty
     */
    @Function
    void genomeExistsError(String genome) {
        log.warn1("genomeExistsError() is beta: its arguments and output may change in a minor release")
        ReferenceDatasheet.genomeExistsError(genome: genome, genomes: configParams()?.genomes)
    }

    private Map configParams() {
        return session?.config?.params as Map
    }

    /**
     * Get a reference attribute from a loaded reference sheet, falling back to genome config.
     * Accepts named arguments (Groovy style).
     * @param args Named arguments: param, datasheet, genomeMap, genomeKey
     * @return The attribute value from sheet or genome config, or null if not found
     * @deprecated Use {@link #getReferences(Map)} instead
     */
    @Deprecated
    @Function
    Object getReferenceAttribute(Map args) {
        return ReferenceSelection.getReferenceAttribute(args)
    }

    /**
     * Determine which reference path to use: explicit --references or built from genome.
     * Accepts named arguments (Groovy style).
     * @param args Named arguments: references, genome, igenomesIgnore, datasheetPath
     * @return The datasheet path to load, or null if neither references nor genome is provided
     */
    @Function
    String getReferencePath(Map args) {
        return ReferenceDatasheet.getReferencePath(args)
    }

    /**
     * List the reference param names in a references schema.
     * Accepts named arguments (Groovy style).
     * Beta (ADR-0003): its arguments may change in a minor release.
     * @param args Named arguments: schema, ignore (default ['genome', 'id'])
     * @return Every `meta` name not in ignore
     */
    @Function
    List<String> getReferenceNames(Map args) {
        log.warn1("getReferenceNames() is beta: its arguments and output may change in a minor release")
        return ReferenceDatasheet.getReferenceNames(args)
    }

    /**
     * Resolve the reference params named in a references schema.
     * Accepts named arguments (Groovy style).
     * Beta (ADR-0003): its arguments may change in a minor release.
     * @param args Named arguments: schema, rows, params (genome and genomes are read from it), ignore
     * @return Map of reference param name to value: non-null param (false turns it off), else datasheet rows, else genomes config
     */
    @Function
    Map getReferences(Map args) {
        log.warn1("getReferences() is beta: its arguments and output may change in a minor release")
        return ReferenceDatasheet.getReferences(args)
    }

    /**
     * Extract reference metadata from parsed datasheet rows.
     * Accepts named arguments (Groovy style).
     * @param args Named argument: rows (output of samplesheetToList)
     * @return Map of reference metadata attributes
     * @deprecated Use {@link #getReferences(Map)} instead
     */
    @Deprecated
    @Function
    Map getReferenceMetadata(Map args) {
        return ReferenceSelection.getReferenceMetadata(args)
    }

    /**
     * Send completion email
     * @param summaryParams Map of parameter groups and their parameters
     * @param email Email address to send to
     * @param emailOnFail Email address to send to on failure
     * @param plaintextEmail Whether to send plaintext email
     * @param outdir Output directory
     * @param monochromeLogs Whether to use monochrome logs
     * @param multiqcReports List of MultiQC report paths
     */
    @Function
    void completionEmail(Map summaryParams, String email, String emailOnFail, Object plaintextEmail, String outdir, Object monochromeLogs, List multiqcReports) {
        nfcore.plugin.nfcore.NfcoreNotificationUtils.completionEmail(summaryParams, email, emailOnFail,
            BooleanParam.coerce(plaintextEmail, false, 'plaintextEmail'), outdir,
            BooleanParam.coerce(monochromeLogs, true, 'monochromeLogs'), multiqcReports)
    }

    /**
     * Send completion summary to log
     * @param monochromeLogs Whether to use monochrome logs
     */
    @Function
    void completionSummary(Object monochromeLogs) {
        def manifest = this.session?.getManifest()
        def workflowName = manifest?.getName() ?: 'unknown'
        def statsObserver = this.session?.getStatsObserver()
        def stats = statsObserver ? statsObserver.getStats() : null
        def ignoredCount = (stats != null) ? stats.getIgnoredCount() : 0
        nfcore.plugin.nfcore.NfcoreNotificationUtils.completionSummary(
            workflowName, this.session?.success ?: false, ignoredCount, BooleanParam.coerce(monochromeLogs, true, 'monochromeLogs')
        )
    }

    /**
     * Send Instant Messenger notification
     * @param summaryParams Map of parameter groups and their parameters
     * @param hookUrl Hook URL for the IM service
     */
    @Function
    void imNotification(Map summaryParams, String hookUrl) {
        nfcore.plugin.nfcore.NfcoreNotificationUtils.imNotification(summaryParams, hookUrl)
    }

    /**
     * Check if the profile string is valid and warn about positional arguments
     * @param args The command line arguments (as List)
     * @param monochromeLogs Whether to use monochrome logs (default: true)
     */
    @Function
    void checkProfileProvided(List args, Object monochromeLogs = true) {
        validationAdapter.checkProfileProvided(args, BooleanParam.coerce(monochromeLogs, true, 'monochromeLogs'))
    }

    /**
     * Check if a custom config or profile has been provided, logs a warning if not.
     * @return true if config is valid, false otherwise
     */
    @Function
    boolean checkConfigProvided() {
        return validationAdapter.checkConfigProvided()
    }

    // --- Methods from NextflowPipelineExtension ---
    /**
     * Generate version string for a workflow
     * @param version The workflow version (optional)
     * @param commitId The workflow commit ID (optional)
     * @return A formatted version string
     */
    @Function
    String getWorkflowVersion(String version = null, String commitId = null) {
        return NfcoreVersionUtils.getWorkflowVersion(this.session, version, commitId)
    }

    /**
     * Dump pipeline parameters to a JSON file
     * @param outdir The output directory
     * @param params The pipeline parameters
     */
    @Function
    void dumpParametersToJSON(String outdir, Map params) {
        if (outdir == null) return
        java.nio.file.Path outdirPath = Nextflow.file(outdir)
        NextflowPipelineUtils.dumpParametersToJSON(outdirPath, params)
    }

    /**
     * Check if conda channels are set up correctly
     * @return True if channels are set up correctly, false otherwise
     */
    @Function
    boolean checkCondaChannels() {
        return NextflowPipelineUtils.checkCondaChannels()
    }

    /**
     * Read the Illumina fields of a FASTQ file's first read header, for read groups.
     * @param path A gzipped or plain FASTQ file: a Path or a path string, local or remote
     * @return Map with instrument, run, flowcell, lane, read, index and umi; null for a field the header
     *         lacks, and for all of them, with a warning, when the file has no Illumina header
     */
    @Function
    Map fastqHeader(Object path) {
        log.warn1("fastqHeader() is beta: its arguments and output may change in a minor release")
        return FastqHeader.read(NextflowPipelineUtils.toPath(path))
    }

    // --- Version Utilities ---

    /**
     * Collect software versions from various input sources and merge into YAML format.
     *
     * This is the recommended method for version collection. It handles all input types
     * automatically and merges them into a single YAML output with workflow version info.
     *
     * <h3>Supported Input Types</h3>
     * <ul>
     *   <li><b>String</b>: YAML content or file path (auto-detected)</li>
     *   <li><b>File/Path</b>: Reads YAML content from file</li>
     *   <li><b>List&lt;List&gt;</b>: Topic channel tuples [[process, tool, version], ...]</li>
     *   <li><b>Record</b>: Topic channel records record(process, tool, version) from typed processes</li>
     *   <li><b>List&lt;String&gt;</b>: File paths to versions.yml files</li>
     *   <li><b>Map</b>: Direct version data</li>
     *   <li><b>Mixed List</b>: Any combination of the above</li>
     * </ul>
     *
     * <h3>Example Usage</h3>
     * <pre>
     * // From collected channel
     * ch_versions.toList().map { versions ->
     *     collectVersions(versions)
     * }
     *
     * // With custom Nextflow version
     * collectVersions(versions, workflow.nextflow.version)
     * </pre>
     *
     * @param input Single input or List of mixed inputs
     * @param nextflowVersion Override Nextflow version (optional, auto-detected if null)
     * @return YAML string with merged versions, sorted alphabetically
     */
    @Function
    String collectVersions(Object input, Object nextflowVersion = null) {
        return NfcoreVersionUtils.collectVersions(input, this.session, nextflowVersion)
    }

    // --- Deprecated Version Utilities ---

    /**
     * Process versions from both topic channels and legacy files
     *
     * @param topicVersions List of [process, name, version] from 'versions' topic
     * @param versionsFiles List of file paths from 'versions_file' topic
     * @return Combined YAML string with all versions
     * @deprecated Use {@link #collectVersions(Object, Object)} instead
     */
    @Deprecated
    @Function
    String processMixedVersionSources(List<List> topicVersions, List<String> versionsFiles) {
        return NfcoreVersionUtils.processMixedVersionSources(topicVersions, versionsFiles, this.session)
    }

    /**
     * Convert legacy YAML string to new eval syntax format
     * Transforms old versions.yml content to [process, name, version] tuples
     *
     * @param yamlContent The YAML content as string
     * @param processName The process name to use (defaults to 'LEGACY')
     * @return List of [process, name, version] tuples
     */
    @Function
    List<List> convertLegacyYamlToEvalSyntax(String yamlContent, String processName = 'LEGACY') {
        return NfcoreVersionUtils.convertLegacyYamlToEvalSyntax(yamlContent, processName)
    }

    /**
     * Generate YAML output from eval syntax data
     * Converts [process, name, version] tuples back to YAML format for reporting
     *
     * @param evalData List of [process, name, version] tuples
     * @param includeWorkflow Whether to include workflow version info
     * @return YAML string suitable for MultiQC and reporting
     */
    @Function
    String generateYamlFromEvalSyntax(List<List> evalData, Object includeWorkflow = true) {
        return NfcoreVersionUtils.generateYamlFromEvalSyntax(evalData, this.session, BooleanParam.coerce(includeWorkflow, true, 'includeWorkflow'))
    }

    /**
     * Process versions from topic channel format (new eval syntax)
     *
     * @param topicData List containing [process, name, version] tuples
     * @return YAML string with processed versions
     * @deprecated Use {@link #collectVersions(Object, Object)} instead
     */
    @Deprecated
    @Function
    String processVersionsFromTopic(List<List> topicData) {
        return NfcoreVersionUtils.processVersionsFromTopic(topicData)
    }

    /**
     * Process versions from file paths (legacy format)
     *
     * @param versionsFiles List of file paths to versions.yml files
     * @return YAML string with processed versions
     * @deprecated Use {@link #collectVersions(Object, Object)} instead
     */
    @Deprecated
    @Function
    String processVersionsFromFile(List<String> versionsFiles) {
        return NfcoreVersionUtils.processVersionsFromFile(versionsFiles)
    }

    /**
     * Get workflow version information as topic channel data
     * For use with topic channels
     *
     * @return List of [process, name, version] tuples for workflow info
     */
    @Function
    List<List> workflowVersionToChannel() {
        return NfcoreVersionUtils.workflowVersionToChannel(this.session)
    }

    /**
     * Combine versions from mixed sources into a single YAML string
     * Works with both channels and lists
     * When given a channel, returns a channel that emits the combined YAML
     * When given a list, returns the YAML string directly
     *
     * @param versionsOrOptions Either a channel/list of versions, or a Map with 'softwareVersions' and optional 'nextflowVersion' keys
     * @param options Optional map with 'nextflowVersion' key
     * @return Channel emitting combined YAML string, or String directly if input is a list
     * @deprecated Use {@link #collectVersions(Object, Object)} instead
     */
    @Deprecated
    @Function
    Object softwareVersionsToYAML(Object versionsOrOptions, Map options = [:]) {
        // Extract versions channel/list and nextflowVersion
        Object versions = null
        def nextflowVersion = options?.nextflowVersion

        // Handle named parameters: softwareVersionsToYAML(softwareVersions: ch, nextflowVersion: v)
        if (versionsOrOptions instanceof Map && versionsOrOptions.containsKey('softwareVersions')) {
            versions = versionsOrOptions.softwareVersions
            nextflowVersion = versionsOrOptions.nextflowVersion ?: nextflowVersion
        }
        // Handle positional: softwareVersionsToYAML(ch) or softwareVersionsToYAML(ch, nextflowVersion: v)
        else {
            versions = versionsOrOptions
        }

        // If it's a channel, return a mapped channel
        if (versions instanceof DataflowReadChannel ||
            versions instanceof DataflowWriteChannel) {
            return versions.toList().map { versionsList ->
                NfcoreVersionUtils.collectVersions(versionsList, this.session, nextflowVersion)
            }
        }

        // If it's a list, process directly
        return NfcoreVersionUtils.collectVersions(versions, this.session, nextflowVersion)
    }

    // --- Citation Management Functions ---
    /**
     * Generate citation for a tool from meta.yml at the module level
     *
     * @param metaFilePath Path to the meta.yml file (String, File or Path)
     * @return Map containing tool citations for the module
     */
    @Function
    Map generateModuleToolCitation(Object metaFilePath) {
        return NfcoreCitationUtils.generateModuleToolCitation(metaFilePath)
    }

    /**
     * Generate methods description for MultiQC using collected citations
     *
     * @param collectedCitations Map containing all tool citations from modules
     * @return Formatted citation string for tools used in the workflow
     */
    @Function
    String toolCitationText(Map collectedCitations) {
        return NfcoreCitationUtils.toolCitationText(collectedCitations)
    }

    /**
     * Generate bibliography text from collected citations
     *
     * @param collectedCitations Map containing all tool citations from modules
     * @return Formatted bibliography HTML for tools used in the workflow
     */
    @Function
    String toolBibliographyText(Map collectedCitations) {
        return NfcoreCitationUtils.toolBibliographyText(collectedCitations)
    }

    /**
     * Generate methods description text using collected citations
     *
     * @param mqcMethodsYaml MultiQC methods description template, as a Path or a path string, local or remote
     * @param collectedCitations Map containing all tool citations from modules (optional)
     * @param meta Additional metadata (optional)
     * @return Formatted methods description HTML
     */
    @Function
    String methodsDescriptionText(Object mqcMethodsYaml, Map collectedCitations = [:], Map meta = [:]) {
        return NfcoreCitationUtils.methodsDescriptionText(NextflowPipelineUtils.toPath(mqcMethodsYaml), collectedCitations, meta)
    }

    /**
     * Collect citations from multiple meta.yml files
     *
     * @param metaFilePaths List of paths to module meta.yml files
     * @return Map containing all collected citations
     */
    @Function
    Map collectCitationsFromFiles(List<String> metaFilePaths) {
        def allCitations = [:]
        metaFilePaths.each { metaPath ->
            try {
                def citations = NfcoreCitationUtils.generateModuleToolCitation(metaPath)
                allCitations.putAll(citations)
            } catch (Exception e) {
                log.warn("Could not process meta.yml at ${metaPath}: ${e.message}")
            }
        }
        return allCitations
    }

    // --- Orchestrated Reporting Functions ---
    /**
     * Generate comprehensive version and citation report
     *
     * @param topicVersions List of topic channel data: [process, name, version] tuples or record(process, tool, version)
     * @param legacyVersions List of legacy YAML version strings (optional)
     * @param metaFilePaths List of paths to module meta.yml files (optional)
     * @param mqcMethodsYaml MultiQC methods description template, as a Path or a path string, local or remote (optional)
     * @return Map containing versions YAML, citations, bibliography, and methods description
     */
    @Function
    Map generateComprehensiveReport(
        List<List> topicVersions,
        List<String> legacyVersions = [],
        List<String> metaFilePaths = [],
        Object mqcMethodsYaml = null
    ) {
        return reportingAdapter.generateComprehensiveReport(
            topicVersions, legacyVersions, metaFilePaths, NextflowPipelineUtils.toPath(mqcMethodsYaml)
        )
    }

    /**
     * Generate version-only report
     *
     * @param topicVersions List of topic channel data: [process, name, version] tuples or record(process, tool, version)
     * @param legacyVersions List of legacy YAML version strings (optional)
     * @return Map containing only versions information
     */
    @Function
    Map generateVersionReport(List<List> topicVersions, List<String> legacyVersions = []) {
        return reportingAdapter.generateVersionReport(topicVersions, legacyVersions)
    }

    /**
     * Generate citation-only report
     *
     * @param metaFilePaths List of paths to module meta.yml files
     * @param mqcMethodsYaml MultiQC methods description template, as a Path or a path string, local or remote (optional)
     * @return Map containing only citation information
     */
    @Function
    Map generateCitationReport(List<String> metaFilePaths, Object mqcMethodsYaml = null) {
        return reportingAdapter.generateCitationReport(metaFilePaths, NextflowPipelineUtils.toPath(mqcMethodsYaml))
    }

    // --- Enhanced Citation Topic Channel Functions ---
    /**
     * Process citations from topic channel format (new eval syntax)
     *
     * @param topicData List containing [module, tool, citation_data] tuples
     * @return Map of tool citations
     */
    @Function
    Map processCitationsFromTopic(List<List> topicData) {
        return NfcoreCitationUtils.processCitationsFromTopic(topicData)
    }

    /**
     * Process citations from file paths (legacy format)
     *
     * @param citationFiles List of file paths to meta.yml files
     * @return Map of tool citations
     */
    @Function
    Map processCitationsFromFile(List<String> citationFiles) {
        return NfcoreCitationUtils.processCitationsFromFile(citationFiles)
    }

    /**
     * Process citations from both topic channels and legacy files
     * Supports progressive migration from meta.yml files to topic channels
     *
     * @param topicCitations List of [module, tool, citation_data] from 'citations' topic
     * @param citationFiles List of file paths from 'citations_file' topic
     * @return Combined map of all citations
     */
    @Function
    Map processMixedCitationSources(List<List> topicCitations, List<String> citationFiles) {
        return NfcoreCitationUtils.processMixedCitationSources(topicCitations, citationFiles)
    }

    /**
     * Convert legacy meta.yml data to new topic channel format
     * Transforms meta.yml tools data to [module, tool, citation_data] tuples
     *
     * @param metaFilePath Path to meta.yml file
     * @param moduleName Name of the module (defaults to filename)
     * @return List of [module, tool, citation_data] tuples
     */
    @Function
    List<List> convertMetaYamlToTopicFormat(String metaFilePath, String moduleName = null) {
        return NfcoreCitationUtils.convertMetaYamlToTopicFormat(metaFilePath, moduleName)
    }

    /**
     * Extract citation from meta.yml for topic channel emission
     * Use in process outputs: val(getCitation("${moduleDir}/meta.yml")), topic: citation
     *
     * @param metaYmlPath Path to the module's meta.yml file
     * @return List in topic channel format ready for emission
     */
    @Function
    List getCitation(Object metaYmlPath) {
        return NfcoreCitationUtils.getCitation(metaYmlPath)
    }

    /**
     * Automatically generate citation text from topic channel data
     * Use after collecting from topic: channel.topic('citation').toList()
     *
     * @param topicCitations Citation data collected from topic channel
     * @return Formatted citation text ready for reports
     */
    @Function
    String autoToolCitationText(List topicCitations = []) {
        return NfcoreCitationUtils.autoToolCitationText(topicCitations)
    }

    /**
     * Automatically generate bibliography from topic channel data
     * Use after collecting from topic: channel.topic('citation').toList()
     *
     * @param topicCitations Citation data collected from topic channel
     * @return Formatted bibliography HTML ready for reports
     */
    @Function
    String autoToolBibliographyText(List topicCitations = []) {
        return NfcoreCitationUtils.autoToolBibliographyText(topicCitations)
    }

    /**
     * Extract the unique set of tool names that actually ran, from collected
     * 'versions' topic data ([process, tool, version] tuples or record(process, tool, version)).
     *
     * @param topicVersions Versions-topic data, e.g. channel.topic('versions').toList()
     * @return Sorted, de-duplicated list of tool names
     */
    @Function
    List<String> toolsFromVersionsTopic(List topicVersions) {
        return NfcoreCitationUtils.toolsFromVersionsTopic(topicVersions)
    }

    /**
     * Citations on the fly: build citations for only the tools that ran,
     * resolved from module meta.yml.
     *
     * Intersects the 'versions' topic (what executed) with citations parsed from
     * the supplied meta.yml files. The returned map feeds directly into
     * {@link #toolCitationText}, {@link #toolBibliographyText} and
     * {@link #methodsDescriptionText}.
     *
     * @param topicVersions Versions-topic data, e.g. channel.topic('versions').toList()
     * @param metaFilePaths Paths to module meta.yml files (String or Path)
     * @param extraTools Extra tool names to cite even though they did not emit a version (e.g. multiqcsav)
     * @return Citations map (tool -> [citation, bibliography]) for tools that ran
     */
    @Function
    Map citationsOnTheFly(List topicVersions, List metaFilePaths, List<String> extraTools = []) {
        return NfcoreCitationUtils.citationsOnTheFly(topicVersions, metaFilePaths, extraTools)
    }

    /**
     * Render citations in the chosen formats
     *
     * @param citations Citations map, e.g. from {@link #citationsOnTheFly}
     * @param formats Any of html, bibtex, csl_json (default: html)
     * @param mqcMethodsYaml MultiQC methods description template, as a Path or a path string, local or remote; adds methods_description to html (optional)
     * @return Map with tool_citations, tool_bibliography and methods_description (html), bibtex, csl_json
     */
    @Function
    Map citationOutputs(Map citations, List<String> formats = ['html'], Object mqcMethodsYaml = null) {
        return NfcoreCitationUtils.citationOutputs(citations, formats, NextflowPipelineUtils.toPath(mqcMethodsYaml))
    }

    /**
     * Generate workflow summary for MultiQC
     * @param summaryParams Map of parameter groups and their parameters
     * @return YAML formatted string for MultiQC
     */
    @Function
    String paramsSummaryMultiqc(Map summaryParams) {
        return nfcore.plugin.nfcore.NfcoreReportingUtils.paramsSummaryMultiqc(summaryParams)
    }

    /**
     * ANSI colour codes for terminal logging, same keys as the pipeline template's logColours().
     * @param monochromeLogs When true every code is an empty string (default: true)
     * @return Map of colour name to escape code
     */
    @Function
    Map logColours(Object monochromeLogs = true) {
        return nfcore.plugin.nfcore.NfcoreNotificationUtils.logColours(BooleanParam.coerce(monochromeLogs, true, 'monochromeLogs'))
    }

}

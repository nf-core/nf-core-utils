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
import nextflow.exception.AbortOperationException

/**
 * Validates pipeline configurations and provides feedback
 */
@Slf4j(category = 'nextflow.nfcore.NfcoreConfigValidator')
class NfcoreConfigValidator {

    /**
     * Checks if a custom config or profile has been provided, logs a warning if not.
     * @param projectName The project name
     * @param config A map with the profile and configFiles of the run; Nextflow keeps them in the Session,
     *               not in the config map, see {@link #checkConfigProvided(String, String, List)}
     * @return true if config is valid, false otherwise
     */
    static boolean checkConfigProvided(String projectName, Map config) {
        List configFiles = (config?.get('configFiles') instanceof List) ? (List) config.get('configFiles') : []
        return checkConfigProvided(projectName, config?.get('profile') as String, configFiles)
    }

    /**
     * Checks if a custom config or profile has been provided, logs a warning if not.
     * @param projectName The project name
     * @param profile The profile of the run (session.profile), 'standard' when none is given
     * @param configFiles The config files of the run (session.configFiles), the pipeline's own included
     * @return true if config is valid, false otherwise
     */
    static boolean checkConfigProvided(String projectName, String profile, List configFiles) {
        if ((profile ?: 'standard') == 'standard' && (configFiles ?: []).size() <= 1) {
            log.warn("[${projectName}] You are attempting to run the pipeline without any custom configuration!\n\n" +
                    "This will be dependent on your local compute environment but can be achieved via one or more of the following:\n" +
                    "   (1) Using an existing pipeline profile e.g. `-profile docker` or `-profile singularity`\n" +
                    "   (2) Using an existing nf-core/configs for your Institution e.g. `-profile crick` or `-profile uppmax`\n" +
                    "   (3) Using your own local custom config e.g. `-c /path/to/your/custom.config`\n\n" +
                    "Please refer to the quick start section and usage docs for the pipeline.\n ")
            return false
        }
        return true
    }

    /**
     * Checks if the profile string is valid and warns about positional arguments.
     *
     * @param profile The profile string (e.g. from workflow.profile)
     * @param commandLine The positional arguments of the script, separated by spaces; not the full command line,
     *                    whose first word is always `nextflow`
     * @param monochromeLogs Whether to use monochrome logs (default: true)
     */
    static void checkProfileProvided(String profile, String commandLine, boolean monochromeLogs = true) {
        checkProfileAndArgs(profile, commandLine ? commandLine.split(/\s+/).findAll() as List : [], monochromeLogs)
    }

    /**
     * Checks if the profile string is valid and warns about positional arguments.
     *
     * @param profile The profile string (e.g. from workflow.profile)
     * @param args The positional arguments of the script (`args` in the pipeline)
     * @param monochromeLogs Whether to use monochrome logs (default: true)
     */
    static void checkProfileAndArgs(String profile, List args, boolean monochromeLogs = true) {
        if (profile?.endsWith(',')) {
            def colors = nfcore.plugin.nfcore.NfcoreNotificationUtils.logColours(monochromeLogs)
            throw new AbortOperationException(
                    "${colors.red}ERROR${colors.reset} ~ The `-profile` option cannot end with a trailing comma, please remove it and re-run the pipeline!\n" +
                            "${colors.yellow}HINT${colors.reset}: A common mistake is to provide multiple values separated by spaces e.g. `-profile test, docker`.\n"
            )
        }
        if (args) {
            // Find the first positional argument (not starting with '-')
            def positional = args.find { !it.toString().startsWith('-') }
            if (positional) {
                log.warn(
                        "nf-core pipelines do not accept positional arguments. The positional argument `${positional}` has been detected.\n" +
                                "HINT: A common mistake is to provide multiple values separated by spaces e.g. `-profile test, docker`.\n"
                )
            }
        }
    }

    /**
     * Validate nf-core CLI configuration with explicit inputs.
     * No global session read.
     *
     * @param profile Active Nextflow profile string
     * @param commandLine Command line string
     * @param projectName Pipeline project name
     * @param config Nextflow config map
     * @see docs/adr/0001-prioritize-deep-modules-around-execution-context-and-reporting.md §2
     */
    static void validateConfig(String profile, String commandLine, String projectName, Map config) {
        checkProfileProvided(profile, commandLine, true)
        checkConfigProvided(projectName, config)
    }

    /**
     * Validate nf-core CLI configuration from PipelineExecutionContext.
     *
     * @param ctx Pipeline execution context
     * @see docs/adr/0001-prioritize-deep-modules-around-execution-context-and-reporting.md §2
     */
    static void validateConfig(PipelineExecutionContext ctx) {
        checkProfileAndArgs(ctx.profile, [], true)
        checkConfigProvided(ctx.pipelineName(), ctx.profile, ctx.configFiles)
    }

    /**
     * Validate nf-core CLI configuration.
     * Reads global Nextflow session for backward compatibility.
     *
     * @param nextflowCliArgs List of positional nextflow CLI args
     * @deprecated Use {@link #validateConfig(String, String, String, Map)} or
     *             {@link #validateConfig(PipelineExecutionContext)} with explicit inputs
     */
    @Deprecated
    static void validateConfig(List nextflowCliArgs) {
        // Get session info
        def session = (Session) nextflow.Nextflow.session
        def profile = session.profile
        def commandLine = nextflowCliArgs ? nextflowCliArgs.join(' ') : null

        // Extract projectName safely
        def meta = session.getWorkflowMetadata()
        String projectName = null
        if (meta != null && meta.metaClass?.hasProperty(meta, 'projectName')) {
            projectName = meta.projectName
        }
        checkProfileProvided(profile, commandLine, true)
        checkConfigProvided(projectName, profile, session.configFiles)
    }
}

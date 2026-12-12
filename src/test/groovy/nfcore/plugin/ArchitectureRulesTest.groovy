package nfcore.plugin

import spock.lang.Narrative
import spock.lang.See
import spock.lang.Specification
import spock.lang.Title

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

@Title('Architecture rules that used to be prose')
@Narrative('''
Each rule here was a sentence in AGENTS.md, ARCHITECTURE.md or an ADR. A baseline
lists what already breaks the rule, so the test only stops new cases. Shrink a
baseline when you fix one; never grow it without saying why in the change.
''')
@See('https://github.com/nf-core/nf-core-utils/blob/main/docs/adr/0001-prioritize-deep-modules-around-execution-context-and-reporting.md#2-explicit-report-inputs')
class ArchitectureRulesTest extends Specification {

    static final Path ROOT = Paths.get('').toAbsolutePath()

    /** Reads of the global session that predate PipelineExecutionContext (ADR-0001). */
    static final Map<String, Integer> GLOBAL_SESSION_READS = [
        'nfcore/NfcoreCitationUtils.groovy'    : 1,
        'nfcore/NfcoreConfigValidator.groovy'  : 1,
        'nfcore/NfcoreNotificationUtils.groovy': 4,
        'nfcore/NfcoreReportingUtils.groovy'   : 2,
    ]

    /** Runtime dependencies added before the rule that an ADR in docs/adr says why each one is needed. */
    static final List<String> DEPENDENCIES_WITHOUT_ADR = ['org.yaml:snakeyaml']

    /** Specs written before the metadata rule. Remove a spec from here when you add its @Title and @Narrative. */
    static final List<String> SPECS_WITHOUT_METADATA = [
        'NfUtilsExtensionBetaTest', 'NfUtilsExtensionBooleanParamsTest', 'NfcorePipelineObserverFactoryTest',
        'PluginLoggingTest', 'NextflowPipelineTest', 'NextflowPipelineUtilCheckCondaTest', 'BooleanParamTest',
        'NfcoreCitationFormatsTest', 'NfcoreCitationUtilsTest', 'NfcoreCitationsOnTheFlyTest',
        'NfcoreConfigValidatorTest', 'NfcoreNotificationUtilsTest', 'NfcoreReportingOrchestratorTest',
        'NfcoreReportingUtilsTest', 'NfcoreVersionUtilsTest', 'ReferenceDatasheetTest', 'ReferencesUtilsTest',
    ]

    static List<Path> groovyFiles(String dir) {
        Files.walk(ROOT.resolve(dir)).toList().findAll { it.toString().endsWith('.groovy') }
    }

    static String code(Path file) {
        file.readLines().findAll { !(it.trim() ==~ /(\/\/|\*|\/\*).*/) }.join('\n')
    }

    def 'no new code reads the global Nextflow session'() {
        given:
        def main = ROOT.resolve('src/main/groovy/nfcore/plugin')
        def reads = groovyFiles('src/main/groovy').collectEntries { file ->
            [main.relativize(file).toString(), (code(file) =~ /Nextflow\.session/).size()]
        }.findAll { it.value > 0 }

        expect: 'take a PipelineExecutionContext or explicit inputs instead of Nextflow.session'
        reads.findAll { file, count -> count > GLOBAL_SESSION_READS.getOrDefault(file, 0) } == [:]

        and: 'the baseline shrinks when a read is removed'
        GLOBAL_SESSION_READS.findAll { file, count -> count > reads.getOrDefault(file, 0) } == [:]
    }

    def 'a new runtime dependency is named in an ADR'() {
        given:
        def declared = (ROOT.resolve('build.gradle').text =~ /(?m)^\s*(?:implementation|api|runtimeOnly)\s+['"]([^:'"]+:[^:'"]+)/).collect { it[1] }
        def adrs = Files.list(ROOT.resolve('docs/adr')).toList().collect { it.text }.join('\n')

        expect: 'the group:name of each dependency appears in docs/adr'
        declared.findAll { !(it in DEPENDENCIES_WITHOUT_ADR) && !adrs.contains(it) } == []
    }

    def 'a new spec says what it covers and why with @Title and @Narrative'() {
        given:
        def specs = groovyFiles('src/test/groovy').findAll { it.fileName.toString().endsWith('Test.groovy') }
        def missing = specs.findAll { !(it.text.contains('@Title(') && it.text.contains('@Narrative(')) }
            .collect { it.fileName.toString() - '.groovy' }

        expect:
        (missing - SPECS_WITHOUT_METADATA).sort() == []

        and: 'the baseline shrinks when a spec gains its metadata'
        (SPECS_WITHOUT_METADATA - missing).sort() == []
    }
}

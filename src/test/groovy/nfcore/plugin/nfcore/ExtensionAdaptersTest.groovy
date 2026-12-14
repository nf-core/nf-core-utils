package nfcore.plugin.nfcore

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import nextflow.exception.AbortOperationException
import org.slf4j.LoggerFactory
import spock.lang.Narrative
import spock.lang.Issue
import spock.lang.See
import spock.lang.Specification
import spock.lang.Title

@Title("Focused extension adapters bridge PipelineExecutionContext to domain modules")
@Narrative("""
NfUtilsExtension delegates to focused adapters initialized with
PipelineExecutionContext. Each adapter can be tested with a fake context
and no live Nextflow Session.
""")
@Issue("https://github.com/nf-core/nf-core-utils/pull/41")
@See("https://github.com/nf-core/nf-core-utils/blob/main/docs/adr/0001-prioritize-deep-modules-around-execution-context-and-reporting.md#5-extension-adapter-modules")
class ExtensionAdaptersTest extends Specification {

    // --- ValidationAdapter ---

    def 'ValidationAdapter.checkConfigProvided delegates to validator with context'() {
        given:
        def ctx = new PipelineExecutionContext(
            projectName: 'nf-core/rnaseq',
            profile: 'standard',
            configFiles: ['a.config', 'b.config']
        )
        def adapter = new ValidationAdapter(ctx)

        when:
        def result = adapter.checkConfigProvided()

        then:
        result == true
    }

    def 'ValidationAdapter.checkConfigProvided warns with standard profile and single config'() {
        given:
        def appender = captureLogsFor(NfcoreConfigValidator)
        def ctx = new PipelineExecutionContext(
            projectName: 'pipe',
            profile: 'standard',
            configFiles: ['main.config']
        )
        def adapter = new ValidationAdapter(ctx)

        when:
        def result = adapter.checkConfigProvided()

        then:
        !result

        cleanup:
        detachAppender(appender, NfcoreConfigValidator)
    }

    def 'ValidationAdapter.checkConfigProvided names the pipeline by its manifest, as the template does'() {
        given:
        def appender = captureLogsFor(NfcoreConfigValidator)
        def adapter = new ValidationAdapter(new PipelineExecutionContext(
            workflowName: manifestName,
            projectName: 'main.nf',
            profile: 'standard',
            configFiles: ['nextflow.config']
        ))

        when:
        adapter.checkConfigProvided()
        def warnings = appender.list.findAll { it.level == Level.WARN }*.formattedMessage

        then:
        warnings.size() == 1
        warnings[0].startsWith("[${shown}] You are attempting to run the pipeline without any custom configuration!")

        cleanup:
        detachAppender(appender, NfcoreConfigValidator)

        where:
        manifestName           || shown
        'nf-core/testpipeline' || 'nf-core/testpipeline'
        null                   || 'main.nf'
    }

    @Issue("https://github.com/nf-core/nf-core-utils/issues/66")
    def 'ValidationAdapter.checkProfileProvided checks the profile of the run'() {
        given:
        def adapter = new ValidationAdapter(new PipelineExecutionContext(profile: 'test,'))

        when:
        adapter.checkProfileProvided([], true)

        then:
        thrown(AbortOperationException)
    }

    @Issue("https://github.com/nf-core/nf-core-utils/issues/66")
    def 'ValidationAdapter.checkProfileProvided warns about positional arguments only'() {
        given:
        def appender = captureLogsFor(NfcoreConfigValidator)
        def adapter = new ValidationAdapter(new PipelineExecutionContext(profile: 'test'))

        when:
        adapter.checkProfileProvided(args, true)
        def warnings = appender.list.findAll { it.level == Level.WARN }*.formattedMessage

        then:
        warnings.size() == (positional ? 1 : 0)
        !positional || warnings[0].contains("`${positional}`")

        cleanup:
        detachAppender(appender, NfcoreConfigValidator)

        where:
        args                        || positional
        []                          || null
        ['docker']                  || 'docker'
        ['-profile', 'test,docker'] || null
        ['-profile', 'test', 'foo'] || 'foo'
    }

    @Issue('https://github.com/nf-core/nf-core-utils/issues/73')
    def 'ValidationAdapter.checkProfileProvided detects trailing comma'() {
        given:
        def ctx = new PipelineExecutionContext(profile: 'test')
        def adapter = new ValidationAdapter(ctx)

        when:
        adapter.checkProfileProvided(['-profile', 'test,'], true)

        then:
        thrown(AbortOperationException)
    }

    // --- VersionAdapter ---

    def 'VersionAdapter.getWorkflowVersion formats version from context'() {
        given:
        def ctx = new PipelineExecutionContext(workflowVersion: '3.14.0')
        def adapter = new VersionAdapter(ctx)

        when:
        def result = adapter.getWorkflowVersion()

        then:
        result == 'v3.14.0'
    }

    def 'VersionAdapter.getWorkflowVersion adds the commit of the run from context'() {
        given:
        def ctx = new PipelineExecutionContext(workflowVersion: '3.14.0', workflowCommitId: '957a0a3ea1f25acaf47420ed1976e34f1cd57cdc')
        def adapter = new VersionAdapter(ctx)

        expect:
        adapter.getWorkflowVersion() == 'v3.14.0-g957a0a3'
        adapter.getWorkflowVersion(null, 'abcdef1234567890') == 'v3.14.0-gabcdef1'
        adapter.getWorkflowVersion('2.0.0', null) == 'v2.0.0'
    }

    def 'VersionAdapter.getWorkflowVersion uses explicit version over context'() {
        given:
        def ctx = new PipelineExecutionContext(workflowVersion: '3.14.0')
        def adapter = new VersionAdapter(ctx)

        when:
        def result = adapter.getWorkflowVersion('2.0.0', null)

        then:
        result == 'v2.0.0'
    }

    def 'VersionAdapter.collectVersions includes workflow from context'() {
        given:
        def ctx = new PipelineExecutionContext(
            workflowName: 'nf-core/rnaseq',
            workflowVersion: '3.14.0',
            nextflowVersion: '25.04.0'
        )
        def adapter = new VersionAdapter(ctx)

        when:
        def result = adapter.collectVersions('fastqc: 0.12.1')

        then:
        result.contains('fastqc: 0.12.1')
        result.contains('Workflow:')
        result.contains('nf-core/rnaseq:')
    }

    // --- ReportingAdapter ---

    def 'ReportingAdapter.generateVersionReport uses context'() {
        given:
        def ctx = new PipelineExecutionContext(
            workflowName: 'pipe',
            workflowVersion: '1.0.0',
            nextflowVersion: '25.04.0'
        )
        def adapter = new ReportingAdapter(ctx)

        when:
        def result = adapter.generateVersionReport(
            [['PROC', 'tool1', '1.0']], []
        )

        then:
        result.versions_yaml.contains('tool1:')
        result.versions_yaml.contains('pipe:')
    }

    // --- helpers ---

    private ListAppender<ILoggingEvent> captureLogsFor(Class clazz) {
        def appender = new ListAppender<ILoggingEvent>()
        def logger = (Logger) LoggerFactory.getLogger("nextflow.nfcore.${clazz.simpleName}")
        appender.start()
        logger.addAppender(appender)
        return appender
    }

    private void detachAppender(ListAppender appender, Class clazz) {
        ((Logger) LoggerFactory.getLogger("nextflow.nfcore.${clazz.simpleName}")).detachAppender(appender)
    }
}

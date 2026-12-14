package nfcore.plugin

import nextflow.plugin.extension.Function
import spock.lang.Narrative
import spock.lang.See
import spock.lang.Specification
import spock.lang.Title

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

@Title('Exported functions are a recorded contract')
@Narrative('''
Pipelines call the @Function methods of NfUtilsExtension. A change to that set is a
decision, so it has to show up in a reviewed file, and a beta function has to carry
every mark that tells pipelines it may change.
''')
@See('https://github.com/nf-core/nf-core-utils/blob/main/docs/adr/0003-beta-functions.md#decision')
class PublicApiContractTest extends Specification {

    static final Path ROOT = Paths.get('').toAbsolutePath()
    static final Path SNAPSHOT = ROOT.resolve('src/test/resources/public-api.txt')
    static final String EXTENSION = ROOT.resolve('src/main/groovy/nfcore/plugin/NfUtilsExtension.groovy').text
    static final List<String> USER_DOCS = (Files.list(ROOT.resolve('docs')).toList() + Files.list(ROOT.resolve('docs/utilities')).toList())
        .findAll { it.fileName.toString() ==~ /(Nf|Nextflow|References).*\.md/ }
        .collect { it.text }
    static final String CHANGELOG = ROOT.resolve('CHANGELOG.md').text
    // The form the nf-core website renders: https://nf-co.re/docs/developing/documentation/website-markdown#admonitions
    static final String BETA_ADMONITION = ':::warning{title="Beta"}'

    static boolean hasBetaAdmonition(String section) {
        section.contains(BETA_ADMONITION)
    }

    static List<String> betaFunctions() {
        (EXTENSION =~ /log\.warn1\("(\w+)\(\) is beta: its arguments and output may change in a minor release"\)/).collect { it[1] }
    }

    static List<String> exportedApi() {
        def beta = betaFunctions()
        NfUtilsExtension.declaredMethods
            .findAll { it.isAnnotationPresent(Function) }
            .collect { method ->
                def status = method.isAnnotationPresent(Deprecated) ? 'deprecated' : method.name in beta ? 'beta' : 'stable'
                "${status} ${method.name}(${method.parameterTypes*.simpleName.join(', ')}): ${method.returnType.simpleName}".toString()
            }
            .unique()
            .sort { it.split(' ', 2)[1] }
    }

    def 'the exported functions match src/test/resources/public-api.txt'() {
        given:
        def recorded = SNAPSHOT.readLines().findAll { it && !it.startsWith('#') }
        def actual = exportedApi()

        expect: '''
            the recorded API equals the compiled one. When this fails on purpose, edit
            public-api.txt in the same change: a new function is `stable` or `beta`
            (ADR-0003); removing or changing a `stable` line breaks pipelines and needs a
            major release.
        '''
        (actual - recorded).collect { "+ $it" } + (recorded - actual).collect { "- $it" } == []
    }

    def 'beta function #name is marked in the docs and the changelog'() {
        expect: 'a docs section that names the function and opens with the beta admonition'
        USER_DOCS.any { doc ->
            doc.split(/(?m)^#{2,4} /).any { it.contains("${name}(") && hasBetaAdmonition(it) }
        }

        and: 'a changelog entry that starts with `Beta:` and names the function'
        CHANGELOG.readLines().any { it.startsWith('- Beta:') && it.contains("`${name}()`") }

        where:
        name << betaFunctions()
    }

    def 'a beta admonition in the docs belongs to a function that still warns'() {
        given:
        def beta = betaFunctions()
        def stale = USER_DOCS.collectMany { doc ->
            doc.split(/(?m)^#{2,4} /).findAll { hasBetaAdmonition(it) && !beta.any { name -> it.contains("${name}(") } }
                .collect { it.readLines().first() }
        }

        expect: 'promoting a function removes its admonition with its warning'
        stale == []
    }

    def 'the user docs use the markup the nf-core website renders'() {
        given: 'MkDocs admonitions and highlighted lines, which nf-co.re shows as plain text'
        def mkdocs = USER_DOCS.collectMany { doc ->
            doc.readLines().findAll { it ==~ /\s*!!! .*/ || it ==~ /\s*```.*hl_lines=.*/ }
        }

        expect: 'admonitions written as :::note{title="..."} and highlighted lines as {3,10-11}'
        mkdocs == []
    }

    def 'every exported function is named in the user docs'() {
        given:
        def names = exportedApi().collect { it.split(' ')[1].takeWhile { it != '(' } }.unique()

        expect:
        names.findAll { name -> !USER_DOCS.any { it.contains("${name}(") || it.contains("`${name}`") } } == []
    }
}

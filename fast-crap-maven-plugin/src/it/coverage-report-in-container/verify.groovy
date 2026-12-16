def runs = new File(basedir, 'build.log').text.split(/(?=\[INFO\] Scanning for projects)/)
        .findAll { it.startsWith('[INFO] Scanning for projects') }
def refusal = { String run, String message ->
    run.readLines().any {
        it ==~ /^\[ERROR\] Failed to execute goal tech\.konnek\.fast-crap:fast-crap-maven-plugin:\S+:check \(default\) on project coverage-report-in-container: \Q${message}\E -> \[Help 1\]$/
    }
}
def cobertura = '[WARNING] fast-crap: coverage/cobertura-coverage.xml is a Cobertura report, which has no ' +
        'statements; its files are scored by line coverage'

assert runs.size() == 6

def notFound = 'fast-crap: coverage/coverage-final.json names /does-not-exist/app/src/cart.js, which does not ' +
        'exist; give sources <dir> when the tests ran elsewhere'
assert runs[0].contains('BUILD FAILURE')
assert refusal(runs[0], notFound)
assert runs[1].contains('BUILD FAILURE')
assert refusal(runs[1], notFound)

assert runs[2].contains('BUILD SUCCESS')
assert runs[2].contains('Scored 9 methods: 0 above the threshold (0.0%), highest 12.0, CRAP load 0.0')

assert runs[3].contains('BUILD SUCCESS')
assert runs[3].readLines().contains(cobertura)

assert runs[4].contains('BUILD SUCCESS')
assert !runs[4].contains('is a Cobertura report')

assert runs[5].contains('BUILD FAILURE')
assert runs[5].readLines().contains(cobertura)
assert refusal(runs[5], 'fast-crap: no functions to score in coverage/cobertura-coverage.xml')

def runs = new File(basedir, 'build.log').text.split(/(?=\[INFO\] Scanning for projects)/)
        .findAll { it.startsWith('[INFO] Scanning for projects') }

assert runs.size() == 2

def refused = runs[0].readLines()
assert runs[0].contains('BUILD FAILURE')
assert refused.any {
    it =~ /^\[ERROR\] Failed to execute goal tech\.konnek\.fast-crap:fast-crap-maven-plugin:\S+:check \(default\) on project coverage-report-missing: fast-crap: coverage report coverage\/coverage-final\.json does not exist/
}
assert runs[0].contains('MojoExecutionException')
assert !refused.any { it.startsWith('[ERROR]') && it.contains(basedir.path) }

assert runs[1].contains('BUILD SUCCESS')
assert runs[1].readLines().contains('[WARNING] fast-crap: no coverage report at coverage/coverage-final.json; execution skipped')
assert !runs[1].contains('Scored')

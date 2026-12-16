def log = new File(basedir, 'build.log').text

assert log.contains('BUILD FAILURE')
assert log.readLines().any {
    it =~ /^\[ERROR\] Failed to execute goal tech\.konnek\.fast-crap:fast-crap-maven-plugin:\S+:check \(default\) on project missing-coverage-unknown: fast-crap: missingCoverage must be uncovered or skip, got 'never' -> \[Help 1\]$/
}
assert !log.contains('No enum constant')

def log = new File(basedir, 'build.log').text

assert log.contains('BUILD FAILURE')
assert log.contains("fast-crap: missingCoverage must be uncovered or skip, got 'never'")

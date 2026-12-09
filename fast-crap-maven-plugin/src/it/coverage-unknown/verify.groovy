def log = new File(basedir, 'build.log').text

assert log.contains('BUILD FAILURE')
assert log.contains("fast-crap: coverage must be instruction, line or branch, got 'lines'")

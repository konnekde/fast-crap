def log = new File(basedir, 'build.log').text

assert log.contains('BUILD FAILURE')
assert log.contains('Scored 4 methods: 1 above the threshold (25.0%), highest 42.0, CRAP load 6.2')
assert log =~ /42\.0\s+6\s+0\.0%\s+com\.example\.Orders#price\(int\)/
assert log.contains('FAILED: 1 methods above the threshold 30.0')

def log = new File(basedir, 'build.log').text

assert log.contains('BUILD FAILURE')
assert log.contains('coverage: branch, threshold: 2.0')
assert log =~ /2\.5\s+2\s+50\.0%\s+com\.example\.Calc#sign\(int\)/

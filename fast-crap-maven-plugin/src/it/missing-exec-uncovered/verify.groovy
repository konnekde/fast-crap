def log = new File(basedir, 'build.log').text

assert log.contains('BUILD FAILURE')
assert log =~ /6\.0\s+2\s+0\.0%\s+com\.example\.Calc#sign\(int\)/
assert log.contains('FAILED: 1 methods above the threshold 2.0')

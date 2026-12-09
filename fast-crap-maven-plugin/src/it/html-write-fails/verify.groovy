def log = new File(basedir, 'build.log').text

assert log.contains('BUILD FAILURE')
assert log.contains('OK: no method above the threshold 30.0')
assert log.contains('fast-crap: cannot write pom.xml/index.html (')
assert !log.contains('cannot write ' + basedir)

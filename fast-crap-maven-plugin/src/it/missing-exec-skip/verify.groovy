def log = new File(basedir, 'build.log').text

assert log.contains('BUILD SUCCESS')
assert log.contains('[WARNING] fast-crap: no coverage file at target/jacoco.exec; module skipped')
assert !log.contains('Scored')

def log = new File(basedir, 'build.log').text

assert log.contains('BUILD SUCCESS')
assert log.contains('[INFO] fast-crap: no classes in target/classes; module skipped')
assert !log.contains('[WARNING] fast-crap')

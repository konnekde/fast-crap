def log = new File(basedir, 'build.log').text

assert log.contains('BUILD FAILURE')
assert log =~ /The parameters 'threshold' for goal .*:report are missing or invalid/

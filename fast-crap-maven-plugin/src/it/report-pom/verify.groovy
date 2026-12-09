def log = new File(basedir, 'build.log').text

assert log.contains('BUILD SUCCESS')
assert log =~ /Skipping tech\.konnek\.fast-crap:fast-crap-maven-plugin:\S+:report report goal/
assert !log.contains('Scored')
assert !new File(basedir, 'target/reports/fast-crap/index.html').exists()

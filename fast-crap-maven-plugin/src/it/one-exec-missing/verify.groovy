def log = new File(basedir, 'build.log').text

assert log.contains('BUILD FAILURE')
assert log.contains('fast-crap: no coverage file at target/missing.exec')
assert log.contains('MojoExecutionException')

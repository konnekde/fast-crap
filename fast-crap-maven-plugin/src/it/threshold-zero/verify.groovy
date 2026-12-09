def log = new File(basedir, 'build.log').text

assert log.contains('BUILD FAILURE')
assert log.contains("fast-crap: threshold must be a number above 0, got '0'")
assert log.contains('MojoExecutionException')

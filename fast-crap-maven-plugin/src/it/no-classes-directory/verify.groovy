def runs = new File(basedir, 'build.log').text.split(/(?=\[INFO\] Scanning for projects)/)

assert runs.size() == 2
assert runs[0].contains('BUILD SUCCESS')
assert runs[0].contains('[INFO] fast-crap: no classes in target/classes; module skipped')
assert runs[1].contains('BUILD FAILURE')
assert runs[1].contains('fast-crap: no class files at target/missing-classes')
assert runs[1].contains('MojoExecutionException')

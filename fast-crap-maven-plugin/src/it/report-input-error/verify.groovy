def runs = new File(basedir, 'build.log').text.split(/(?=\[INFO\] Scanning for projects)/)

assert runs.size() == 2
assert runs[0].contains('BUILD SUCCESS')
assert runs[1].contains('BUILD FAILURE')
assert runs[1].contains('fast-crap: target/jacoco.exec was recorded against a different build of com.example.Greeter; run the tests again, then fast-crap')
assert runs[1].readLines().findAll { it.startsWith('[ERROR]') }.every { !it.contains(basedir.path) }

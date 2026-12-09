def runs = new File(basedir, 'build.log').text.split(/(?=\[INFO\] Scanning for projects)/)

assert runs.size() == 2
assert runs[0].contains('BUILD FAILURE')
assert runs[0] =~ /6\.0\s+2\s+0\.0%\s+com\.example\.Calc#sign\(int\)/
assert runs[1].contains('BUILD SUCCESS')
assert runs[1].contains('[WARNING] fast-crap: no coverage file at target/first.exec, target/second.exec; module skipped')

def lines = new File(basedir, 'build.log').readLines()
def afterHeader = { String module ->
    lines.dropWhile { !(it =~ /fast-crap:.*:check \(default\) @ ${module} ---/) }.drop(1)
            .takeWhile { !(it =~ /^\[INFO\] -{5,}/) }
            .findAll { it.trim() != '[INFO]' }
}

assert lines.any { it.contains('BUILD SUCCESS') }
assert lines.any { it =~ /fast-crap:.*:check \(default\) @ pom-packaging ---/ }
assert afterHeader('pom-packaging').isEmpty()
assert afterHeader('child').any { it.contains('Scored 2 methods: 0 above the threshold (0.0%), highest 1.0, CRAP load 0.0') }

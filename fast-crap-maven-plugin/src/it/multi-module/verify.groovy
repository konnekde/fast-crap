def lines = new File(basedir, 'build.log').readLines()
def checkHeaders = lines.findAll { it =~ /fast-crap:.*:check \(default\) @ / }
def afterHeader = { String module ->
    lines.dropWhile { !(it =~ /fast-crap:.*:check \(default\) @ ${module} ---/) }.drop(1)
            .takeWhile { !(it =~ /^\[INFO\] -{5,}/) }
}

assert lines.any { it.contains('BUILD FAILURE') }
assert checkHeaders.size() == 2
assert !checkHeaders.any { it.contains('@ first ---') }

def second = afterHeader('second')
assert second.any { it =~ /42\.0\s+6\s+0\.0%\s+com\.example\.Orders#price\(int\)/ }
assert second.any { it =~ /42\.0\s+6\s+0\.0%\s+com\.example\.Invoices#total\(int\)/ }
assert second.any { it.contains('Scored 8 methods: 2 above the threshold (25.0%), highest 42.0, CRAP load 12.4') }
assert second.any { it.contains('FAILED: 2 methods above the threshold 30.0') }

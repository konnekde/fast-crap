def log = new File(basedir, 'build.log').text

assert log.contains('BUILD FAILURE')
assert log =~ /42\.0\s+6\s+0\.0%\s+com\.example\.Orders#price\(int\)/
assert log.contains('FAILED: 1 methods above the threshold 30.0')
assert log.contains('MojoFailureException')

def html = new File(basedir, 'target/reports/fast-crap/index.html')
assert html.exists()
assert html.text.contains('com.example.Orders#price(int)')
assert log.contains('HTML report: target/reports/fast-crap/index.html')

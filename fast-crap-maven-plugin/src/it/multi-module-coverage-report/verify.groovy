def lines = new File(basedir, 'build.log').readLines()
def frontend = lines.dropWhile { !(it =~ /fast-crap:.*:check \(default\) @ frontend ---/) }.drop(1)
        .takeWhile { !(it =~ /^\[INFO\] ---/) }

assert lines.any { it.contains('BUILD FAILURE') }
assert frontend.any { it.contains('Scored 7 methods: 1 above the threshold (14.3%), highest 12.0, CRAP load 3.6') }
assert frontend.any { it =~ /12\.0\s+3\s+0\.0%\s+src\/cart\.js#Cart\.describe/ }
assert !frontend.any { it.contains('frontend/src') }

def html = new File(basedir, 'frontend/target/reports/fast-crap/index.html').text
assert html.contains('src/cart.js#Cart.describe')
assert !html.contains('frontend/src')

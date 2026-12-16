def lines = new File(basedir, 'build.log').readLines()
def afterHeader = { String execution ->
    lines.dropWhile { !(it =~ /fast-crap:.*:check \(${execution}\) @ two-targets ---/) }.drop(1)
            .takeWhile { !(it =~ /^\[INFO\] ---/) }
}

assert lines.any { it.contains('BUILD FAILURE') }

def java = afterHeader('default')
assert java.any { it.contains('OK: no method above the threshold 1000.0') }
assert !java.any { it.contains('src/cart.js') }

def frontend = afterHeader('frontend')
assert frontend.any { it.contains('Scored 9 methods: 1 above the threshold (11.1%), highest 12.0, CRAP load 3.6') }
assert lines.any {
    it =~ /^\[ERROR\] Failed to execute goal tech\.konnek\.fast-crap:fast-crap-maven-plugin:\S+:check \(frontend\) on project two-targets: FAILED: 1 methods above the threshold 5\.0/
}

def frontendPage = new File(basedir, 'target/reports/fast-crap-frontend/index.html').text
assert frontendPage.contains('<tr class="above"><td>12.0</td><td>3</td><td>0.0%</td><td>src/cart.js#Cart.describe</td></tr>')
assert !frontendPage.contains('com.example.')

def javaPage = new File(basedir, 'target/reports/fast-crap/index.html').text
assert javaPage.contains('com.example.Greeter#hello()')
assert !javaPage.contains('src/cart.js')

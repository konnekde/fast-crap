def log = new File(basedir, 'build.log').text

assert log.contains('BUILD SUCCESS')
assert log.contains('REPORT ONLY: 1 methods above the threshold 30.0; the build is not failed')
assert !log.contains('FAILED:')

def html = new File(basedir, 'target/reports/fast-crap/index.html')
assert html.exists()
assert html.text.contains('<tr class="above"><td>42.0</td><td>6</td><td>0.0%</td><td>com.example.Orders#price(int)</td></tr>')

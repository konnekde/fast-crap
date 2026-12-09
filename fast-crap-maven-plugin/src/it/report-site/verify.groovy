def log = new File(basedir, 'build.log').text

assert log.contains('BUILD SUCCESS')

def page = new File(basedir, 'target/site/fast-crap/index.html')
assert page.exists()
assert page.text.contains('<tr class="above"><td>42.0</td><td>6</td><td>0.0%</td><td>com.example.Orders#price(int)</td></tr>')

def reports = new File(basedir, 'target/site/project-reports.html')
assert reports.exists()
assert reports.text.contains('href="fast-crap/index.html"')

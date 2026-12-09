def log = new File(basedir, 'build.log').text

assert log.contains('BUILD SUCCESS')
assert log.contains('Scored 2 methods: 0 above the threshold (0.0%), highest 1.0, CRAP load 0.0')
assert !log.contains('com.example.Orders')

def html = new File(basedir, 'target/reports/fast-crap/index.html')
assert html.exists()
assert !html.text.contains('com.example.Orders')

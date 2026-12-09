def log = new File(basedir, 'build.log').text

assert log.contains('BUILD SUCCESS')
assert log.contains("fast-crap ${projectVersion} -- coverage: instruction, threshold: 30.0")
assert log.contains('Scored 2 methods: 0 above the threshold (0.0%), highest 1.0, CRAP load 0.0')
assert log.contains('OK: no method above the threshold 30.0')

def json = new File(basedir, 'target/reports/fast-crap/scores.json')
assert json.isFile()
assert json.text.contains('"display_name": "com.example.Greeter#hello()"')

def xml = new File(basedir, 'target/reports/fast-crap/report.xml')
assert xml.isFile()
assert xml.text.contains('<project>check-passes</project>')
assert xml.text.contains('<fullMethod>hello()</fullMethod>')

def frontend = new File(basedir, 'frontend')
def template = new File(frontend, 'coverage/coverage-final.json.template')
new File(frontend, 'coverage/coverage-final.json').text = template.text.replace('${root}', frontend.absolutePath)
return true

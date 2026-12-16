def template = new File(basedir, 'coverage/coverage-final.json.template')
new File(basedir, 'coverage/coverage-final.json').text = template.text.replace('${root}', basedir.absolutePath)
return true

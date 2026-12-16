def template = new File(basedir, 'coverage/coverage-final.json.template')
new File(basedir, 'coverage/coverage-final.json').text = template.text.replace('${root}', basedir.absolutePath)
new File(basedir, 'coverage/container.json').text = template.text.replace('${root}', '/does-not-exist/app')
return true

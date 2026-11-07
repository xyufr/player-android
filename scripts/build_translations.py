"""Generate localized upload pages from the Chinese template and shared UI dictionary."""
import json,re,html
from pathlib import Path
assets=Path(__file__).resolve().parents[1]/'app/src/main/assets'
dictionary=json.loads((assets/'translations.json').read_text())
source=(assets/'upload.html').read_text()
for language in ('en','fr'):
    head,script=source.split('<script>',1)
    def translate(key):
        if key not in dictionary:raise ValueError('Missing translation: '+key)
        return dictionary[key][language]
    head=re.sub(r'>([^<>]*[\u4e00-\u9fff][^<>]*)<',lambda m:'>'+html.escape(translate(m[1]))+'<',head)
    head=re.sub(r'="([^"<>]*[\u4e00-\u9fff][^"<>]*)"',lambda m:'="'+html.escape(translate(m[1]),quote=True)+'"',head)
    head=head.replace('lang="zh-CN"',f'lang="{language}"')
    script=re.sub(r"'(?:[^'\\]|\\.)*'|\"(?:[^\"\\]|\\.)*\"",lambda m:json.dumps(translate(m[0][1:-1]),ensure_ascii=False) if re.search('[\u4e00-\u9fff]',m[0]) else m[0],script)
    (assets/f'upload-{language}.html').write_text(head+'<script>'+script)
print('Generated English and French upload pages')

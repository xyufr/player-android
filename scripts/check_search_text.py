"""Check Android and all localized Web search folding with the same regressions."""
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
CASES = [
    ('Évidemment', 'evidemment', True),
    ('E\u0301videmment', 'evidemment', True),
    ('evidemment', 'ÉVIDEMMENT', True),
    ('Évidemment', ' E\u0301VIDEMMENT ', True),
    ('Une chanson — Évidemment', 'evidem', True),
    ('Cœur de pirate', 'coeur', True),
    ('CŒUR DE PIRATE', 'cœur', True),
    ('Lætitia', 'laetitia', True),
    ('François', 'francois', True),
    ('Où êtes-vous ? À bientôt', 'ou etes', True),
    ('Noël, déjà l’été', 'noel', True),
    ('Chloë', 'chloe', True),
    ('你好，世界', '你好', True),
    ('Évidemment', 'different', False),
    ('', 'evidemment', False),
    ('Évidemment', '', True),
]

with tempfile.TemporaryDirectory(prefix='xyu-search-') as directory:
    temp = Path(directory)
    checks = '\n'.join(
        'if(SearchText.normalize(%s).contains(SearchText.normalize(%s)) != %s) throw new AssertionError("case %d");'
        % (json.dumps(text, ensure_ascii=False), json.dumps(query, ensure_ascii=False), str(expected).lower(), index)
        for index, (text, query, expected) in enumerate(CASES)
    )
    runner = temp / 'SearchTextCheck.java'
    runner.write_text('package com.xyu.music; public class SearchTextCheck {public static void main(String[] args){'
                      + checks + 'System.out.println("Android search: 16 checks passed");}}')
    java_home = os.environ.get('JAVA_HOME')
    javac = str(Path(java_home) / 'bin/javac') if java_home else 'javac'
    java = str(Path(java_home) / 'bin/java') if java_home else 'java'
    subprocess.run([javac, '-encoding', 'UTF-8', '-d', str(temp),
                    str(ROOT / 'app/src/main/java/com/xyu/music/SearchText.java'), str(runner)], check=True)
    subprocess.run([java, '-cp', str(temp), 'com.xyu.music.SearchTextCheck'], check=True)
    for page in sorted((ROOT / 'app/src/main/assets').glob('upload*.html')):
        source = page.read_text().split('<script>', 1)[1].split('</script>', 1)[0]
        script = temp / (page.stem + '.js')
        script.write_text(source)
        subprocess.run(['node', '--check', str(script)], check=True)
        helper = re.search(r'^function searchText\(text\).*$', source, re.MULTILINE).group(0)
        script.write_text(helper + '\nconst cases=' + json.dumps(CASES, ensure_ascii=False)
                          + ';for(const [text,query,expected] of cases){'
                          + 'if(searchText(text).includes(searchText(query))!==expected)throw new Error(JSON.stringify({text,query}));}'
                          + '\nconsole.log(' + json.dumps(page.name + ': 16 checks passed') + ');')
        subprocess.run(['node', str(script)], check=True)

"""Reads group:artifact:version lines and prints Markdown rows with each library's license from its POM (following
parent POMs) in the Gradle cache. Used by scripts/list-licenses.sh."""
import glob
import os
import sys
import xml.etree.ElementTree as ET

CACHE = os.path.expanduser('~/.gradle/caches/modules-2/files-2.1')
SHORT = [('apache', 'Apache-2.0'), ('mit-0', 'MIT-0'), ('mit', 'MIT'), ('bsd', 'BSD-3-Clause'),
         ('eclipse distribution', 'EDL-1.0'), ('edl', 'EDL-1.0'), ('eclipse public license - v 1.0', 'EPL-1.0'),
         ('eclipse public license', 'EPL-2.0'), ('epl 2.0', 'EPL-2.0'), ('gpl2 w/ cpe', 'GPL-2.0 with Classpath'),
         ('lesser general public', 'LGPL-2.1')]


def short(name):
    lower = name.lower()
    return next((code for key, code in SHORT if key in lower), name)


def read(group, artifact, version, depth=0):
    poms = glob.glob(f'{CACHE}/{group}/{artifact}/{version}/*/*.pom')
    if not poms or depth > 6:
        return []
    root = ET.parse(poms[0]).getroot()
    ns = root.tag[1:].split('}')[0] if root.tag.startswith('{') else ''
    q = (lambda tag: f'{{{ns}}}{tag}') if ns else (lambda tag: tag)
    names = [el.findtext(q('name')) for el in root.findall(f"{q('licenses')}/{q('license')}")]
    names = [n.strip() for n in names if n and n.strip()]
    if names:
        return names
    parent = root.find(q('parent'))
    if parent is None:
        return []
    return read(parent.findtext(q('groupId')), parent.findtext(q('artifactId')), parent.findtext(q('version')), depth + 1)


for line in sys.stdin:
    group, artifact, version = line.strip().split(':')[:3]
    licenses = sorted({short(n) for n in read(group, artifact, version)}) or ['(POM에 없음, 직접 확인)']
    print(f'| {group}:{artifact} | {version} | {", ".join(licenses)} |')

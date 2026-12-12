"""Uploads every tested PlaceFPS jar to Modrinth as its own version (one per loader + Minecraft version)."""
import json, os, pathlib, re, sys, urllib.request, uuid

API = 'https://api.modrinth.com/v2'
UA = 'ZeroCase569292/PlaceFPS (github.com/ZeroCase569292/PlaceFPS)'
FABRIC_API = 'P7dR8mSH'
token, project = os.environ['MODRINTH_TOKEN'], os.environ['PROJECT_ID']
vtype = os.environ.get('VERSION_TYPE', 'release')
changelog = pathlib.Path('CHANGELOG.md').read_text(encoding='utf-8') if pathlib.Path('CHANGELOG.md').exists() else ''

def existing_numbers():
    req = urllib.request.Request(f'{API}/project/{project}/version', headers={'User-Agent': UA, 'Authorization': token})
    with urllib.request.urlopen(req) as r:
        return {v['version_number'] for v in json.load(r)}

def upload(jar: pathlib.Path, loader: str, mc: str, number: str):
    data = {
        'name': f'PlaceFPS {number.split("+")[0]} for {loader.capitalize() if loader != "neoforge" else "NeoForge"} {mc}',
        'version_number': number,
        'changelog': changelog,
        'dependencies': [{'project_id': FABRIC_API, 'dependency_type': 'required'}] if loader == 'fabric' else [],
        'game_versions': [mc],
        'version_type': vtype,
        'loaders': [loader],
        'featured': mc == '26.3',
        'status': 'listed',
        'project_id': project,
        'file_parts': ['file'],
        'primary_file': 'file',
    }
    b = uuid.uuid4().hex
    body = (f'--{b}\r\nContent-Disposition: form-data; name="data"\r\nContent-Type: application/json\r\n\r\n'
            + json.dumps(data) + f'\r\n--{b}\r\nContent-Disposition: form-data; name="file"; filename="{jar.name}"\r\n'
            'Content-Type: application/java-archive\r\n\r\n').encode() + jar.read_bytes() + f'\r\n--{b}--\r\n'.encode()
    req = urllib.request.Request(f'{API}/version', data=body, method='POST', headers={
        'User-Agent': UA, 'Authorization': token, 'Content-Type': f'multipart/form-data; boundary={b}'})
    with urllib.request.urlopen(req) as r:
        print('published', number, r.status)

done = existing_numbers()
jars = sorted(pathlib.Path(sys.argv[1]).rglob('*.jar'))
if not jars: sys.exit('no jars found')
for jar in jars:
    m = re.fullmatch(r'placefps-(.+)\+(fabric|forge|neoforge)-(.+)\.jar', jar.name)
    if not m or jar.name.endswith('-sources.jar'):
        continue
    number = f'{m.group(1)}+{m.group(2)}-{m.group(3)}'
    if number in done:
        print('already on Modrinth, skipping', number)
        continue
    upload(jar, m.group(2), m.group(3), number)

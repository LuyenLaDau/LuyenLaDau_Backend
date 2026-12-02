"""Start the existing local Judge0 stack without removing persistent data.

Missing credentials are generated into the ignored backend .env. For an existing
local PostgreSQL volume, back up Judge0 and align its role password via the local
container socket before recreating services. Secret values are never printed.
"""
from pathlib import Path
import http.client
import json
import os
import secrets
import subprocess
import time
import urllib.error
import urllib.request
from dotenv import dotenv_values

root = Path(__file__).resolve().parents[1]
env_file = root / '.env'
if not env_file.exists():
    raise SystemExit('Backend .env is required; no services changed.')
values = dotenv_values(env_file)
changes = {}
for key, minimum in [('JUDGE0_AUTH_TOKEN', 32), ('JUDGE0_POSTGRES_PASSWORD', 24), ('JUDGE0_REDIS_PASSWORD', 24)]:
    if len(values.get(key) or '') < minimum:
        changes[key] = secrets.token_urlsafe(36)
values.update(changes)
project = 'luyenladau_backend'

inspect = subprocess.run(['docker', 'inspect', 'judge0-db'], capture_output=True)
if inspect.returncode == 0:
    database = json.loads(inspect.stdout)[0]
    project = database['Config'].get('Labels', {}).get('com.docker.compose.project')
    if project not in {'luyenladau_backend', 'lld-local'}:
        raise SystemExit('Unexpected Judge0 database project; no services changed.')
    volumes = [mount.get('Name') for mount in database['Mounts'] if mount['Destination'] == '/var/lib/postgresql/data']
    if volumes != [project + '_judge0-postgres-data']:
        raise SystemExit('Unexpected Judge0 data volume; no services changed.')
    if database['State']['Status'] != 'running':
        subprocess.run(['docker', 'start', 'judge0-db'], check=True, capture_output=True)
    for attempt in range(60):
        ready = subprocess.run(['docker', 'exec', 'judge0-db', 'pg_isready', '-U', 'judge0', '-d', 'judge0'], capture_output=True)
        if ready.returncode == 0: break
        time.sleep(.5)
    else: raise SystemExit('Existing Judge0 database did not become ready.')
    backup_dir = root.parent / 'review' / 'judge0-backups'
    backup_dir.mkdir(parents=True, exist_ok=True)
    backup = backup_dir / ('judge0-' + time.strftime('%Y%m%dT%H%M%SZ', time.gmtime()) + '-' + secrets.token_hex(4) + '.dump')
    with os.fdopen(os.open(backup, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), 'wb') as output:
        subprocess.run(['docker', 'exec', 'judge0-db', 'pg_dump', '-U', 'judge0', '-d', 'judge0', '-Fc'], stdout=output, check=True)
    assert backup.stat().st_size > 0
    password = values['JUDGE0_POSTGRES_PASSWORD'].replace("'", "''")
    sql = "ALTER ROLE judge0 WITH PASSWORD '" + password + "';\n"
    subprocess.run(['docker', 'exec', '-i', 'judge0-db', 'psql', '-v', 'ON_ERROR_STOP=1', '-U', 'judge0', '-d', 'judge0'],
                   input=sql.encode(), capture_output=True, check=True)
    print('Existing Judge0 database backed up to ' + str(backup))

if changes:
    raw = env_file.read_bytes()
    newline = '\r\n' if b'\r\n' in raw else '\n'
    lines = raw.decode('utf-8').splitlines()
    pending = dict(changes)
    for index, line in enumerate(lines):
        key = line.split('=', 1)[0].strip()
        if '=' in line and key in changes and not line.lstrip().startswith('#'):
            lines[index] = key + '=' + changes[key]
            pending.pop(key, None)
    lines.extend(key + '=' + value for key, value in pending.items())
    temporary = env_file.with_name('.env.judge0-' + secrets.token_hex(4))
    with os.fdopen(os.open(temporary, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), 'wb') as output:
        output.write((newline.join(lines) + newline).encode('utf-8'))
    os.replace(temporary, env_file)
    print('Missing local Judge0 credentials configured; unrelated settings retained.')

env = dict(os.environ)
env.update({key: values[key] for key in ['JUDGE0_AUTH_TOKEN', 'JUDGE0_POSTGRES_PASSWORD', 'JUDGE0_REDIS_PASSWORD']})
cgroup_version = subprocess.check_output(['docker', 'info', '--format', '{{.CgroupVersion}}'], text=True).strip()
compose = ['docker', 'compose', '-p', project, '-f', 'docker-compose.judge0.yml']
if cgroup_version == '2':
    compose += ['-f', 'docker-compose.judge0-cgroup2.yml']
subprocess.run(compose + ['up', '-d', '--build', '--wait', '--wait-timeout', '120'],
               cwd=root, env=env, check=True)
deadline = time.monotonic() + 90
while True:
    try:
        request = urllib.request.Request('http://127.0.0.1:2358/system_info', headers={'X-Auth-Token': values['JUDGE0_AUTH_TOKEN']})
        with urllib.request.urlopen(request, timeout=5) as response:
            assert response.status == 200
        break
    except (urllib.error.URLError, http.client.HTTPException, OSError):
        if time.monotonic() >= deadline: raise SystemExit('Judge0 API did not become ready; inspect service logs.')
        time.sleep(1)
subprocess.run([os.sys.executable, str(root / 'scripts' / 'check-local-judge0.py')], cwd=root, check=True)
print('Local Judge0 authenticated API and sandbox checks passed; data volumes retained.')

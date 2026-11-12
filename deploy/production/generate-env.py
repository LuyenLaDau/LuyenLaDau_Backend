"""Generate NEW deployment secrets without reading or replacing any existing .env."""
from pathlib import Path
import argparse, base64, re, secrets, os

parser = argparse.ArgumentParser()
parser.add_argument('--domain', required=True)
parser.add_argument('--admin-email', required=True)
args = parser.parse_args()
if not re.fullmatch(r'[a-zA-Z0-9.-]+', args.domain) or '.' not in args.domain:
    parser.error('Provide a domain name without protocol, path or port')
if not re.fullmatch(r'[^\s@]+@[^\s@]+\.[^\s@]+', args.admin_email):
    parser.error('Provide a valid administrator email')
root = Path(__file__).resolve().parent
destination = root / '.env.production'
password_file = root / 'secrets/admin-password'
if destination.exists() or password_file.exists():
    raise SystemExit('Existing configuration found. No files were changed.')
values = {}
for key in ['DB_ROOT_PASSWORD', 'DB_MIGRATION_PASSWORD', 'DB_RUNTIME_PASSWORD', 'REDIS_PASSWORD', 'RABBITMQ_PASSWORD', 'INTERNAL_API_KEY', 'JUDGE0_AUTH_TOKEN', 'JUDGE0_POSTGRES_PASSWORD', 'JUDGE0_REDIS_PASSWORD']:
    values[key] = secrets.token_urlsafe(36)
values.update(APP_DOMAIN=args.domain, ADMIN_BOOTSTRAP_EMAIL=args.admin_email, ADMIN_BOOTSTRAP_ENABLED='true',
              JWT_SECRET=base64.b64encode(secrets.token_bytes(48)).decode())
template = (root / '.env.production.example').read_text(encoding='utf-8').splitlines()
content = '\n'.join(line.split('=', 1)[0] + '=' + values[line.split('=', 1)[0]] if '=' in line and line.split('=', 1)[0] in values else line for line in template) + '\n'
password_file.parent.mkdir(parents=True, exist_ok=True)
os.umask(0o077)
with password_file.open('x', encoding='utf-8') as output:
    output.write(secrets.token_urlsafe(24))
if os.name == 'posix':
    # The application runs as 10001:10001. File-backed Compose secrets retain
    # host permissions; do not make the bootstrap password world-readable.
    try:
        os.chown(password_file, -1, 10001)
        password_file.chmod(0o640)
    except PermissionError:
        print('Before starting: sudo chgrp 10001 secrets/admin-password && sudo chmod 640 secrets/admin-password')
with destination.open('x', encoding='utf-8') as output:
    output.write(content)
print('Created deployment configuration and bootstrap password file. No secret values were printed.')
print('Fill the AI model/API key, private Judge0 address, SMTP and Google settings before starting the stack.')

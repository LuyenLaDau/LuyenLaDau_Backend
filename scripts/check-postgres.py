"""Test migrations on a disposable database; never read application .env files."""
from pathlib import Path
import json, secrets, shutil, subprocess, tempfile, time, uuid

repository = Path(__file__).resolve().parents[1]
name = 'lld-migration-check-' + uuid.uuid4().hex[:12]
password = secrets.token_hex(24)

def run(args, **kwargs):
    return subprocess.run(args, capture_output=True, **kwargs)

started = run(['docker', 'run', '-d', '--rm', '--name', name,
               '-e', 'POSTGRES_USER=review', '-e', 'POSTGRES_PASSWORD=' + password,
               '-e', 'POSTGRES_DB=review', '-p', '127.0.0.1::5432',
               'pgvector/pgvector:pg16', 'postgres', '-c', 'lld.disposable=admin-review'])
if started.returncode:
    raise SystemExit(started.stderr.decode(errors='replace').replace(password, '[redacted]'))
try:
    for _ in range(60):
        if run(['docker', 'exec', name, 'pg_isready', '-U', 'review']).returncode == 0:
            break
        time.sleep(.5)
    else:
        raise RuntimeError('Disposable database did not start')
    port = run(['docker', 'port', name, '5432']).stdout.decode().strip().split(':')[-1]
    with tempfile.TemporaryDirectory(prefix='lld-migration-tests-') as temporary:
        work = Path(temporary)
        shutil.copy2(repository / 'pom.xml', work / 'pom.xml')
        shutil.copytree(repository / 'src', work / 'src')
        maven = shutil.which('mvn.cmd') or shutil.which('mvn')
        if not maven:
            raise RuntimeError('Maven is required on PATH')
        result = run([maven, '-B', 'test',
                      '-Dtest=ProductionMigrationTest,AdminPostgresPersistenceTest,AccountPostgresPersistenceTest,SchemaFixRunnerPostgresTest,ContentSchemaUpdatePostgresTest,UsernameUniquenessPostgresTest,SingleAdministratorPostgresTest,AdminAnalyticsPostgresTest,AiPolicyMigrationPostgresTest,ProblemCatalogPostgresTest',
                      '-Dadmin.pg.url=jdbc:postgresql://127.0.0.1:' + port + '/review',
                      '-Dadmin.pg.password=' + password], cwd=work)
        reports = repository / 'target/postgres-reports'
        reports.mkdir(parents=True, exist_ok=True)
        # Surefire XML contains system properties. Redact the disposable password.
        for report in (work / 'target/surefire-reports').glob('*'):
            if report.is_file():
                (reports / report.name).write_bytes(report.read_bytes().replace(password.encode(), b'[disposable credential]'))
        output = (result.stdout + result.stderr).decode(errors='replace').replace(password, '[disposable credential]')
        (reports / 'maven.log').write_text(output, encoding='utf-8')
        print(json.dumps({'postgres_checks_exit': result.returncode, 'reports': str(reports)}))
        if result.returncode:
            print('\n'.join(line for line in output.splitlines() if '[ERROR]' in line)[-7000:])
        raise SystemExit(result.returncode)
finally:
    run(['docker', 'stop', name])

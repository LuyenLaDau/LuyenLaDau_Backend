"""Replace only Question Bank content, backing up affected rows before committing.

Requires psycopg2 and python-dotenv. Default: inspect only. --apply performs the
replacement explicitly requested for this project; never use TRUNCATE CASCADE.
"""
from pathlib import Path
import argparse
import hashlib
import json
import os
import re
import uuid
from datetime import datetime, timezone
from dotenv import dotenv_values
import psycopg2

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--apply', action='store_true')
parser.add_argument('--env-file', type=Path, default=root / '.env')
parser.add_argument('--backup-dir', type=Path, default=root.parent / 'review' / 'question-bank-backups')
args = parser.parse_args()
items = json.loads((root / 'src/main/resources/data/question-bank.vi.json').read_text(encoding='utf-8'))
assert len(items) == 40 and len({item['question'] for item in items}) == 40
for item in items:
    assert all(item.get(key) for key in ['category', 'level', 'question', 'answer', 'skills'])
    assert item['level'] in {'Junior', 'Mid', 'Senior'}
config = {**dotenv_values(args.env_file), **os.environ}
url = config.get('SPRING_DATASOURCE_URL', '')
if not url.startswith('jdbc:postgresql://'):
    raise SystemExit('Expected an explicit PostgreSQL application URL; no changes made.')
connection = psycopg2.connect(url.removeprefix('jdbc:'), user=config.get('SPRING_DATASOURCE_USERNAME'),
                            password=config.get('SPRING_DATASOURCE_PASSWORD'), connect_timeout=20)
try:
    with connection, connection.cursor() as cursor:
        cursor.execute('SELECT count(*) FROM question_bank')
        before = cursor.fetchone()[0]
        print(json.dumps({'current_questions': before, 'replacement_questions': len(items), 'apply': args.apply}))
        if args.apply:
            cursor.execute("SET LOCAL lock_timeout = '10s'")
            cursor.execute('LOCK TABLE question_bank IN ACCESS EXCLUSIVE MODE')
            cursor.execute("SELECT conrelid::regclass::text FROM pg_constraint WHERE confrelid='public.question_bank'::regclass")
            references = {row[0] for row in cursor.fetchall()}
            if references - {'saved_questions'}:
                raise RuntimeError('Unexpected referencing tables; replacement cancelled before deletion.')
            cursor.execute('SELECT row_to_json(q) FROM question_bank q ORDER BY id')
            backup = {'question_bank': [row[0] for row in cursor.fetchall()]}
            cursor.execute("SELECT to_regclass('public.saved_questions')")
            if cursor.fetchone()[0]:
                cursor.execute('LOCK TABLE saved_questions IN ACCESS EXCLUSIVE MODE')
                cursor.execute('SELECT row_to_json(s) FROM saved_questions s ORDER BY id')
                backup['saved_questions'] = [row[0] for row in cursor.fetchall()]
            args.backup_dir.mkdir(parents=True, exist_ok=True)
            backup_file = args.backup_dir / ('question-bank-' + datetime.now(timezone.utc).strftime('%Y%m%dT%H%M%SZ') + '-' + uuid.uuid4().hex[:8] + '.json')
            descriptor = os.open(backup_file, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
            with os.fdopen(descriptor, 'w', encoding='utf-8') as output:
                json.dump(backup, output, ensure_ascii=False, indent=2)
                output.flush(); os.fsync(output.fileno())
            # Only the question-bank tables are changed in this transaction.
            cursor.execute((root / 'src/main/resources/db/production/V4__saved_questions.sql').read_text(encoding='utf-8'))
            cursor.execute('DELETE FROM saved_questions')
            cursor.execute('DELETE FROM question_bank')
            for item in items:
                normalized = re.sub(r'\s+', ' ', item['question'].strip()).lower()
                fingerprint = hashlib.sha256(normalized.encode()).hexdigest()
                cursor.execute('''INSERT INTO question_bank
                    (id,category,domain,level,question,answer,skills,target_roles,status,version,fingerprint,created_at,updated_at)
                    VALUES (%s,%s,%s,%s,%s,%s,%s,%s,'PUBLISHED',0,%s,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)''',
                    (str(uuid.uuid4()), item['category'], 'Công nghệ thông tin', item['level'], item['question'], item['answer'],
                     '||'.join(item['skills']), 'Kỹ sư phần mềm', fingerprint))
            cursor.execute("INSERT INTO question_bank_seed_state(id) VALUES ('default-question-bank') ON CONFLICT DO NOTHING")
            cursor.execute('SELECT count(*),count(DISTINCT category) FROM question_bank')
            count, categories = cursor.fetchone()
            assert count == 40 and categories == 8
            print(json.dumps({'questions': count, 'categories': categories, 'backup': str(backup_file), 'old_questions_backed_up': len(backup['question_bank'])}))
finally:
    connection.close()

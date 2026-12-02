"""Exercise the real authenticated queue and sandbox; never print credentials."""
import json
import base64
from pathlib import Path
import time
import urllib.request
from dotenv import dotenv_values

env = dotenv_values(Path(__file__).resolve().parents[1] / '.env')
base = env.get('JUDGE0_API_URL', 'http://localhost:2358').rstrip('/')
headers = {'X-Auth-Token': env['JUDGE0_AUTH_TOKEN'], 'Content-Type': 'application/json'}

def request(path, data=None):
    body = json.dumps(data).encode() if data is not None else None
    with urllib.request.urlopen(urllib.request.Request(base + path, data=body, headers=headers), timeout=10) as response:
        return json.load(response)

cases = [
    ('python', 71, 'print(42)', '42\n', 3),
    ('cpp', 54, '#include <iostream>\nint main(){std::cout << 42;}', '42', 3),
    ('java', 62, 'public class Main { public static void main(String[] args) { System.out.println(42); } }', '42\n', 3),
    ('wrong-answer', 71, 'print(1)', '42', 4),
    ('compile-error', 54, 'this is not C++', '', 6),
    ('timeout', 71, 'while True: pass', '', 5),
]
failed = False
for name, language, source, expected, status in cases:
    queued = request('/submissions?wait=false&base64_encoded=true', {'language_id': language,
        'source_code': base64.b64encode(source.encode()).decode(),
        'expected_output': base64.b64encode(expected.encode()).decode(),
        'cpu_time_limit': 1, 'wall_time_limit': 5, 'memory_limit': 256000})
    deadline = time.monotonic() + 60
    while True:
        result = request('/submissions/' + queued['token'] + '?base64_encoded=true')
        if result['status']['id'] > 2:
            break
        if time.monotonic() > deadline:
            raise TimeoutError('Judge0 worker deadline exceeded')
        time.sleep(.25)
    passed = result['status']['id'] == status
    if status == 3:
        passed &= base64.b64decode(result.get('stdout') or '').decode().strip() == expected.strip()
        passed &= (result.get('memory') or 0) > 0
    failed |= not passed
    print(json.dumps({'test': name, 'passed': passed, 'status': result['status'],
                      'memory_kb': result.get('memory'), 'message': result.get('message') if not passed else None}), flush=True)
raise SystemExit(1 if failed else 0)

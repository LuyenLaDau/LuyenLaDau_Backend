"""Check SMTP TLS/login from backend .env without sending any email."""
from pathlib import Path
import smtplib
import ssl
from dotenv import dotenv_values

env = dotenv_values(Path(__file__).resolve().parents[1] / '.env', interpolate=False)
required = ('SMTP_HOST', 'SMTP_PORT', 'SMTP_USERNAME', 'SMTP_PASSWORD', 'SMTP_FROM')
if not all(env.get(key) for key in required):
    raise SystemExit('Missing SMTP configuration in backend .env.')
try:
    with smtplib.SMTP(env['SMTP_HOST'], int(env['SMTP_PORT']), timeout=15) as smtp:
        smtp.ehlo()
        smtp.starttls(context=ssl.create_default_context())
        smtp.ehlo()
        smtp.login(env['SMTP_USERNAME'], env['SMTP_PASSWORD'])
except Exception as error:
    raise SystemExit('SMTP check failed: ' + type(error).__name__)
print('SMTP TLS/authentication passed. No email sent.')

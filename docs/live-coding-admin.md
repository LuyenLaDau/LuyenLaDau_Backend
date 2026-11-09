# Live coding administration

The admin API accepts 1–60 seconds per test by default. The form reads the selected
engine's configured maximum from `GET /admin/problems/limits`; saving a larger value
returns HTTP 400 rather than silently changing the limit.

For self-hosted Judge0, apply the updated container settings with:

```powershell
docker compose -f docker-compose.judge0.yml up -d
```

`JUDGE0_MAX_CPU_TIME_LIMIT` defaults to 60 in both the application and Compose.
Judge0 requests include a wall limit of twice the CPU limit, up to 120 seconds.
When using an external Judge0 server, set this variable to the server's supported
maximum. Judge0's limit settings are documented in its
[configuration reference](https://github.com/judge0/judge0/blob/v1.13.1/judge0.conf).
For the Docker engine, `DOCKER_MAX_TIMEOUT` defaults to 60. Backend HTTP waits are
long enough for the configured execution budget; the browser cancels on navigation.

Problem initialization is tracked in the `problem_seed_state` table, created by
the existing Hibernate schema update. Defaults are loaded once into a fresh
database. Existing databases are adopted without replacing admin content or
restoring missing defaults. After initialization, deleting every problem does not
cause defaults to be re-created on restart. The known legacy Two Sum answer is
corrected only when its input and old answer match the original seed defect.

Creating a problem requires at least one supported language and one test case.
On update, omitted fields retain their values; empty strings clear optional
display metadata. Empty expected output is valid, while null is rejected.
Test order follows the submitted list and is numbered consecutively from one.

Regression checks:

```powershell
mvn test
```

In `LuyenLaDau_FrontEnd`, run `npm test` and `npm run build`.

Run/Submit currently execute synchronously through the selected execution engine.
RabbitMQ handles account email jobs; live coding does not require a broker.
Both Run and Submit require an authenticated, existing account and a language
enabled in that problem's `languages` configuration. Archived problems retain
their history but reject new executions. Invalid page/size parameters return 400.
Client IP comes from the servlet container's trusted proxy configuration.

Infrastructure diagnostics are logged on the server and return a generic error
to the client. Program compilation/runtime errors remain available for visible
tests; hidden inputs, outputs and diagnostics are redacted before persistence.
Changing the source or language while an execution is pending prevents its
late response from replacing results for the current draft; a completed Submit
still refreshes submission history.

For a real Judge0 integration check, start an isolated Judge0 instance, set
`IT_JUDGE0_AUTH_TOKEN` in the test process environment to its API token, then run:

```powershell
mvn "-Dtest=LiveCodingInfrastructureIT" "-Dit.judge0.url=http://localhost:2358" test
```

This test uses a separate H2 database, five languages, visible/hidden test cases,
custom stdin, ownership checks, archived problems and real execution verdicts.
It does not use the application's PostgreSQL data. The local Judge0 Compose
requires `JUDGE0_AUTH_TOKEN` (at least 32 characters), `JUDGE0_POSTGRES_PASSWORD`
and `JUDGE0_REDIS_PASSWORD` (at least 24 characters each). Existing database/Redis
volumes must use their current credentials; changing only `.env` does not rotate
passwords stored in those services.

To start the existing local Judge0 deployment with its current volumes:

```powershell
python scripts/start-local-judge0.py
docker compose -p luyenladau_backend -f docker-compose.judge0.yml ps
```

The helper requires `python-dotenv`. It generates missing local secrets in the
ignored `.env`, backs up an existing local Judge0 database under
`../review/judge0-backups/`, and aligns that database role's password before
recreating containers. It verifies the expected Compose project and data volume
before changing the local database. It never removes persistent volumes. The
authenticated Judge0 API remains available on `localhost:2358` after the command.

Older databases can have a `submissions_language_check` constraint that omits
`JAVASCRIPT`, even when JavaScript appears in the editor. Apply
`V5__submission_javascript.sql` through the production Flyway migrations (or an
explicit local schema upgrade) to widen the constraint without deleting history.
Hibernate's schema update does not reliably widen old enum CHECK constraints.

Judge0's explicit runtime statuses take precedence over compiler heuristics:
a Go panic stack trace containing `main.go:2` remains `RUNTIME_ERROR`. HTTP
authorization failures return JSON 403 directly so an error-page dispatch does
not turn a valid non-admin session into a 401 response.

New per-test results include their own `verdict`, including timeout, compile,
runtime and system errors. This field is optional when reading old history;
an unknown failed legacy test displays a generic failure rather than claiming
it was a wrong answer. The result history uses keyboard-accessible buttons.
On narrow screens, the session header wraps its controls and the statement and
editor stack vertically so Run/Submit remain reachable.

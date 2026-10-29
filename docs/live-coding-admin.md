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

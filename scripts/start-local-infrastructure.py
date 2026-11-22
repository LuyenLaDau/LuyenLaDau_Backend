"""Start only the local Redis, RabbitMQ, and Judge0 containers."""

import json
import os
from pathlib import Path
import secrets
import subprocess

from dotenv import dotenv_values


ROOT = Path(__file__).resolve().parents[1]
ENV_FILE = ROOT / ".env"
PROJECT = "lld-local"


def existing_service_env(service):
    result = subprocess.run(
        [
            "docker", "ps", "-aq",
            "--filter", f"label=com.docker.compose.project={PROJECT}",
            "--filter", f"label=com.docker.compose.service={service}",
        ],
        capture_output=True,
        text=True,
        check=True,
    )
    containers = result.stdout.split()
    if len(containers) > 1:
        raise SystemExit(f"Multiple existing {service} containers; inspect them before starting infrastructure.")
    if not containers:
        return None
    container = json.loads(subprocess.run(
        ["docker", "inspect", containers[0]], capture_output=True, text=True, check=True,
    ).stdout)[0]
    return dict(item.split("=", 1) for item in container["Config"]["Env"] if "=" in item)


def volume_exists(name):
    return subprocess.run(
        ["docker", "volume", "inspect", f"{PROJECT}_{name}"],
        stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
    ).returncode == 0


def write_env(updates):
    if not updates:
        return
    raw = ENV_FILE.read_bytes()
    newline = "\r\n" if b"\r\n" in raw else "\n"
    lines = raw.decode("utf-8").splitlines()
    remaining = dict(updates)
    for index, line in enumerate(lines):
        key = line.split("=", 1)[0].strip()
        if "=" in line and key in updates and not line.lstrip().startswith("#"):
            lines[index] = f"{key}={updates[key]}"
            remaining.pop(key)
    lines.extend(f"{key}={value}" for key, value in remaining.items())
    temporary = ENV_FILE.with_name(f".env.infrastructure-{secrets.token_hex(4)}")
    with os.fdopen(os.open(temporary, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), "wb") as output:
        output.write((newline.join(lines) + newline).encode("utf-8"))
    os.replace(temporary, ENV_FILE)
    print("Missing infrastructure credentials added to .env; values were not printed.")


def main():
    if not ENV_FILE.exists():
        raise SystemExit("Create .env from .env.example before starting infrastructure.")

    values = dotenv_values(ENV_FILE)
    updates = {}
    resolved = {}
    credentials = [
        ("JUDGE0_AUTH_TOKEN", "judge0-server", "AUTHN_TOKEN", None, 32),
        ("JUDGE0_POSTGRES_PASSWORD", "judge0-db", "POSTGRES_PASSWORD", "judge0-postgres-data", 24),
        ("JUDGE0_REDIS_PASSWORD", "judge0-redis", "REDIS_PASSWORD", "judge0-redis-data", 24),
        ("RABBITMQ_PASSWORD", "rabbitmq", "RABBITMQ_DEFAULT_PASS", "rabbitmq-data", 1),
    ]
    for key, service, container_key, volume, minimum in credentials:
        current = values.get(key) or ""
        old_env = existing_service_env(service)
        old = old_env.get(container_key, "") if old_env else ""
        if volume and old and current and old != current:
            raise SystemExit(f"{key} differs from the existing {service} container; credentials were not changed.")
        if not current:
            if old:
                current = old
            elif volume and volume_exists(volume):
                raise SystemExit(f"{volume} exists without a container to recover its credential; inspect it first.")
            else:
                current = secrets.token_urlsafe(36)
            updates[key] = current
        if len(current) < minimum:
            raise SystemExit(f"{key} must be at least {minimum} characters; credentials were not changed.")
        resolved[key] = current

    write_env(updates)
    compose_env = dict(os.environ)
    compose_env.update(resolved)
    subprocess.run(["docker", "compose", "-p", PROJECT, "config", "--quiet"], cwd=ROOT, env=compose_env, check=True)
    subprocess.run(
        ["docker", "compose", "-p", PROJECT, "up", "-d", "--wait", "--wait-timeout", "180"],
        cwd=ROOT, env=compose_env, check=True,
    )
    print("Infrastructure is running; start Spring Boot from your IDE.")


if __name__ == "__main__":
    main()

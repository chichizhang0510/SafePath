"""
Unified database config loader for the Python ETL scripts.

Priority (highest wins):
  1. Process environment variables (DB_HOST, DB_PORT, DB_USER, DB_PASSWORD, DB_NAME)
  2. db.properties, application.properties, and .env files
  3. Built-in defaults (DB_NAME=SafePath)

JDBC-style keys such as jdbc.username, jdbc.password, and jdbc.url are accepted
so Python can share the same files the Java app uses. An empty DB_PASSWORD is
kept as-is so local MySQL socket authentication can succeed.
"""

from __future__ import annotations

import os
import pathlib
import re
from typing import Dict, Iterable, Optional
from urllib.parse import urlparse

_DEFAULTS = {
    "DB_HOST": "localhost",
    "DB_PORT": "3306",
    "DB_USER": "root",
    "DB_PASSWORD": "",
    "DB_NAME": "SafePath",
}

_ENV_KEYS = ("DB_HOST", "DB_PORT", "DB_USER", "DB_PASSWORD", "DB_NAME")

_JDBC_MYSQL_RE = re.compile(
    r"^jdbc:mysql://(?P<host>[^:/?]+)(?::(?P<port>\d+))?/(?P<database>[^?]+)",
    re.IGNORECASE,
)


def _project_root() -> pathlib.Path:
    return pathlib.Path(__file__).parent.parent.resolve()


def _parse_properties_file(path: pathlib.Path) -> Dict[str, str]:
    config: Dict[str, str] = {}
    if not path.exists():
        return config
    try:
        with open(path, "r", encoding="utf-8") as handle:
            for raw_line in handle:
                line = raw_line.strip()
                if not line or line.startswith("#") or line.startswith("!"):
                    continue
                if "=" in line:
                    key, value = line.split("=", 1)
                elif ":" in line:
                    key, value = line.split(":", 1)
                else:
                    continue
                config[key.strip()] = value.strip()
    except OSError as exc:
        print(f"Warning: Could not read {path}: {exc}")
    return config


def _parse_jdbc_url(url: str) -> Dict[str, str]:
    parsed: Dict[str, str] = {}
    if not url:
        return parsed
    match = _JDBC_MYSQL_RE.match(url.strip())
    if match:
        parsed["DB_HOST"] = match.group("host")
        if match.group("port"):
            parsed["DB_PORT"] = match.group("port")
        parsed["DB_NAME"] = match.group("database")
        return parsed

    # Fallback for mysql:// URLs without the jdbc: prefix.
    try:
        uri = urlparse(url)
        if uri.hostname:
            parsed["DB_HOST"] = uri.hostname
        if uri.port:
            parsed["DB_PORT"] = str(uri.port)
        database = uri.path.lstrip("/")
        if database:
            parsed["DB_NAME"] = database
    except ValueError:
        pass
    return parsed


def _first_present(source: Dict[str, str], keys: Iterable[str]) -> Optional[str]:
    for key in keys:
        if key in source:
            return source[key]
    return None


def _config_from_mapping(source: Dict[str, str]) -> Dict[str, str]:
    mapped: Dict[str, str] = {}

    jdbc_url = _first_present(
        source,
        ("jdbc.url", "db.url", "spring.datasource.url", "JDBC_URL"),
    )
    if jdbc_url:
        mapped.update(_parse_jdbc_url(jdbc_url))

    host = _first_present(source, ("DB_HOST", "db.host", "jdbc.host"))
    if host is not None:
        mapped["DB_HOST"] = host

    port = _first_present(source, ("DB_PORT", "db.port", "jdbc.port"))
    if port is not None:
        mapped["DB_PORT"] = port

    user = _first_present(
        source,
        (
            "DB_USER",
            "db.user",
            "db.username",
            "jdbc.username",
            "jdbc.user",
            "spring.datasource.username",
        ),
    )
    if user is not None:
        mapped["DB_USER"] = user

    password = _first_present(
        source,
        (
            "DB_PASSWORD",
            "db.password",
            "jdbc.password",
            "spring.datasource.password",
        ),
    )
    if password is not None:
        mapped["DB_PASSWORD"] = password

    name = _first_present(
        source,
        ("DB_NAME", "db.name", "db.database", "jdbc.database"),
    )
    if name is not None:
        mapped["DB_NAME"] = name

    return mapped


def load_db_config_from_properties() -> Optional[dict]:
    """Read database configuration from db.properties, if present."""
    props = _parse_properties_file(_project_root() / "db.properties")
    return props or None


def _load_dotenv_file() -> Dict[str, str]:
    env_path = _project_root() / ".env"
    values = _parse_properties_file(env_path)
    # Also honor python-dotenv when it is installed, without overriding
    # variables that are already present in the process environment.
    try:
        from dotenv import dotenv_values

        dotenv_map = {
            key: value
            for key, value in dotenv_values(env_path).items()
            if value is not None
        }
        values.update(dotenv_map)
    except ImportError:
        pass
    return values


def get_db_config() -> dict:
    """
    Return DB_HOST, DB_PORT, DB_USER, DB_PASSWORD, and DB_NAME.

    File values fill in defaults; environment variables always override files,
    including an explicitly empty DB_PASSWORD.
    """
    config = dict(_DEFAULTS)
    root = _project_root()

    file_sources = (
        root / "src" / "main" / "resources" / "application.properties",
        root / "application.properties",
        root / "db.properties",
    )
    for path in file_sources:
        config.update(_config_from_mapping(_parse_properties_file(path)))

    config.update(_config_from_mapping(_load_dotenv_file()))

    for key in _ENV_KEYS:
        if key in os.environ:
            config[key] = os.environ[key]

    if not config.get("DB_NAME"):
        config["DB_NAME"] = _DEFAULTS["DB_NAME"]
    if config.get("DB_PASSWORD") is None:
        config["DB_PASSWORD"] = ""
    return config

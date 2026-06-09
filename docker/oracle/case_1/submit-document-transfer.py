#!/usr/bin/env python3
"""Submit a sample document transfer request to the Brani backend.

Run from docker/oracle/case_1 after the backend and gateway stack are running.
Configuration is provided through environment variables so the helper can replay
and adapt the tested curl flow without editing the script.
"""

from __future__ import annotations

import json
import os
import sys
from pathlib import Path
from typing import Any
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

DEFAULT_BACKEND_URL = "http://localhost:9090/api/documents/transfer"
DEFAULT_JWT_TOKEN = "eyJhbGciOiJub25lIn0.eyJzdWIiOiJ0ZXN0In0.c2ln"


def _env(name: str, default: str) -> str:
    return os.environ.get(name, default)


def _env_int(name: str, default: int) -> int:
    value = os.environ.get(name)
    if value is None or value == "":
        return default
    try:
        return int(value)
    except ValueError as exc:
        raise ValueError(f"{name} must be an integer, got {value!r}") from exc


def _relevant_parties() -> list[str]:
    raw = os.environ.get("DOCUMENT_RELEVANT_PARTIES")
    if raw is None or raw.strip() == "":
        return ["customer-party"]

    raw = raw.strip()
    if raw.startswith("["):
        parsed = json.loads(raw)
        if not isinstance(parsed, list) or not all(isinstance(item, str) for item in parsed):
            raise ValueError("DOCUMENT_RELEVANT_PARTIES JSON must be a list of strings")
        return parsed

    return [item.strip() for item in raw.split(",") if item.strip()]


def _default_payload() -> dict[str, Any]:
    return {
        "document": {
            "id": _env("DOCUMENT_ID", "doc-005"),
            "hash": _env("DOCUMENT_HASH", "hash-test"),
            "statusId": _env_int("DOCUMENT_STATUS_ID", 1),
            "typeId": _env("DOCUMENT_TYPE_ID", "property-deed"),
            "name": _env("DOCUMENT_NAME", "Property Deed"),
            "description": _env("DOCUMENT_DESCRIPTION", "Main property deed"),
            "expireDate": _env("DOCUMENT_EXPIRE_DATE", ""),
            "submitter": _env("DOCUMENT_SUBMITTER", "customer-party"),
            "relevantParties": _relevant_parties(),
        },
        "networkId": _env("NETWORK_ID", "HardhatTestNetwork1"),
    }


def _load_payload() -> dict[str, Any]:
    payload_file = os.environ.get("PAYLOAD_JSON_FILE") or os.environ.get("DOCUMENT_TRANSFER_PAYLOAD_FILE")
    if not payload_file:
        return _default_payload()

    path = Path(payload_file)
    with path.open("r", encoding="utf-8") as file:
        payload = json.load(file)

    if not isinstance(payload, dict):
        raise ValueError("payload JSON file must contain a JSON object")
    return payload


def main() -> int:
    try:
        backend_url = _env("BACKEND_URL", DEFAULT_BACKEND_URL)
        jwt_token = _env("JWT_TOKEN", DEFAULT_JWT_TOKEN)
        payload = _load_payload()
        body = json.dumps(payload).encode("utf-8")

        request = Request(
            backend_url,
            data=body,
            method="POST",
            headers={
                "Authorization": f"Bearer {jwt_token}",
                "Content-Type": "application/json",
                "Accept": "application/json",
            },
        )

        try:
            with urlopen(request) as response:  # nosec B310 - local/dev helper URL is configurable by env.
                status = response.status
                response_body = response.read().decode("utf-8", errors="replace")
        except HTTPError as exc:
            status = exc.code
            response_body = exc.read().decode("utf-8", errors="replace")

        print(f"HTTP status: {status}")
        print("Response body:")
        print(response_body)

        return 0 if 200 <= status < 300 else 1
    except (OSError, URLError, ValueError, json.JSONDecodeError) as exc:
        print(f"Document transfer request failed: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())

import json
import secrets
from datetime import datetime, timezone
from pathlib import Path
from typing import List, Optional

from fastapi import Depends, HTTPException, Request, status
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer

from .config import settings
from .models import CommandAuditEntry

_bearer_scheme = HTTPBearer(auto_error=False)


def utc_now_iso() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M:%S UTC")


def verify_bearer_token(
    credentials: Optional[HTTPAuthorizationCredentials] = Depends(_bearer_scheme),
) -> str:
    configured_token = settings.botcontrol_api_token.strip()
    if not configured_token or configured_token == "CHANGE_ME_TO_A_STRONG_RANDOM_TOKEN":
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Backend BOTCONTROL_API_TOKEN is not configured in .env",
        )

    if credentials is None or credentials.scheme.lower() != "bearer":
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Missing or invalid Authorization Bearer header",
            headers={"WWW-Authenticate": "Bearer"},
        )

    if not secrets.compare_digest(credentials.credentials.strip(), configured_token):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid API token",
            headers={"WWW-Authenticate": "Bearer"},
        )
    return "authenticated"


def verify_ws_token(auth_header: Optional[str]) -> bool:
    configured_token = settings.botcontrol_api_token.strip()
    if not configured_token or configured_token == "CHANGE_ME_TO_A_STRONG_RANDOM_TOKEN":
        return False
    if not auth_header or not auth_header.lower().startswith("bearer "):
        return False
    provided = auth_header[7:].strip()
    return secrets.compare_digest(provided, configured_token)


class CommandAuditLogger:
    def __init__(self, runtime_dir: Path) -> None:
        self._log_file = runtime_dir / "command_audit.jsonl"

    def record(
        self,
        action: str,
        outcome: str,
        detail: str,
        request: Optional[Request] = None,
    ) -> None:
        client_ip = "local"
        if request is not None and request.client is not None:
            client_ip = request.client.host
        entry = CommandAuditEntry(
            timestamp_utc=utc_now_iso(),
            action=action,
            outcome=outcome,
            detail=detail,
            client_ip=client_ip,
        )
        with self._log_file.open("a", encoding="utf-8") as f:
            f.write(entry.model_dump_json() + "\n")

    def read_recent(self, limit: int = 40) -> List[CommandAuditEntry]:
        if not self._log_file.exists():
            return []
        lines = self._log_file.read_text(encoding="utf-8").splitlines()
        entries: List[CommandAuditEntry] = []
        for line in reversed(lines[-limit:]):
            if not line.strip():
                continue
            try:
                entries.append(CommandAuditEntry.model_validate_json(line))
            except Exception:
                continue
        return entries


audit_logger = CommandAuditLogger(settings.runtime_path)

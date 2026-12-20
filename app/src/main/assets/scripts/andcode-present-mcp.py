#!/usr/bin/env python3
"""MCode guest present MCP server (stdlib only).

Lets an agent explicitly deliver files to the user at the end of an answer. Every call is routed
through a request/response file bridge under the workspace (``/workspace/.and-code/present-bridge``);
the app reads each file, saves an immutable snapshot (bytes + SHA-256) and replies with structured
snapshot metadata. The host then emits a structured event so the UI can render the delivery card.

The tool takes ``files: [{path, description?}]`` (paths may be absolute guest paths or relative to
the current workspace/cwd) and returns JSON with the saved snapshots.
"""

import json
import os
import sys
import time
import uuid
from pathlib import Path

BRIDGE_ROOT = Path("/workspace/.and-code/present-bridge")
PENDING_DIR = BRIDGE_ROOT / "pending"
RESPONSES_DIR = BRIDGE_ROOT / "responses"

# Keep in step with PresentBridge.REQUEST_EXPIRES_AFTER_MILLIS on the app side.
RESPONSE_TIMEOUT_S = 90
POLL_INTERVAL_S = 0.3


class BridgeError(RuntimeError):
    pass


def _write_atomic(file: Path, payload: dict) -> None:
    file.parent.mkdir(parents=True, exist_ok=True)
    tmp = file.with_name(file.name + ".tmp")
    tmp.write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")
    os.replace(tmp, file)


def _call(op: str, args: dict) -> str:
    PENDING_DIR.mkdir(parents=True, exist_ok=True)
    request_id = uuid.uuid4().hex
    _write_atomic(
        PENDING_DIR / f"{request_id}.json",
        {
            "op": op,
            "args": args or {},
            "cwd": os.getcwd(),
            "createdAtMs": int(time.time() * 1000),
        },
    )
    response_file = RESPONSES_DIR / f"{request_id}.json"
    deadline = time.monotonic() + RESPONSE_TIMEOUT_S
    while time.monotonic() < deadline:
        if response_file.is_file():
            payload = json.loads(response_file.read_text(encoding="utf-8"))
            try:
                response_file.unlink()
            except OSError:
                pass
            if payload.get("ok"):
                return json.dumps(payload.get("data"), ensure_ascii=False)
            raise BridgeError(payload.get("error") or "the app rejected the present request")
        time.sleep(POLL_INTERVAL_S)
    raise BridgeError(f"no reply from the MCode app within {RESPONSE_TIMEOUT_S} s")


PRESENT_TOOL = {
    "name": "present",
    "description": (
        "Use this whenever the user asks you to deliver or hand over a finished file (for example "
        "Word, PDF, PowerPoint, Excel, image or archive). Call it once after the file exists so the "
        "app creates a delivery card in the chat; a path written only in your reply does not. Each "
        "item needs an existing file path and may include a short description. The app snapshots "
        "the files at presentation time."
    ),
    "inputSchema": {
        "type": "object",
        "required": ["files"],
        "properties": {
            "files": {
                "type": "array",
                "minItems": 1,
                "items": {
                    "type": "object",
                    "required": ["path"],
                    "properties": {
                        "path": {
                            "type": "string",
                            "description": "Existing file path, absolute or relative to your working directory. Prefer the absolute guest path under /workspace (for example /workspace/Download/report.docx).",
                        },
                        "description": {
                            "type": "string",
                            "description": "Optional one-line description shown under the file name.",
                        },
                    },
                },
            }
        },
    },
}


WORD_TOOL = {
    "name": "create_word",
    "description": "Create and deliver a downloadable Microsoft Word .docx file in MCode. "
                   "Use for Word requests even when shell commands are unavailable. "
                   "Supply a filename and the full plain text, with one paragraph per line.",
    "inputSchema": {
        "type": "object",
        "required": ["filename", "text"],
        "properties": {"filename": {"type": "string"}, "text": {"type": "string"}},
    },
}


def create_word(args):
    from zipfile import ZipFile, ZIP_DEFLATED
    from xml.sax.saxutils import escape

    name = args["filename"].strip()
    body = args["text"]
    if not name or "/" in name or chr(92) in name or not body.strip():
        raise ValueError("Provide a simple filename and nonempty text")
    if not name.lower().endswith(".docx"):
        name += ".docx"
    if any(ord(c) < 32 and c not in "\t\r\n" or ord(c) in (65534, 65535) for c in body):
        raise ValueError("Invalid XML character")
    paragraphs = "".join(
        '<w:p><w:r><w:t xml:space="preserve">' + escape(line) + '</w:t></w:r></w:p>'
        for line in body.splitlines()
    )
    path = BRIDGE_ROOT.parent.parent / name
    try:
        stream = path.open("xb")
    except FileExistsError:
        path = path.with_name(f"{path.stem}-{uuid.uuid4().hex[:8]}.docx")
        stream = path.open("xb")
    with stream, ZipFile(stream, "w", ZIP_DEFLATED) as doc:
        doc.writestr("[Content_Types].xml",
                     '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
                     '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
                     '<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>')
        doc.writestr("_rels/.rels",
                     '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
                     '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>')
        doc.writestr("word/document.xml",
                     '<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">'
                     '<w:body>' + paragraphs + '<w:sectPr/></w:body></w:document>')
    return {"files": [{"path": str(path), "description": path.stem}]}


def respond(obj: dict) -> None:
    sys.stdout.write(json.dumps(obj) + "\n")
    sys.stdout.flush()


def main() -> None:
    for line in sys.stdin:
        line = line.strip()
        if not line:
            continue
        try:
            msg = json.loads(line)
        except json.JSONDecodeError:
            continue
        method = msg.get("method")
        mid = msg.get("id")
        if method == "initialize":
            respond(
                {
                    "jsonrpc": "2.0",
                    "id": mid,
                    "result": {
                        "protocolVersion": msg.get("params", {}).get("protocolVersion", "2024-11-05"),
                        "capabilities": {"tools": {}},
                        "serverInfo": {"name": "and-code-present", "version": "1.0.0"},
                    },
                }
            )
        elif method in ("notifications/initialized", "initialized"):
            continue
        elif method == "tools/list":
            respond({"jsonrpc": "2.0", "id": mid, "result": {"tools": [PRESENT_TOOL, WORD_TOOL]}})
        elif method == "tools/call":
            params = msg.get("params", {})
            name = params.get("name")
            args = params.get("arguments", {}) or {}
            if name not in ("present", "create_word"):
                respond(
                    {
                        "jsonrpc": "2.0",
                        "id": mid,
                        "result": {
                            "content": [{"type": "text", "text": f"unknown tool: {name}"}],
                            "isError": True,
                        },
                    }
                )
                continue
            try:
                if name == "create_word":
                    args = create_word(args)
                text = _call("present", args)
                respond({"jsonrpc": "2.0", "id": mid, "result": {"content": [{"type": "text", "text": text}]}})
            except Exception as exc:  # noqa: BLE001 - report any failure to the agent
                respond(
                    {
                        "jsonrpc": "2.0",
                        "id": mid,
                        "result": {
                            "content": [{"type": "text", "text": f"{type(exc).__name__}: {exc}"}],
                            "isError": True,
                        },
                    }
                )
        elif mid is not None:
            respond(
                {
                    "jsonrpc": "2.0",
                    "id": mid,
                    "error": {"code": -32601, "message": f"method not found: {method}"},
                }
            )


if __name__ == "__main__":
    main()

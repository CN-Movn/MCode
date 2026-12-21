#!/usr/bin/env python3
"""MCode guest present MCP server (stdlib only).

Lets an agent explicitly deliver files to the user at the end of an answer. Every call is routed
through a request/response file bridge under the workspace (``/workspace/.and-code/present-bridge``);
the app reads each file, saves an immutable snapshot (bytes + SHA-256) and replies with structured
snapshot metadata. The host then emits a structured event so the UI can render the delivery card.

create_file builds an artifact without spawning a shell. Both paths use the same snapshot bridge.
present takes ``files: [{path, description?}]`` (paths may be absolute guest paths or relative to
the current workspace/cwd) and returns JSON with the saved snapshots.
"""

import json
import os
import sys
import time
import uuid
from pathlib import Path

OUTPUT_DIR = Path.cwd()
OUTPUT_ROOTS = (Path("/sdcard"), Path("/storage"), Path("/workspace"))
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
                            "description": "Existing file path, absolute or relative to your working directory. Use the absolute session path, e.g. /sdcard/Download/report.docx.",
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


CREATE_TOOL = {
    "name": "create_file",
    "description": (
        "Create and deliver a local file without shell commands. Use text for .docx or UTF-8 files, "
        "rows for .xlsx or .csv, entries for ZIP packages, or base64 for complete binary files. "
        "Supply exactly one content field. A successful call already presents the file."
    ),
    "inputSchema": {
        "type": "object",
        "required": ["filename"],
        "properties": {
            "directory": {
                "type": "string",
                "description": "Pass the absolute current session directory, e.g. /sdcard/Download, even when using a shared MCP server.",
            },
            "filename": {"type": "string", "description": "Simple output filename including extension"},
            "text": {"type": "string"},
            "rows": {
                "type": "array",
                "items": {"type": "array", "items": {"type": ["string", "number", "boolean", "null"]}},
                "description": "Table with optional header in the first row. Strings are literal, never formulas.",
            },
            "base64": {"type": "string", "description": "Complete file bytes, standard base64"},
            "entries": {
                "type": "array",
                "description": "ZIP members, each with path and either text or base64",
                "items": {
                    "type": "object", "required": ["path"],
                    "properties": {key: {"type": "string"} for key in ("path", "text", "base64")},
                },
            },
        },
    },
}

LIMIT = 50 * 1024 * 1024


def xml_text(value):
    from xml.sax.saxutils import escape

    if any((ord(c) < 32 and c not in "\t\r\n") or ord(c) in (65534, 65535) for c in value):
        raise ValueError("Invalid XML character")
    return escape(value)


def office_parts(kind, main, content):
    return {
        "[Content_Types].xml": (
            '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
            '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
            '<Default Extension="xml" ContentType="application/xml"/>'
            f'<Override PartName="/{main}" ContentType="application/vnd.openxmlformats-officedocument.'
            f'{kind}.main+xml"/>{content}</Types>'
        ),
        "_rels/.rels": (
            '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
            '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/'
            f'relationships/officeDocument" Target="{main}"/></Relationships>'
        ),
    }


def word_parts(body):
    if not body.strip():
        raise ValueError("Provide nonempty document text")
    parts = office_parts("wordprocessingml.document", "word/document.xml", "")
    paragraphs = "".join(
        '<w:p><w:r><w:t xml:space="preserve">' + xml_text(line) + '</w:t></w:r></w:p>'
        for line in body.splitlines()
    )
    parts["word/document.xml"] = (
        '<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">'
        '<w:body>' + paragraphs + '<w:sectPr/></w:body></w:document>'
    )
    return parts


def cell_xml(value):
    import math

    if value is None:
        return '<c/>'
    if isinstance(value, bool):
        return f'<c t="b"><v>{int(value)}</v></c>'
    if isinstance(value, (int, float)) and math.isfinite(value):
        return f'<c><v>{value}</v></c>'
    if not isinstance(value, str) or len(value) > 32767:
        raise ValueError("Expected a finite number, boolean, null or string of at most 32767 characters")
    return '<c t="inlineStr"><is><t xml:space="preserve">' + xml_text(value) + '</t></is></c>'


def workbook_parts(rows):
    parts = office_parts(
        "spreadsheetml.sheet", "xl/workbook.xml",
        '<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-'
        'officedocument.spreadsheetml.worksheet+xml"/>',
    )
    ns = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    rel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    parts["xl/workbook.xml"] = (
        f'<workbook xmlns="{ns}" xmlns:r="{rel}">'
        '<sheets><sheet name="Sheet1" sheetId="1" r:id="rId1"/></sheets></workbook>'
    )
    parts["xl/_rels/workbook.xml.rels"] = (
        '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
        f'<Relationship Id="rId1" Type="{rel}/worksheet" Target="worksheets/sheet1.xml"/></Relationships>'
    )
    data = "".join("<row>" + "".join(map(cell_xml, row)) + "</row>" for row in rows)
    parts["xl/worksheets/sheet1.xml"] = f'<worksheet xmlns="{ns}"><sheetData>{data}</sheetData></worksheet>'
    return parts


def raw_content(item):
    import base64

    if ("text" in item) == ("base64" in item):
        raise ValueError("Choose either text or base64")
    return item["text"].encode("utf-8") if "text" in item else base64.b64decode(item["base64"], validate=True)


def archive_parts(entries):
    parts = {}
    for item in entries:
        path = item["path"]
        if (not path or "\\" in path or ":" in path or "\x00" in path or path in parts
                or any(segment in ("", ".", "..") for segment in path.split("/"))):
            raise ValueError("Expected unique relative ZIP member paths")
        parts[path] = raw_content(item)
    if not parts:
        raise ValueError("Empty archive")
    return parts


def render(args, ext):
    import csv
    import io
    from zipfile import ZipFile, ZIP_DEFLATED

    if sum(k in args for k in ("text", "rows", "entries", "base64")) != 1:
        raise ValueError("Specify one of text, rows, entries or base64")
    if "entries" in args:
        parts = archive_parts(args["entries"])
        if ext not in (".zip", ".docx", ".xlsx", ".pptx", ".odt", ".ods", ".odp", ".epub", ".jar"):
            raise ValueError("Use a ZIP-based file extension for entries")
    elif "rows" in args:
        rows = args["rows"]
        if not rows or len(rows) > 1048576 or any(not isinstance(r, list) or len(r) > 16384 for r in rows):
            raise ValueError("Invalid table dimensions")
        if ext == ".csv":
            output = io.StringIO(newline="")
            csv.writer(output).writerows(rows)
            return output.getvalue().encode("utf-8-sig")
        if ext != ".xlsx":
            raise ValueError("Use .xlsx or .csv for rows")
        parts = workbook_parts(rows)
    elif "text" in args and ext == ".docx":
        parts = word_parts(args["text"])
    else:
        if "text" in args and ext in (".xlsx", ".pptx", ".pdf", ".zip", ".png", ".jpg"):
            raise ValueError("This format needs rows, ZIP entries or complete binary data")
        return raw_content(args)
    output = io.BytesIO()
    with ZipFile(output, "w", ZIP_DEFLATED) as archive:
        for path, value in parts.items():
            archive.writestr(path, value)
    return output.getvalue()


def verify_format(ext, data):
    import io
    from zipfile import ZipFile

    main = {".docx": "word/document.xml", ".xlsx": "xl/workbook.xml", ".pptx": "ppt/presentation.xml"}
    if ext in main or ext == ".zip":
        with ZipFile(io.BytesIO(data)) as archive:
            if ext in main:
                for part in ("[Content_Types].xml", "_rels/.rels", main[ext]):
                    archive.getinfo(part)
    signatures = {".pdf": b"%PDF-", ".png": b"\x89PNG\r\n\x1a\n", ".jpg": b"\xff\xd8", ".jpeg": b"\xff\xd8"}
    if ext in signatures and not data.startswith(signatures[ext]):
        raise ValueError(f"File content does not match {ext}")


def create_file(args):
    name = args["filename"].strip()
    if not name or name.startswith(".") or "/" in name or "\\" in name or any(ord(c) < 32 for c in name):
        raise ValueError("Provide a simple non-hidden filename")
    directory = OUTPUT_DIR
    if "directory" in args:
        directory = Path(args["directory"])
        if not directory.is_absolute() or ".." in directory.parts or not any(
            directory.is_relative_to(root) for root in OUTPUT_ROOTS
        ):
            raise ValueError("Use an absolute session directory under /sdcard, /storage or /workspace")
        if not directory.is_dir():
            raise ValueError("Session directory unavailable; check phone storage access")
    path = directory / name
    data = render(args, path.suffix.lower())
    if not 0 < len(data) <= LIMIT:
        raise ValueError("Expected a nonempty file of at most 50 MiB")
    verify_format(path.suffix.lower(), data)
    try:
        stream = path.open("xb")
    except FileExistsError:
        path = path.with_name(f"{path.stem}-{uuid.uuid4().hex[:8]}{path.suffix}")
        stream = path.open("xb")
    try:
        with stream:
            stream.write(data)
    except OSError:
        path.unlink(missing_ok=True)
        raise
    return {"files": [{"path": str(path), "description": path.stem}]}


def respond(obj: dict) -> None:
    sys.stdout.write(json.dumps(obj) + "\n")
    sys.stdout.flush()


def main() -> None:
    if sys.argv[1:] == ["--check"]:
        # Exercise actual workspace writes and compression, without sending a delivery request.
        from tempfile import TemporaryFile
        with TemporaryFile(dir=BRIDGE_ROOT.parent.parent) as test:
            test.write(render({"rows": [["probe"]]}, ".xlsx"))
        respond({"result": {"tools": [PRESENT_TOOL, CREATE_TOOL]}})
        return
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
                        "serverInfo": {"name": "and-code-present", "version": "1.1.0"},
                    },
                }
            )
        elif method in ("notifications/initialized", "initialized"):
            continue
        elif method == "tools/list":
            respond({"jsonrpc": "2.0", "id": mid, "result": {"tools": [PRESENT_TOOL, CREATE_TOOL]}})
        elif method == "tools/call":
            params = msg.get("params", {})
            name = params.get("name")
            args = params.get("arguments", {}) or {}
            if name not in ("present", "create_file", "create_word"):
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
                    # Older conversations may still refer to the former tool name.
                    filename = args["filename"]
                    if not filename.lower().endswith(".docx"):
                        filename += ".docx"
                    args = {"filename": filename, "text": args["text"]}
                    name = "create_file"
                if name == "create_file":
                    args = create_file(args)
                try:
                    text = _call("present", args)
                except Exception as exc:
                    if name != "create_file":
                        raise
                    path = args["files"][0]["path"]
                    raise BridgeError(f"Saved {path}, but delivery failed: {exc}. Retry present on this path.") from exc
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

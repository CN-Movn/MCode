"""Verify DOCX creation and presentation without an Android runtime."""

import io
import json
from pathlib import Path
import runpy
import tempfile
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET
from zipfile import ZipFile


class WordDeliveryTest(unittest.TestCase):
    def setUp(self):
        script = Path(__file__).resolve().parents[2] / "main/assets/scripts/andcode-present-mcp.py"
        self.main = runpy.run_path(str(script))["main"]
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        bridge = self.root / "internal/.and-code/present-bridge"
        self.root = self.root / "手机存储/Download"
        self.root.mkdir(parents=True)
        self.main.__globals__.update(
            OUTPUT_DIR=self.root, BRIDGE_ROOT=bridge, PENDING_DIR=bridge / "pending", RESPONSES_DIR=bridge / "responses"
        )
        self.bridge = bridge
        (bridge / "responses").mkdir(parents=True)

    def respond(self, _):
        request = next((self.bridge / "pending").glob("*.json"))
        payload = json.loads(request.read_text("utf8"))
        self.assertEqual(payload["op"], "present")
        doc = Path(payload["args"]["files"][0]["path"])
        self.assertEqual(doc.parent, self.root)
        with ZipFile(doc) as archive:
            for part in ("[Content_Types].xml", "_rels/.rels", "word/document.xml"):
                ET.fromstring(archive.read(part))
            body = ET.fromstring(archive.read("word/document.xml"))
            self.assertEqual("".join(body.itertext()), "自我介绍中文 <A> & B")
        request.unlink()
        (self.bridge / "responses" / request.name).write_text('{"ok":true,"data":"saved"}')

    def test_word_delivery_preserves_text_and_existing_files(self):
        args = {"filename": "自我介绍.docx", "text": "自我介绍\n中文 <A> & B"}
        params = {"name": "create_file", "arguments": args}
        request = json.dumps({"jsonrpc": "2.0", "method": "tools/call", "id": 1, "params": params})
        output = io.StringIO()
        with patch("time.sleep", self.respond), patch("sys.stdin", io.StringIO((request + "\n") * 2)), patch("sys.stdout", output):
            self.main()
        self.assertEqual(output.getvalue().count("saved"), 2)
        self.assertEqual(len(list(self.root.glob("*.docx"))), 2)

    def test_probe_checks_guest_without_presenting(self):
        output = io.StringIO()
        with patch("sys.argv", ["server", "--check"]), patch("sys.stdout", output):
            self.main()
        tools = json.loads(output.getvalue())["result"]["tools"]
        self.assertEqual([t["name"] for t in tools], ["present", "create_file"])
        self.assertFalse((self.bridge / "pending").exists())
        self.assertEqual(list(self.root.glob("*.xlsx")), [])

    def test_table_and_csv(self):
        create = self.main.__globals__["create_file"]
        rows = [["标题", "数值"], ["=1+2", 3.5]]
        create({"filename": "test.xlsx", "rows": rows})
        with ZipFile(self.root / "test.xlsx") as archive:
            for part in archive.namelist():
                ET.fromstring(archive.read(part))
            sheet = ET.fromstring(archive.read("xl/worksheets/sheet1.xml"))
            self.assertEqual("".join(sheet.itertext()), "标题数值=1+23.5")
            self.assertFalse(sheet.findall(".//{*}f"))
        create({"filename": "test.csv", "rows": rows})
        self.assertIn("标题,数值", (self.root / "test.csv").read_text("utf-8-sig"))

    def test_generic_content_and_archives(self):
        create = self.main.__globals__["create_file"]
        create({"filename": "report.md", "text": "内容"})
        self.assertEqual((self.root / "report.md").read_text("utf8"), "内容")
        create({"filename": "file.bin", "base64": "AAEC"})
        self.assertEqual((self.root / "file.bin").read_bytes(), bytes(range(3)))
        create({"filename": "test.zip", "entries": [{"path": "dir/file.txt", "text": "OK"}]})
        with ZipFile(self.root / "test.zip") as archive:
            self.assertEqual(archive.read("dir/file.txt"), b"OK")
        for args in (
            {"filename": "bad.zip", "entries": [{"path": "../file", "text": "X"}]},
            {"filename": "bad.xlsx", "text": "fake"},
            {"filename": "bad.pdf", "base64": "AAEC"},
            {"filename": "bad.bin", "base64": "!!"},
        ):
            with self.assertRaises(ValueError):
                create(args)
        self.assertFalse(list(self.root.glob("bad.*")))

    def test_failed_delivery_returns_saved_path(self):
        params = {"name": "create_file", "arguments": {"filename": "retry.txt", "text": "OK"}}
        request = json.dumps({"method": "tools/call", "id": 2, "params": params})
        output = io.StringIO()
        with patch.dict(self.main.__globals__, RESPONSE_TIMEOUT_S=0), patch("sys.stdin", io.StringIO(request)), patch("sys.stdout", output):
            self.main()
        result = json.loads(output.getvalue())["result"]
        self.assertTrue(result["isError"])
        self.assertIn(str(self.root / "retry.txt"), result["content"][0]["text"])
        self.assertEqual((self.root / "retry.txt").read_text("utf8"), "OK")

    def test_shared_server_uses_explicit_session_directory(self):
        self.main.__globals__.update(OUTPUT_DIR=self.bridge, OUTPUT_ROOTS=(self.root,))
        create = self.main.__globals__["create_file"]
        args = {"filename": "hello.txt", "text": "ok", "directory": str(self.root)}
        create(args)
        self.assertEqual((self.root / "hello.txt").read_text(), "ok")
        self.assertFalse((self.bridge / "hello.txt").exists())
        for invalid in [self.root / "..", self.bridge, self.root / "missing"]:
            with self.assertRaises(ValueError):
                create(dict(args, directory=str(invalid)))

    def test_path_traversal_rejected(self):
        with self.assertRaises(ValueError):
            self.main.__globals__["create_file"]({"filename": "../escape", "text": "hello"})


if __name__ == "__main__":
    unittest.main()

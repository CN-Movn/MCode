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
        bridge = self.root / ".and-code/present-bridge"
        self.main.__globals__.update(
            BRIDGE_ROOT=bridge, PENDING_DIR=bridge / "pending", RESPONSES_DIR=bridge / "responses"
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
        args = {"filename": "自我介绍", "text": "自我介绍\n中文 <A> & B"}
        params = {"name": "create_word", "arguments": args}
        request = json.dumps({"jsonrpc": "2.0", "method": "tools/call", "id": 1, "params": params})
        output = io.StringIO()
        with patch("time.sleep", self.respond), patch("sys.stdin", io.StringIO((request + "\n") * 2)), patch("sys.stdout", output):
            self.main()
        self.assertEqual(output.getvalue().count("saved"), 2)
        self.assertEqual(len(list(self.root.glob("*.docx"))), 2)

    def test_path_traversal_rejected(self):
        with self.assertRaises(ValueError):
            self.main.__globals__["create_word"]({"filename": "../escape", "text": "hello"})


if __name__ == "__main__":
    unittest.main()

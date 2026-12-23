import json
import os
from pathlib import Path
import shutil
import subprocess
import threading
import unittest
from http.server import ThreadingHTTPServer
from urllib.parse import parse_qs, urlsplit

from test_examples import Handler


DIRECTORY = Path(__file__).resolve().parent / "sh"
SHELL = os.environ.get("JD_TEST_SH") or shutil.which("sh")


@unittest.skipUnless(SHELL, "POSIX shell not available")
class ShellExamplesTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()
        cls.thread.join()

    def setUp(self):
        Handler.requests.clear()

    def run_example(self, name, *args):
        env = os.environ.copy()
        env["JD_API_PORT"] = str(self.server.server_port)
        env["JD_API_HOST"] = "localhost"
        env["HTTP_PROXY"] = "http://127.0.0.1:1"
        env["NO_PROXY"] = ""
        return subprocess.run(
            [SHELL, str(DIRECTORY / name), *args],
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            encoding="utf-8",
            env=env,
            timeout=15,
        )

    def test_submit_urls_and_folder_as_json(self):
        result = self.run_example("add_downloads.sh", "--folder", "C:\\Downloads\\test folder", "https://example.com/a?x=1&y=2", "https://example.com/b")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(Handler.requests, [("POST", "/downloads", {
            "links": "https://example.com/a?x=1&y=2\nhttps://example.com/b",
            "downloadFolder": "C:\\Downloads\\test folder",
        }, "application/json")])

    def test_sample_downloads(self):
        result = self.run_example("add_sample_downloads.sh")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(json.loads(result.stdout)["jobId"], "123")
        self.assertEqual(Handler.requests[0][2]["links"].splitlines(), [
            "https://www.w3.org/robots.txt",
            "https://www.rfc-editor.org/rfc/rfc1149.txt",
            "https://www.rfc-editor.org/rfc/rfc2324.txt",
            "https://www.rfc-editor.org/rfc/rfc3514.txt",
        ])

    def test_search_and_actions(self):
        result = self.run_example("list_downloads.sh", "a & b", "2", "3")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(parse_qs(urlsplit(Handler.requests[-1][1]).query), {"search": ["a & b"], "offset": ["2"], "limit": ["3"]})
        for action in ("retry", "verify", "remove"):
            args = ["42", "--yes"] if action == "remove" else ["42"]
            result = self.run_example(action + "_download.sh", *args)
            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertEqual(Handler.requests[-1][:3], ("POST", "/downloads/42/" + action, {}))

    def test_errors_are_nonzero(self):
        result = self.run_example("remove_download.sh", "42")
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(Handler.requests, [])
        result = self.run_example("remove_download.sh", "404", "--yes")
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(json.loads(result.stdout)["error"], "Download not found")


if __name__ == "__main__":
    unittest.main()

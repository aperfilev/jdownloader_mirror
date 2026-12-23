import json
import os
from pathlib import Path
import subprocess
import sys
import threading
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlsplit


DIRECTORY = Path(__file__).resolve().parent


class Handler(BaseHTTPRequestHandler):
    requests = []

    def do_GET(self):
        self.respond()

    def do_POST(self):
        self.respond()

    def respond(self):
        if self.headers.get("X-AppWork") != "1":
            self.send_error(400, "Missing X-AppWork header")
            return
        length = int(self.headers.get("Content-Length", "0"))
        raw_body = self.rfile.read(length)
        body = json.loads(raw_body) if raw_body else None
        self.requests.append((self.command, self.path, body, self.headers.get("Content-Type")))
        if self.path == "/downloads/404/remove":
            status, data = 404, {"error": "Download not found"}
        elif self.path.startswith("/downloads?"):
            status, data = 200, [{"id": "42", "name": "example"}]
        elif self.path.endswith("/verify"):
            status, data = 200, {"status": "mismatch"}
        else:
            status, data = 200, {"status": "accepted", "jobId": "123"}
        encoded = json.dumps(data).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(encoded)))
        self.end_headers()
        self.wfile.write(encoded)

    def log_message(self, format, *args):
        pass


class ExamplesTest(unittest.TestCase):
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
        env["PYTHONDONTWRITEBYTECODE"] = "1"
        env["HTTP_PROXY"] = "http://127.0.0.1:1"
        env["NO_PROXY"] = ""
        return subprocess.run(
            [sys.executable, str(DIRECTORY / name), "--port", str(self.server.server_port), *args],
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            encoding="utf-8",
            env=env,
            timeout=10,
        )

    def test_submit_with_multiple_links_and_folder(self):
        result = self.run_example("add_downloads.py", "https://example.com/a", "https://example.com/b", "--folder", "C:\\Downloads")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(json.loads(result.stdout)["jobId"], "123")
        self.assertEqual(Handler.requests, [("POST", "/downloads", {"links": "https://example.com/a\nhttps://example.com/b", "downloadFolder": "C:\\Downloads"}, "application/json")])

    def test_submit_sample_downloads(self):
        result = self.run_example("add_sample_downloads.py", "--folder", "C:\\Downloads")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(json.loads(result.stdout)["jobId"], "123")
        self.assertEqual(Handler.requests, [("POST", "/downloads", {
            "links": "https://www.w3.org/robots.txt\nhttps://www.rfc-editor.org/rfc/rfc1149.txt\nhttps://www.rfc-editor.org/rfc/rfc2324.txt\nhttps://www.rfc-editor.org/rfc/rfc3514.txt",
            "downloadFolder": "C:\\Downloads",
        }, "application/json")])

    def test_search_encodes_parameters(self):
        result = self.run_example("list_downloads.py", "--search", "a & b", "--offset", "2", "--limit", "3")
        self.assertEqual(result.returncode, 0, result.stderr)
        method, path, body, _ = Handler.requests[0]
        self.assertEqual(method, "GET")
        self.assertIsNone(body)
        self.assertEqual(parse_qs(urlsplit(path).query), {"search": ["a & b"], "offset": ["2"], "limit": ["3"]})
        self.assertEqual(json.loads(result.stdout)[0]["id"], "42")

    def test_explicit_host(self):
        result = self.run_example("list_downloads.py", "--host", "localhost")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(len(Handler.requests), 1)
        result = self.run_example("list_downloads.py", "--host", "bad/host")
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(len(Handler.requests), 1)

    def test_actions_and_verification_status(self):
        for script, action, extra in [
            ("retry_download.py", "retry", []),
            ("verify_download.py", "verify", []),
            ("remove_download.py", "remove", ["--yes"]),
        ]:
            with self.subTest(script=script):
                result = self.run_example(script, "42", *extra)
                self.assertEqual(result.returncode, 0, result.stderr)
                self.assertEqual(Handler.requests[-1][:3], ("POST", "/downloads/42/" + action, {}))
                if action == "verify":
                    self.assertEqual(json.loads(result.stdout)["status"], "mismatch")

    def test_http_and_input_errors(self):
        result = self.run_example("remove_download.py", "404", "--yes")
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("404", result.stderr)
        count = len(Handler.requests)
        for script, args in [
            ("remove_download.py", ["42"]),
            ("retry_download.py", ["-1"]),
            ("verify_download.py", ["9223372036854775808"]),
            ("list_downloads.py", ["--limit", "0"]),
        ]:
            with self.subTest(script=script):
                result = self.run_example(script, *args)
                self.assertNotEqual(result.returncode, 0)
                self.assertEqual(len(Handler.requests), count)


if __name__ == "__main__":
    unittest.main()

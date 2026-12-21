"""Public checks for the liveness probe and the synthetic import generator."""
import importlib.util
import io
import json
import tempfile
import unittest
from collections import Counter
from pathlib import Path
from unittest.mock import patch
from urllib.error import HTTPError


def module(filename):
    spec = importlib.util.spec_from_file_location("fixture", Path(__file__).resolve().parents[1] / filename)
    loaded = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(loaded)
    return loaded


class DeploymentTests(unittest.TestCase):
    def test_cache_downtime_is_distinct_from_an_unreachable_backend(self):
        probe = module("probe-melonhub.py")
        body = dict(status="UP", database="UP", cache="DOWN", model="RBAC2")
        with patch.object(probe, "urlopen", return_value=io.BytesIO(json.dumps(body).encode())):
            self.assertEqual("CACHE_DEGRADED", probe.check("http://localhost", "/api/health", 1)[0])
        with patch.object(probe, "urlopen", side_effect=HTTPError("", 503, "", {}, None)):
            self.assertEqual("HTTP_503", probe.check("http://localhost", "/api/health", 1)[0])
        with patch.object(probe, "urlopen", side_effect=TimeoutError()):
            self.assertEqual("TimeoutError", probe.check("http://localhost", "/healthz", 1)[0])

    def test_static_page_must_not_mask_a_probe_failure(self):
        probe = module("probe-melonhub.py")
        for content, expected in [(b"ok", "UP"), (b"<html></html>", "UNEXPECTED_RESPONSE")]:
            with patch.object(probe, "urlopen", return_value=io.BytesIO(content)):
                self.assertEqual(expected, probe.check("http://localhost", "/healthz", 1)[0])

    def test_generator_preserves_course_scope_and_existing_files(self):
        generator = module("generate-test-import.py")
        with tempfile.TemporaryDirectory() as tmp:
            generator.__file__ = str(Path(tmp) / "scripts" / "generate-test-import.py")
            generator.generate()
            root = Path(tmp) / ".local" / "preflight"
            preview = root / "employee-import-preview.json"
            saved = preview.read_bytes()
            data = json.loads(saved)
            source = [d for d in data["departments"] if d["code"].startswith("src-")]
            self.assertEqual(112, len(data["departments"]))
            self.assertEqual(111, len(source))
            self.assertEqual(110, sum(bool(d["parentName"]) for d in source))
            self.assertEqual(100, len(list((root / "user-import-batches").glob("*.json"))))
            employees = data["employees"]
            self.assertEqual(Counter(teacher=190, student=9810), Counter(e["courseRoleCode"] for e in employees))
            self.assertEqual(10000, len({e["externalId"] for e in employees}))
            self.assertTrue(all(len(e["departmentCodes"]) == 2 and
                                e["departmentCodes"][1] == "integration-student-course-management" for e in employees))
            with self.assertRaises(SystemExit):
                generator.generate()
            self.assertEqual(saved, preview.read_bytes())

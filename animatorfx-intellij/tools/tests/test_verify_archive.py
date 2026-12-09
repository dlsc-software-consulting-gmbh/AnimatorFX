import subprocess
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path


SCRIPT = Path(__file__).resolve().parents[1] / "verify_archive.py"


class VerifyArchiveTest(unittest.TestCase):
    def test_requires_executable_java_and_spawn_helper(self):
        with tempfile.TemporaryDirectory() as temporary:
            archive = Path(temporary) / "plugin.zip"

            def write_archive(mode):
                with zipfile.ZipFile(archive, "w") as plugin:
                    for path in ("animatorfx-intellij/runtime/bin/java",
                                 "animatorfx-intellij/runtime/lib/jspawnhelper"):
                        entry = zipfile.ZipInfo(path)
                        entry.create_system = 3
                        entry.external_attr = mode << 16
                        plugin.writestr(entry, b"executable")

            write_archive(0o100644)
            result = subprocess.run([sys.executable, str(SCRIPT), "mac-arm64", str(archive)],
                                    capture_output=True)
            self.assertNotEqual(0, result.returncode)
            write_archive(0o100755)
            result = subprocess.run([sys.executable, str(SCRIPT), "mac-arm64", str(archive)],
                                    capture_output=True)
            self.assertEqual(0, result.returncode, result.stderr)


if __name__ == "__main__":
    unittest.main()

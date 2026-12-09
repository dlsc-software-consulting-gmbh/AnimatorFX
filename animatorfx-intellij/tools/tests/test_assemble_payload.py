import subprocess
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path


SCRIPT = Path(__file__).resolve().parents[1] / "assemble_payload.py"


class AssemblePayloadTest(unittest.TestCase):
    def test_builds_payload_and_rejects_reuse(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            jdk = root / "jdk"
            (jdk / "bin").mkdir(parents=True)
            (jdk / "bin" / "java").write_bytes(b"runtime")
            (jdk / "release").write_text('JAVA_VERSION="27.0.1.1"\nOS_NAME="Darwin"\nOS_ARCH="aarch64"\n')
            (jdk / "legal").mkdir()
            (jdk / "legal" / "LICENSE").write_text("license")
            editor = root / "editor"
            (editor / "lib").mkdir(parents=True)
            (editor / "licenses").mkdir()
            for name in ("AnimatorFX-jdeploy.jar", "LICENSE", "NOTICE"):
                (editor / name).write_bytes(b"data")
            javafx = root / "javafx"
            javafx.mkdir()
            modules = ("base", "graphics", "controls", "fxml", "media", "swing")
            for module in modules:
                (javafx / f"javafx-{module}-27.0.1.1-mac-aarch64.jar").write_bytes(b"data")
            cli = root / "cli.zip"
            with zipfile.ZipFile(cli, "w") as archive:
                archive.writestr("lib/animatorfx-automation-1.0.jar", b"automation")
                archive.writestr("lib/animatorfx-model-1.0.jar", b"model")
                archive.writestr("lib/animatorfx-player-1.0.jar", b"player")
                for module in ("base", "graphics", "controls", "media"):
                    archive.writestr(f"lib/javafx-{module}-27.0.1.1-mac-aarch64.jar", b"data")
            output = root / "payload"
            command = [sys.executable, str(SCRIPT), "--variant", "mac-arm64", "--jdk", str(jdk),
                       "--editor", str(editor), "--javafx", str(javafx), "--cli", str(cli),
                       "--output", str(output)]
            completed = subprocess.run(command, capture_output=True, text=True)
            self.assertEqual(0, completed.returncode, completed.stderr)
            self.assertEqual(b"runtime", (output / "runtime/bin/java").read_bytes())
            self.assertEqual(b"automation", (output / "automation/lib/animatorfx-automation-1.0.jar").read_bytes())
            self.assertTrue((output / "editor/javafx/javafx-fxml-27.0.1.1-mac-aarch64.jar").exists())
            self.assertTrue((output / "editor/LICENSE").exists())
            self.assertNotEqual(0, subprocess.run(command, capture_output=True).returncode)


if __name__ == "__main__":
    unittest.main()

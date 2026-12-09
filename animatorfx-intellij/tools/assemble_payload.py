#!/usr/bin/env python3
import argparse
import re
import shutil
import sys
import zipfile
from pathlib import Path, PurePosixPath


VARIANTS = {
    "mac-arm64": ("Darwin", {"aarch64", "arm64"}, "mac-aarch64", "java"),
    "mac-x86_64": ("Darwin", {"x86_64", "amd64"}, "mac", "java"),
    "windows-x86_64": ("Windows", {"x86_64", "amd64"}, "win", "java.exe"),
    "linux-x86_64": ("Linux", {"x86_64", "amd64"}, "linux", "java"),
}
EDITOR_MODULES = ("base", "graphics", "controls", "fxml", "media", "swing")
CLI_MODULES = ("base", "graphics", "controls", "media")


def has_jar(names, prefix, classifier=None):
    return any(name.startswith(prefix) and name.endswith(
        f"-{classifier}.jar" if classifier else ".jar") for name in names)


def assemble(variant, jdk, editor, javafx, cli, output):
    os_name, architectures, classifier, executable = VARIANTS[variant]
    if output.exists():
        raise ValueError(f"Output already exists: {output}")
    release = {}
    for line in (jdk / "release").read_text().splitlines():
        if "=" in line:
            key, value = line.split("=", 1)
            release[key] = value.strip('"')
    version = release.get("JAVA_VERSION", "")
    if (version != "27" and not version.startswith("27.")) or release.get("OS_NAME") != os_name \
            or release.get("OS_ARCH", "").lower() not in architectures:
        raise ValueError(f"JDK release does not match Java 27 and {variant}")
    if not (jdk / "bin" / executable).is_file() or not (jdk / "legal").is_dir():
        raise ValueError("JDK executable or license directory is missing")
    for name in ("AnimatorFX-jdeploy.jar", "LICENSE", "NOTICE", "lib", "licenses"):
        if not (editor / name).exists():
            raise ValueError(f"Editor payload is missing {name}")
    javafx_names = [path.name for path in javafx.glob("*.jar")]
    for module in EDITOR_MODULES:
        if not has_jar(javafx_names, f"javafx-{module}-", classifier):
            raise ValueError(f"Missing JavaFX {module} for {variant}")

    with zipfile.ZipFile(cli) as archive:
        entries = [item for item in archive.infolist() if not item.is_dir()]
        if any(".." in PurePosixPath(item.filename).parts or item.filename.startswith("/")
               for item in entries):
            raise ValueError("Unsafe path in CLI archive")
        jars = [item for item in entries if len(PurePosixPath(item.filename).parts) == 2
                and PurePosixPath(item.filename).parts[0] == "lib" and item.filename.endswith(".jar")]
        names = [PurePosixPath(item.filename).name for item in jars]
        for module in CLI_MODULES:
            if not has_jar(names, f"javafx-{module}-", classifier):
                raise ValueError(f"CLI is missing JavaFX {module} for {variant}")
        for artifact in ("automation", "model", "player"):
            if not has_jar(names, f"animatorfx-{artifact}-"):
                raise ValueError(f"CLI is missing animatorfx-{artifact}")
        if len(set(names)) != len(names):
            raise ValueError("CLI contains duplicate JAR names")
        output.mkdir(parents=True)
        shutil.copytree(jdk, output / "runtime", symlinks=True)
        shutil.copytree(editor, output / "editor", symlinks=True)
        javafx_output = output / "editor" / "javafx"
        javafx_output.mkdir()
        for module in EDITOR_MODULES:
            pattern = re.compile(rf"javafx-{module}-[0-9.]+(?:-{re.escape(classifier)})?\.jar")
            for name in javafx_names:
                if pattern.fullmatch(name):
                    shutil.copy2(javafx / name, javafx_output / name)
        lib = output / "automation" / "lib"
        lib.mkdir(parents=True)
        for item, name in zip(jars, names):
            with archive.open(item) as source, (lib / name).open("wb") as target:
                shutil.copyfileobj(source, target)


def main():
    parser = argparse.ArgumentParser(description="Assemble an offline AnimatorFX IntelliJ payload")
    parser.add_argument("--variant", choices=VARIANTS, required=True)
    for name in ("jdk", "editor", "javafx", "cli", "output"):
        parser.add_argument(f"--{name}", type=Path, required=True)
    args = parser.parse_args()
    try:
        assemble(args.variant, args.jdk, args.editor, args.javafx, args.cli, args.output)
    except (OSError, ValueError, zipfile.BadZipFile) as error:
        print(f"Payload assembly failed: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())

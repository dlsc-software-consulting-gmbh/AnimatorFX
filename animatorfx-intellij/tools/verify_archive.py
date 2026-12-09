#!/usr/bin/env python3
import argparse
import sys
import zipfile


def main():
    parser = argparse.ArgumentParser(description="Verify a native AnimatorFX plugin archive")
    parser.add_argument("variant", choices=("mac-arm64", "mac-x86_64", "linux-x86_64", "windows-x86_64"))
    parser.add_argument("archive")
    args = parser.parse_args()
    try:
        with zipfile.ZipFile(args.archive) as archive:
            java = "java.exe" if args.variant.startswith("windows") else "java"
            files = [f"animatorfx-intellij/runtime/bin/{java}"]
            if not args.variant.startswith("windows"):
                files.append("animatorfx-intellij/runtime/lib/jspawnhelper")
            for name in files:
                info = archive.getinfo(name)
                if not args.variant.startswith("windows") and not (info.external_attr >> 16) & 0o100:
                    raise ValueError(f"{name} is not executable")
    except (OSError, KeyError, ValueError, zipfile.BadZipFile) as error:
        print(f"Invalid plugin archive: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())

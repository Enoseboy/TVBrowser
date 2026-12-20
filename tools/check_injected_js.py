# -*- coding: utf-8 -*-
'''Syntax-check the JavaScript text blocks injected by Inject.java using Node.

Usage:
  python tools/check_injected_js.py            (needs node on PATH, or set NODE env var)

Extracts every static final String text block from
app/src/main/java/app/tvbrowser/Inject.java, strips the common indentation
(the way Java text blocks do) and runs `node --check` on each block.
'''
import os
import re
import subprocess
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "app", "src", "main", "java", "app", "tvbrowser", "Inject.java")
NODE = os.environ.get("NODE") or "node"


def main():
    src = open(SRC, encoding="utf-8").read()
    blocks = re.findall(r'static final String (\w+) = """\n(.*?)\n\s*""";', src, re.S)
    if not blocks:
        print("no JS blocks found in Inject.java")
        return 1
    failed = 0
    for name, body in blocks:
        lines = body.split("\n")
        indents = [len(l) - len(l.lstrip(" ")) for l in lines if l.strip()]
        cut = min(indents) if indents else 0
        js = "\n".join(l[cut:] if len(l) >= cut else l for l in lines)
        with tempfile.NamedTemporaryFile("w", suffix=".js", delete=False, encoding="utf-8", newline="\n") as f:
            f.write(js)
            path = f.name
        try:
            r = subprocess.run([NODE, "--check", path], capture_output=True, text=True)
            ok = r.returncode == 0
            print(("OK   " if ok else "FAIL ") + name)
            if not ok:
                failed += 1
                print(r.stderr[:800])
        finally:
            os.unlink(path)
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())

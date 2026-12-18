#!/usr/bin/env python3
"""Embed local screenshots so the installation guide works from Files without network access."""

import base64
import re
import sys
from pathlib import Path

root = Path(__file__).resolve().parents[1]
html = (root / "docs/guide.html").read_text(encoding="utf-8")


def image(m):
    data = (root / "docs/images" / m[1]).read_bytes()
    return 'src="data:image/png;base64,' + base64.b64encode(data).decode("ascii") + '"'


html = re.sub('src="images/([a-z-]+[.]png)"', image, html)
if "<script" in html or "<input" in html or 'src="images/' in html:
    raise SystemExit("检查离线指南的图片和输入项。")
out = Path(sys.argv[1]) if len(sys.argv) > 1 else root / "build/Quickstart.html"
out.parent.mkdir(parents=True, exist_ok=True)
out.write_text(html, encoding="utf-8")

#!/usr/bin/env python3
"""由固定的 AdaptiveTeakUI 快照准备共享 Miuix。"""
import os
from pathlib import Path
import subprocess
import sys

root = Path(__file__).absolute().parents[1]
revision = (root / 'gradle/adaptive-teakui/revision').read_text().strip()
source = Path(os.environ.get('ADAPTIVE_TEAKUI_SOURCE', root / '.local' / f'AdaptiveTeakUI-{revision}'))
script = source / 'tools/setup-miuix.py'
if not script.is_file():
    raise SystemExit('请先运行 python3 tools/setup-adaptive-teakui.py')
subprocess.run([sys.executable, str(script), *sys.argv[1:]], check=True)

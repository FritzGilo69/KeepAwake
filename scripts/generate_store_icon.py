#!/usr/bin/env python3
"""Render the canonical vector artwork as a 512x512 store PNG."""
from pathlib import Path
import cairosvg

root = Path(__file__).resolve().parents[1]
source = root / "assets" / "ng_keepawake_icon.svg"
target = root / "artifacts" / "NG_KeepAwake-512.png"
target.parent.mkdir(parents=True, exist_ok=True)
cairosvg.svg2png(url=str(source), write_to=str(target), output_width=512, output_height=512)
print(f"Generated {target} (512x512)")

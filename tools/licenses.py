#!/usr/bin/env python3
# MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
# SPDX-License-Identifier: GPL-3.0-or-later
"""Writes the page "Licenses" of the start menu: every component that ends up in the APK with the text of its license, as its authors
wrote it. Nothing here makes a text up: a component without one stops the script.

  tools/licenses.py <file with one crate per line, "name version|license"> <cargo registry> <out.txt> <name|license|file[|from|to]>...

Blocks are separated by a form feed: names, license, text, a line each. Components with the same text go together;
those given by hand come first, in their order."""
import re, sys
from pathlib import Path

crates, registry, out, extra = Path(sys.argv[1]), Path(sys.argv[2]), Path(sys.argv[3]), sys.argv[4:]
here = Path(__file__).resolve().parent / "licenses"
groups = {}


def add(name, lic, text):
    text = "\n".join(l.rstrip() for l in text.replace("\r\n", "\n").replace("\f", "\n").strip("\n").split("\n"))
    g = groups.setdefault(re.sub(r"\s+", " ", text).strip(), ([], lic, text))
    if name not in g[0]: g[0].append(name)


def crate_text(name, version, lic):
    d = registry / f"{name}-{version}"
    if not d.is_dir(): sys.exit(f"{d}: not there")
    files = {f.name.upper(): f for f in d.iterdir() if re.match(r"(licen[sc]e|copying|unlicense)", f.name, re.I)}
    # of those that let you choose, MIT; if not, what there is
    for want in (["LICENSE-MIT", "LICENSE-MIT.TXT", "LICENSE-MIT.MD"] if "MIT" in lic else []) + ["LICENSE", "LICENSE.TXT", "LICENSE.MD"] + sorted(files):
        if want in files: return files[want].read_text("utf-8", "replace")
    if (here / f"{name}.txt").is_file(): return (here / f"{name}.txt").read_text("utf-8")
    if "LLVM-exception" in lic:                       # the crates of Wasmtime that forgot theirs: the one of their repository
        for v in registry.glob("cranelift-codegen-0*/LICENSE"): return v.read_text("utf-8")
    sys.exit(f"{name} {version}: no license text")


for e in extra:
    name, lic, file, *cut = e.split("|")
    text = Path(file).read_text("utf-8", "replace")
    if cut:
        a = text.index(cut[0]); text = text[a:text.index(cut[1], a)]
    add(name, lic, text)
for line in sorted(set(l.strip() for l in crates.read_text().splitlines() if "|" in l)):
    who, lic = line.split("|")[:2]
    name, version = who.split()[:2]
    lic = lic.replace(" (*)", "")
    text = crate_text(name, version.lstrip("v"), lic)
    head = text[:3000]
    shown = "Apache-2.0 WITH LLVM-exception" if "LLVM-exception" in lic else "MIT" if "Permission is hereby granted, free of charge" in head else lic
    add(name, shown, text)
blocks = list(groups.values())
out.parent.mkdir(parents=True, exist_ok=True)
out.write_text("\f".join(f"{', '.join(n)}\n{l}\n{t}\n" for n, l, t in blocks), "utf-8")
print(f"{out}: {len(blocks)} texts, {sum(len(b[0]) for b in blocks)} components, {out.stat().st_size // 1024} KB")

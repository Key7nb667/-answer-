#!/usr/bin/env python3
"""从 js/probe_v3.js 或 js/sflep_v1.js 生成 lxsrc 下的 Java 字符串常量类。
用法: python3 tools/gen_probejs.py js/probe_v3.js lxsrc/com/yg/cdrprobe/ProbeJs.java ProbeJs
"""
import sys

if len(sys.argv) != 4:
    print(__doc__); sys.exit(1)

src, dst, cls = sys.argv[1:4]
text = open(src, encoding="utf-8").read()
parts = [p for p in text.split("\n") if p != ""]

def esc(x):
    return x.replace("\\", "\\\\").replace('"', '\\"').replace("\r", "\\r").replace("\t", "\\t")

lines = ["package com.yg.cdrprobe;", "", "final class %s {" % cls,
         "    static final String JS ="]
for i, p in enumerate(parts):
    lines.append('        "%s"%s' % (esc(p), " +" if i < len(parts) - 1 else ";"))
lines.append("}")
open(dst, "w", encoding="utf-8").write("\n".join(lines) + "\n")
print("wrote", dst)

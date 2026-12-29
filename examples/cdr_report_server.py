#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""CDRProbe 登录态回传示例接收端（仅标准库）
运行: python3 cdr_report_server.py [port=8080]
CDRProbe 的“登录态回传地址”填: http://<本机IP>:8080/api/cdr_report
收到的 JSON 保存到 cdr_report.json。请只在可信网络/测试环境使用。
"""
import json, sys, threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

OUT = "cdr_report.json"
LOCK = threading.Lock()

class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        if self.path.rstrip("/") != "/api/cdr_report":
            self.send_response(404); self.end_headers(); return
        n = int(self.headers.get("Content-Length", "0"))
        try:
            data = json.loads(self.rfile.read(n).decode("utf-8"))
        except Exception:
            self.send_response(400); self.end_headers(); return
        with LOCK:
            with open(OUT, "w", encoding="utf-8") as f:
                json.dump(data, f, ensure_ascii=False, indent=1)
        print("saved:", "state=%s tokenLen=%d" % (data.get("state", ""), len(data.get("token", ""))), flush=True)
        self.send_response(200); self.send_header("Content-Type", "application/json")
        self.end_headers(); self.wfile.write(b'{"ok":true}')
    def do_GET(self):
        self.send_response(200); self.end_headers(); self.wfile.write(b'{"ok":true}')
    def log_message(self, *a):
        pass

if __name__ == "__main__":
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8080
    print("http://0.0.0.0:%d/api/cdr_report -> %s" % (port, OUT), flush=True)
    ThreadingHTTPServer(("0.0.0.0", port), Handler).serve_forever()

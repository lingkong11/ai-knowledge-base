#!/usr/bin/env python3
"""
Mock MinIO Server for testing
简单的文件存储服务，模拟 MinIO API
"""
import http.server
import socketserver
import json
import os
import base64
from urllib.parse import urlparse, parse_qs

PORT = 9000
STORAGE_DIR = r"D:\QClaw_workspace\code\ai-knowledge-base\minio-data"

class MinioHandler(http.server.BaseHTTPRequestHandler):
    def log_message(self, format, *args):
        print(f"[Mock MinIO] {format % args}")
    
    def do_PUT(self):
        """处理文件上传"""
        parsed = urlparse(self.path)
        object_name = parsed.path.lstrip('/')
        file_path = os.path.join(STORAGE_DIR, object_name)
        
        os.makedirs(os.path.dirname(file_path), exist_ok=True)
        
        content_length = int(self.headers.get('Content-Length', 0))
        data = self.rfile.read(content_length)
        
        with open(file_path, 'wb') as f:
            f.write(data)
        
        self.send_response(200)
        self.end_headers()
        self.wfile.write(b'{"success": true}')
        print(f"[Upload] {object_name} ({len(data)} bytes)")
    
    def do_GET(self):
        """处理文件下载"""
        parsed = urlparse(self.path)
        object_name = parsed.path.lstrip('/')
        file_path = os.path.join(STORAGE_DIR, object_name)
        
        if os.path.exists(file_path):
            with open(file_path, 'rb') as f:
                data = f.read()
            self.send_response(200)
            self.send_header('Content-Length', len(data))
            self.end_headers()
            self.wfile.write(data)
            print(f"[Download] {object_name} ({len(data)} bytes)")
        else:
            self.send_response(404)
            self.end_headers()
            print(f"[Download] {object_name} NOT FOUND")
    
    def do_DELETE(self):
        """处理文件删除"""
        parsed = urlparse(self.path)
        object_name = parsed.path.lstrip('/')
        file_path = os.path.join(STORAGE_DIR, object_name)
        
        if os.path.exists(file_path):
            os.remove(file_path)
            self.send_response(204)
            print(f"[Delete] {object_name}")
        else:
            self.send_response(404)
        self.end_headers()

if __name__ == '__main__':
    os.makedirs(STORAGE_DIR, exist_ok=True)
    print(f"Mock MinIO Server starting on port {PORT}")
    print(f"Storage directory: {STORAGE_DIR}")
    
    with socketserver.TCPServer(("", PORT), MinioHandler) as httpd:
        print(f"Server running at http://localhost:{PORT}")
        httpd.serve_forever()

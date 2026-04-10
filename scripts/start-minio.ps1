﻿# MinIO 本地启动脚本
# 下载地址: https://min.io/download#/windows

 = "C:\Users\mate\minio.exe"
 = "D:\QClaw_workspace\code\ai-knowledge-base\minio-data"

# 检查 MinIO 是否存在
if (!(Test-Path )) {
    Write-Host "MinIO 未安装，正在下载..." -ForegroundColor Yellow
    Invoke-WebRequest -Uri "https://dl.min.io/server/minio/release/windows-amd64/minio.exe" -OutFile 
    Write-Host "MinIO 下载完成: " -ForegroundColor Green
}

# 创建数据目录
New-Item -ItemType Directory -Force -Path  | Out-Null

# 设置环境变量
 = "minioadmin"
 = "minioadmin123"

# 启动 MinIO
Write-Host "启动 MinIO 服务..." -ForegroundColor Green
Write-Host "  API 地址: http://localhost:9000" -ForegroundColor Cyan
Write-Host "  Console: http://localhost:9001" -ForegroundColor Cyan
Write-Host "  用户名: minioadmin" -ForegroundColor Cyan
Write-Host "  密码: minioadmin123" -ForegroundColor Cyan
Write-Host ""

&  server  --console-address ":9001"

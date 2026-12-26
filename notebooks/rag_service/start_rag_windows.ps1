# 本机 Windows：启动 BGE-M3 + Chroma RAG 服务（Java 默认连 http://127.0.0.1:8001）
# 用法：在仓库根目录或本目录执行 .\notebooks\rag_service\start_rag_windows.ps1

$ErrorActionPreference = "Stop"
$Python = if (Test-Path "D:\WorkSpace\Python314\python.exe") {
    "D:\WorkSpace\Python314\python.exe"
} else {
    "python"
}

$here = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $here

$env:HF_ENDPOINT = "https://hf-mirror.com"
$env:HF_HUB_DOWNLOAD_TIMEOUT = "1200"

Write-Host "Python: $Python"
Write-Host "Workdir: $here"
Write-Host "Starting uvicorn on 127.0.0.1:8001 ..."
& $Python -m uvicorn main:app --host 127.0.0.1 --port 8001

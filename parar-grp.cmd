@echo off
rem Desliga o GRP: encerra backend (porta 8080) e frontend (porta 5173) e para o banco.
cd /d "%~dp0"
powershell -NoProfile -Command "foreach ($p in 8080,5173) { Get-NetTCPConnection -LocalPort $p -State Listen -ErrorAction SilentlyContinue | ForEach-Object { Stop-Process -Id $_.OwningProcess -Force -ErrorAction SilentlyContinue } }"
docker compose -f infra\docker-compose.yml stop postgres
echo GRP desligado.
timeout /t 5 >nul

@echo off
rem Desliga o GRP: fecha as janelas do backend e do frontend e para o banco.
cd /d "%~dp0"
taskkill /fi "WINDOWTITLE eq GRP - Backend*" /t /f >nul 2>&1
taskkill /fi "WINDOWTITLE eq GRP - Frontend*" /t /f >nul 2>&1
docker compose -f infra\docker-compose.yml stop postgres
echo GRP desligado.
timeout /t 5 >nul

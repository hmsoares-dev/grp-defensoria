@echo off
rem Sobe o GRP no Windows: banco (Docker), backend e frontend. Basta dar dois cliques neste arquivo.
chcp 65001 >nul
cd /d "%~dp0"
title GRP - Iniciando

if not defined JAVA_HOME (
  for /d %%d in ("C:\Program Files\Eclipse Adoptium\jdk-25*") do set "JAVA_HOME=%%d"
)

docker info >nul 2>&1
if errorlevel 1 (
  echo Abrindo o Docker Desktop...
  start "" "C:\Program Files\Docker\Docker\Docker Desktop.exe"
)
echo Aguardando o Docker ficar pronto...
:esperaDocker
docker info >nul 2>&1
if errorlevel 1 (
  timeout /t 5 /nobreak >nul
  goto esperaDocker
)

echo Subindo o banco de dados...
docker compose -f infra\docker-compose.yml up -d postgres

echo Subindo o backend e o frontend (duas janelas vao abrir; nao feche essas janelas)...
start "GRP - Backend" /min cmd /k "cd /d "%~dp0backend" && mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=local"
if not exist "frontend\node_modules" (
  start "GRP - Frontend" /min cmd /k "cd /d "%~dp0frontend" && npm install && npm run dev"
) else (
  start "GRP - Frontend" /min cmd /k "cd /d "%~dp0frontend" && npm run dev"
)

echo Aguardando o sistema responder (pode levar 1 minuto)...
:esperaBackend
curl -s -o nul http://localhost:8080/actuator/health
if errorlevel 1 (
  timeout /t 5 /nobreak >nul
  goto esperaBackend
)

start "" http://localhost:5173
echo.
echo GRP no ar em http://localhost:5173
echo Para desligar, use o arquivo parar-grp.cmd.
timeout /t 10 >nul

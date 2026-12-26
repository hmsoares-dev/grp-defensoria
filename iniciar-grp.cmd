@echo off
rem Sobe o GRP no Windows: banco (Docker), backend e frontend, em segundo plano (sem janelas para manter abertas).
rem Basta dar dois cliques neste arquivo. Para desligar, use parar-grp.cmd.
chcp 65001 >nul
cd /d "%~dp0"
title GRP - Iniciando

if not defined JAVA_HOME (
  for /d %%d in ("C:\Program Files\Eclipse Adoptium\jdk-25*") do set "JAVA_HOME=%%d"
)
if not exist logs mkdir logs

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

curl -s -o nul http://localhost:8080/actuator/health
if errorlevel 1 (
  echo Subindo o backend em segundo plano...
  powershell -NoProfile -Command "Start-Process -WindowStyle Hidden -WorkingDirectory '%~dp0backend' -FilePath 'cmd.exe' -ArgumentList '/c .\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=local > ..\logs\backend.log 2>&1'"
) else (
  echo Backend ja estava no ar.
)

curl -s -o nul http://localhost:5173
if errorlevel 1 (
  echo Subindo o frontend em segundo plano...
  rem Instala ou atualiza as dependências do frontend (rápido quando nada mudou), sem mexer no package-lock.json
  pushd frontend
  call npm install --no-audit --no-fund --no-save
  popd
  powershell -NoProfile -Command "Start-Process -WindowStyle Hidden -WorkingDirectory '%~dp0frontend' -FilePath 'cmd.exe' -ArgumentList '/c npm run dev > ..\logs\frontend.log 2>&1'"
) else (
  echo Frontend ja estava no ar.
)

echo Aguardando o sistema responder (pode levar 1 minuto)...
:esperaBackend
curl -s -o nul http://localhost:8080/actuator/health
if errorlevel 1 (
  timeout /t 5 /nobreak >nul
  goto esperaBackend
)
:esperaFrontend
curl -s -o nul http://localhost:5173
if errorlevel 1 (
  timeout /t 3 /nobreak >nul
  goto esperaFrontend
)

start "" http://localhost:5173
echo.
echo GRP no ar em http://localhost:5173
echo Pode fechar esta janela: o sistema continua rodando. Para desligar, use parar-grp.cmd.
timeout /t 10 >nul

@echo off
rem Recupera os dados do GRP a partir de uma cópia de segurança. Dê dois cliques e siga as perguntas.
rem Os dados atuais não são apagados: ficam guardados com outro nome no banco.
chcp 65001 >nul
cd /d "%~dp0"
title GRP - Recuperar cópia de segurança
powershell -NoProfile -ExecutionPolicy Bypass -File infra\recuperar-copia.ps1 %*
echo.
pause

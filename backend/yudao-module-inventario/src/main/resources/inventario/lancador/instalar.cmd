@echo off
rem CTI - instala o lancador de acesso remoto. Basta dar dois cliques.
rem A politica de scripts do Windows fica como esta: o -ExecutionPolicy Bypass vale so para esta execucao.
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0instalar.ps1"
pause

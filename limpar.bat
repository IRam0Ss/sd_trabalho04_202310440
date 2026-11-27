@echo off
REM ============================================================================
REM Script para limpar arquivos compilados (.class), diretorios bin/ e logs
REM temporarios do projeto E.D.E.N. no Windows (equivalente ao limpar.sh)
REM ============================================================================

setlocal
cd /d "%~dp0"

echo Limpando arquivos compilados (.class) e artefatos temporarios...

del /S /Q "*.class" >nul 2>&1

if exist "Cliente\bin" rmdir /S /Q "Cliente\bin"
if exist "Servidor\bin" rmdir /S /Q "Servidor\bin"
if exist "testes\bin" rmdir /S /Q "testes\bin"

if exist "logs_cluster" del /Q "logs_cluster\*.log" >nul 2>&1
if exist ".cluster_pids" del /F /Q ".cluster_pids" >nul 2>&1

echo Concluido! Diretorios de build e logs temporarios foram removidos com sucesso.
endlocal

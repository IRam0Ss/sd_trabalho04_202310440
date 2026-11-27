@echo off
REM Limpa todos os arquivos compilados (.class) do projeto E.D.E.N. P2P
setlocal
cd /d "%~dp0"
del /S /Q "*.class" >nul 2>&1
echo Arquivos .class removidos com sucesso.
endlocal

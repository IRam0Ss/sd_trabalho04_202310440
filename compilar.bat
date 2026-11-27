@echo off
REM ============================================================================
REM E.D.E.N. P2P - Script de compilacao para Windows
REM Apos compilar, execute diretamente na pasta raiz:  java Principal
REM ============================================================================

setlocal
cd /d "%~dp0"

echo === COMPILANDO E.D.E.N. P2P ===
javac -encoding UTF-8 Principal.java utils\*.java protocol\*.java model\*.java view\*.java
if errorlevel 1 (
    echo [ERRO] Falha na compilacao! Verifique se o JDK 8 com JavaFX esta no PATH.
    exit /b 1
)

echo Compilacao concluida com sucesso!
echo Para iniciar um peer, execute:  java Principal
endlocal

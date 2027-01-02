@echo off
setlocal
cd /d "%~dp0" || exit /b 1
type "deploy\capacidade.sh"
echo.
echo Este bloco consulta a disponibilidade em Sao Paulo sem criar recursos.
echo Pressione uma tecla para copia-lo e abrir o console da Oracle.
pause
powershell.exe -NoLogo -NoProfile -Command "Set-Clipboard -Value ((Get-Content -Raw -LiteralPath '.\deploy\capacidade.sh') -replace [char]13,'')"
if errorlevel 1 (
  echo Nao foi possivel copiar. Abra deploy\capacidade.sh e copie manualmente.
  pause
  exit /b 1
)
start "" "https://cloud.oracle.com/?region=sa-saopaulo-1"
echo No console abra Cloud Shell pelo icone de terminal, cole com Ctrl+Shift+V e pressione Enter.
pause

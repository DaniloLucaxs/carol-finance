@echo off
setlocal
cd /d "%~dp0" || exit /b 1
echo Pare o bot manual no IntelliJ ou no terminal antes de instalar.
echo A tarefa inicia no login do Windows. O computador deve ficar ligado.
powershell.exe -NoLogo -NoProfile -File "%~dp0windows.ps1" instalar
if errorlevel 1 (
  echo A instalacao falhou. Confira a mensagem acima.
  pause
  exit /b 1
)
pause

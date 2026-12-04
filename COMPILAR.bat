@echo off
rem Compila o DiscG. Precisa do JDK 21 e de internet (baixa Gradle, NeoForge e Minecraft na 1a vez).
cd /d "%~dp0"
call gradlew.bat build --no-daemon
if errorlevel 1 (
  echo.
  echo *** A compilacao falhou. Copie as linhas de erro acima e mande para o Claude. ***
  pause
  exit /b 1
)
echo.
echo Jar pronto em: %~dp0build\libs\discg-1.1.8.jar
explorer "%~dp0build\libs"
pause

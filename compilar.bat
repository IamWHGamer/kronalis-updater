@echo off
rem Compila o kronalis-updater.jar no Windows (precisa de um JDK 21)
cd /d "%~dp0"
if exist build rmdir /s /q build
mkdir build
javac --release 21 -encoding utf-8 -sourcepath stubs -implicit:none -d build src\com\kronalis\updater\*.java
copy src\updater.properties build\ >nul
xcopy src\fontes build\fontes\ /q >nul
xcopy src\icones build\icones\ /q >nul
xcopy res build\ /e /q >nul
jar cfm kronalis-updater.jar manifest.txt -C build . || (pause & exit /b 1)
echo PRONTO: kronalis-updater.jar
pause

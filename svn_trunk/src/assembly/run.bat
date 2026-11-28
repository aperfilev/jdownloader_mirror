@echo off
setlocal
cd /d "%~dp0"
java "-DROOT=%CD%" -jar "%~dp0JDownloader-sources.jar" %*
exit /b %errorlevel%

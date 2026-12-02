@echo off
setlocal
set "DIR=%~dp0.."
if defined JAVA_HOME (set "JAVA=%JAVA_HOME%\bin\java.exe") else (set "JAVA=java")
"%JAVA%" --enable-native-access=javafx.graphics --module-path "%DIR%\lib" -m com.dlsc.animatorfx.automation/com.dlsc.animatorfx.automation.cli.Main %*
exit /b %errorlevel%

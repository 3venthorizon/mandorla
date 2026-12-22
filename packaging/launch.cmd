@echo off
rem Starts Mandorla Commander without its launcher, which is not signed and which Windows may therefore refuse.
rem javaw.exe of the Java that comes with it is signed by Oracle. The options are those the launcher would use,
rem read from its settings, so that the two stay alike.
setlocal
set "options="
set "module="
for /f "usebackq tokens=1,* delims==" %%a in ("%~dp0app\Mandorla Commander.cfg") do (
   if "%%a"=="java-options" call :option "%%b"
   if "%%a"=="app.mainmodule" set "module=%%b"
)
rem The path tells the app that it was installed or unpacked: it then keeps to one window, and Win+E can start it.
start "" "%~dp0runtime\bin\javaw.exe" %options% "-Djpackage.app-path=%~f0" -m %module% %*
exit /b

:option
set options=%options% %1
exit /b

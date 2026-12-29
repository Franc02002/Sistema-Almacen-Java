@echo off
title Sistema POS de Almacen v1.0 (Java 21 + SQL + Mercado Pago QR)
cd /d "%~dp0"
echo Iniciando Sistema POS de Almacen v1.0...
if not exist "%~dp0target\classes\almacen\Principal.class" (
    echo ERROR: No se encontraron las clases compiladas en target\classes.
    echo Compile el proyecto antes de ejecutar ^(mvn compile o javac^).
    pause
    exit /b 1
)
java -cp "%~dp0target\classes;%~dp0lib\*" almacen.Principal
if errorlevel 1 pause

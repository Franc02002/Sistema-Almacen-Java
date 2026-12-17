@echo off
title Sistema POS de Almacen v3.0 (Java 21 + SQL + Mercado Pago QR)
cd /d "%~dp0"
echo Iniciando Sistema POS de Almacen v3.0...
java -cp "%~dp0target\classes;%~dp0lib\*" almacen.Principal
if errorlevel 1 pause

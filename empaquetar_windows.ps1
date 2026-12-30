<#
.SYNOPSIS
    Compila y empaqueta Sistema POS de Almacén v1.0 para Windows usando jpackage (JDK 21).
.DESCRIPTION
    Genera una imagen ejecutable autocontenida (app-image con JRE incluido) en dist\SistemaAlmacenPOS\
    que no requiere que el comercio tenga Java instalado.
    Si se pasa -TipoInstalador exe o msi (requiere WiX Toolset instalado), genera un instalador Windows.
#>
param(
    [ValidateSet("app-image", "exe", "msi")]
    [string]$TipoInstalador = "app-image",
    [string]$Version = "1.0.0"
)

$ErrorActionPreference = "Stop"
$raiz = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $raiz

function Resolver-HerramientaJdk([string]$nombre) {
    $cmd = Get-Command $nombre -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $candidatos = @(
        "$env:JAVA_HOME\bin\$nombre.exe",
        "C:\Program Files\Java\jdk-21\bin\$nombre.exe"
    )
    foreach ($c in $candidatos) {
        if ($c -and (Test-Path $c)) { return $c }
    }
    $buscado = Get-ChildItem "C:\Program Files\Java" -Filter "$nombre.exe" -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($buscado) { return $buscado.FullName }
    throw "No se encontró '$nombre.exe'. Instale JDK 21 o configure JAVA_HOME."
}

$javac = Resolver-HerramientaJdk "javac"
$jarExe = Resolver-HerramientaJdk "jar"
$jpackage = Resolver-HerramientaJdk "jpackage"

Write-Host "==> Compilando fuentes Java 21..." -ForegroundColor Cyan
$classesDir = Join-Path $raiz "target\classes"
if (Test-Path $classesDir) { Remove-Item $classesDir -Recurse -Force }
New-Item -ItemType Directory -Path $classesDir -Force | Out-Null

$sources = Get-ChildItem -Path (Join-Path $raiz "src\main\java") -Recurse -Filter *.java | ForEach-Object { $_.FullName }
& $javac --release 21 -encoding UTF-8 -cp (Join-Path $raiz "lib\*") -d $classesDir @sources
if ($LASTEXITCODE -ne 0) { throw "Error de compilación javac." }

Copy-Item (Join-Path $raiz "src\main\resources\*") $classesDir -Recurse -Force

Write-Host "==> Preparando carpeta de entrada para jpackage..." -ForegroundColor Cyan
$distDir = Join-Path $raiz "dist"
$inputDir = Join-Path $distDir "input"
$outputDir = Join-Path $distDir "salida"
if (Test-Path $inputDir) { Remove-Item $inputDir -Recurse -Force }
if (Test-Path $outputDir) { Remove-Item $outputDir -Recurse -Force }
New-Item -ItemType Directory -Path $inputDir, $outputDir -Force | Out-Null

$appJar = Join-Path $inputDir "sistema-almacen-pos-$Version.jar"
& $jarExe --create --file $appJar --main-class almacen.Principal -C $classesDir .
if ($LASTEXITCODE -ne 0) { throw "Error al crear el JAR principal." }

Copy-Item (Join-Path $raiz "lib\*.jar") $inputDir -Force

Write-Host "==> Ejecutando jpackage ($TipoInstalador)..." -ForegroundColor Cyan
$argsJpackage = @(
    "--type", $TipoInstalador,
    "--name", "SistemaAlmacenPOS",
    "--app-version", $Version,
    "--vendor", "Sistema POS de Almacen",
    "--description", "Sistema de Gestion de Almacen y Punto de Venta",
    "--input", $inputDir,
    "--main-jar", "sistema-almacen-pos-$Version.jar",
    "--main-class", "almacen.Principal",
    "--dest", $outputDir,
    "--java-options", "-Dfile.encoding=UTF-8"
)

if ($TipoInstalador -ne "app-image") {
    $argsJpackage += @("--win-shortcut", "--win-menu", "--win-dir-chooser")
}

& $jpackage @argsJpackage
if ($LASTEXITCODE -ne 0) { throw "Error al ejecutar jpackage." }

Write-Host "`nOK: Paquete generado en $outputDir" -ForegroundColor Green
Get-ChildItem $outputDir | Select-Object Name, LastWriteTime

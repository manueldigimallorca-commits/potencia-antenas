# Genera un keystore de release y los secretos para GitHub Actions.
# Uso:  .\scripts\create-keystore.ps1
#       .\scripts\create-keystore.ps1 -Alias miAlias -Output .\keystore\release.keystore

param(
    [string]$Alias = "potencia-antenas",
    [string]$Output = ".\keystore\release.keystore",
    [string]$Dname = "CN=Potencia Antenas, OU=Personal, O=Personal, L=Eivissa, ST=Illes Balears, C=ES"
)

$ErrorActionPreference = "Stop"

$keytool = (Get-Command keytool -ErrorAction SilentlyContinue).Source
if (-not $keytool -and $env:JAVA_HOME) {
    $candidate = Join-Path $env:JAVA_HOME "bin\keytool.exe"
    if (Test-Path $candidate) { $keytool = $candidate }
}
if (-not $keytool) {
    throw "No se encuentra keytool. Instala un JDK (17+) o define JAVA_HOME."
}

$outputDir = Split-Path -Parent $Output
if (-not $outputDir) { $outputDir = "." }
New-Item -ItemType Directory -Force -Path $outputDir | Out-Null

if (Test-Path $Output) {
    throw "Ya existe $Output. No lo sobrescribo: si lo pierdes no podrás actualizar la app. Borra el archivo a mano si de verdad quieres regenerarlo."
}

# Contraseña alfanumérica para evitar problemas al copiarla a GitHub Secrets.
$chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
$password = -join (1..28 | ForEach-Object { $chars[(Get-Random -Maximum $chars.Length)] })

& $keytool -genkeypair -v `
    -keystore $Output `
    -alias $Alias `
    -keyalg RSA `
    -keysize 4096 `
    -validity 10000 `
    -storepass $password `
    -keypass $password `
    -dname $Dname
if ($LASTEXITCODE -ne 0) { throw "keytool falló con código $LASTEXITCODE" }

$resolved = (Resolve-Path $Output).Path
$bytes = [System.IO.File]::ReadAllBytes($resolved)
$base64 = [Convert]::ToBase64String($bytes)

$dir = Split-Path -Parent $resolved
$b64File = Join-Path $dir "KEYSTORE_BASE64.txt"
$secretsFile = Join-Path $dir "SECRETOS.txt"

Set-Content -Path $b64File -Value $base64 -NoNewline -Encoding Ascii

$secrets = @"
Potencia Antenas - secretos de firma
Generado: $(Get-Date -Format "yyyy-MM-dd HH:mm:ss")

Guarda este archivo en un lugar seguro y NO lo subas al repositorio.

Nombre del secreto       Valor
------------------------ ----------------------------------------------------
KEYSTORE_BASE64          (contenido del archivo KEYSTORE_BASE64.txt)
KEYSTORE_PASSWORD        $password
KEY_ALIAS                $Alias
KEY_PASSWORD             $password

Ruta del keystore: $resolved

GitHub: Settings -> Secrets and variables -> Actions -> New repository secret
Copia KEYSTORE_BASE64.txt completo (una sola linea) en el secreto KEYSTORE_BASE64.
"@
Set-Content -Path $secretsFile -Value $secrets -Encoding UTF8

Write-Host ""
Write-Host "Keystore creado: $resolved" -ForegroundColor Green
Write-Host "Secretos:        $secretsFile" -ForegroundColor Green
Write-Host ""
Write-Host "Copia la carpeta 'keystore' a un lugar seguro (gestor de contraseñas, copia cifrada)." -ForegroundColor Yellow
Write-Host "Si pierdes el keystore, tendrás que desinstalar la app para actualizarla y perderás los datos." -ForegroundColor Yellow
Write-Host ""
Write-Host "Ahora añade los 4 secretos en GitHub y haz push a main." -ForegroundColor Cyan

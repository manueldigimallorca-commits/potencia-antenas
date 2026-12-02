# Inicializa el repositorio git y lo publica en GitHub.
# Uso: .\scripts\publish.ps1 -Remote https://github.com/TU_USUARIO/potencia-antenas.git

param(
    [Parameter(Mandatory = $true)]
    [string]$Remote,
    [string]$Branch = "main"
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path ".git")) {
    git init
    git branch -M $Branch
}

git add .

$pending = git status --porcelain
if ($pending) {
    git commit -m "Potencia Antenas: primera version"
}

$existing = git remote
if ($existing -contains "origin") {
    git remote set-url origin $Remote
} else {
    git remote add origin $Remote
}

git push -u origin $Branch

Write-Host ""
Write-Host "Codigo publicado en $Remote" -ForegroundColor Green
Write-Host "Siguiente paso: genera el keystore con .\scripts\create-keystore.ps1 y anade los secretos." -ForegroundColor Cyan

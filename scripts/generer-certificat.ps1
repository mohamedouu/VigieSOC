# Cree un certificat TLS auto-signe pour https://localhost (developpement et demonstration seulement).
# - fichiers : nginx/certs/localhost.pem et nginx/certs/localhost.key (ignores par Git) ;
# - ne remplace jamais un certificat existant sans -Force ;
# - utilise l'openssl de Git pour Windows s'il existe, sinon le conteneur alpine/openssl.
# Usage : powershell -ExecutionPolicy Bypass -File scripts\generer-certificat.ps1 [-Force]
param([switch] $Force)
$ErrorActionPreference = 'Stop'

$dossier = Join-Path (Split-Path -Parent $PSScriptRoot) 'nginx\certs'
$certificat = Join-Path $dossier 'localhost.pem'
$cle = Join-Path $dossier 'localhost.key'

if ((Test-Path -LiteralPath $certificat) -or (Test-Path -LiteralPath $cle)) {
    if (-not $Force) {
        Write-Host 'Un certificat existe deja dans nginx\certs : relancez avec -Force pour le remplacer.'
        exit 0
    }
    Remove-Item -LiteralPath $certificat, $cle -Force -ErrorAction SilentlyContinue
}
New-Item -ItemType Directory -Force -Path $dossier | Out-Null

# Certificat RSA 2048, valable 825 jours, pour localhost et 127.0.0.1 (subjectAltName : exige par les navigateurs)
$arguments = @(
    'req', '-x509', '-newkey', 'rsa:2048', '-sha256', '-days', '825', '-nodes',
    '-subj', '/CN=localhost',
    '-addext', 'subjectAltName=DNS:localhost,IP:127.0.0.1',
    '-addext', 'keyUsage=digitalSignature,keyEncipherment',
    '-addext', 'extendedKeyUsage=serverAuth'
)

$openssl = @(
    "$env:ProgramFiles\Git\usr\bin\openssl.exe",
    "$env:ProgramFiles\Git\mingw64\bin\openssl.exe"
) | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1

if ($openssl) {
    & $openssl @arguments -keyout $cle -out $certificat
} else {
    Write-Host 'openssl introuvable : utilisation du conteneur alpine/openssl.'
    docker run --rm -v "${dossier}:/certs" alpine/openssl @arguments -keyout /certs/localhost.key -out /certs/localhost.pem
}
if ($LASTEXITCODE -ne 0) { throw 'La generation du certificat a echoue.' }

Write-Host "Certificat cree : $certificat"
Write-Host 'Le navigateur affichera un avertissement pour ce certificat local : voir README.md.'

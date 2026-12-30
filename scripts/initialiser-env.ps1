# Cree le fichier .env avec des secrets aleatoires.
# - ne remplace jamais un fichier .env existant ;
# - n'affiche aucun secret.
# Usage : powershell -ExecutionPolicy Bypass -File scripts\initialiser-env.ps1
$ErrorActionPreference = 'Stop'

$chemin = Join-Path (Split-Path -Parent $PSScriptRoot) '.env'
if (Test-Path -LiteralPath $chemin) {
    Write-Host 'Le fichier .env existe deja : il n''est pas modifie.'
    exit 0
}

$generateur = [System.Security.Cryptography.RandomNumberGenerator]::Create()

function New-OctetsBase64([int] $taille) {
    $octets = New-Object byte[] $taille
    $generateur.GetBytes($octets)
    return [Convert]::ToBase64String($octets)
}

# Lettres, chiffres, tiret et souligne : aucun caractere special pour Docker Compose
function New-MotDePasse {
    return (New-OctetsBase64 24).Replace('+', '-').Replace('/', '_')
}

$lignes = @(
    '# Secrets locaux de VigieSOC : ne jamais commiter ce fichier.'
    "VIGIESOC_DB_ADMIN_MOT_DE_PASSE=$(New-MotDePasse)"
    "VIGIESOC_DB_MIGRATION_MOT_DE_PASSE=$(New-MotDePasse)"
    "VIGIESOC_DB_APP_MOT_DE_PASSE=$(New-MotDePasse)"
    "VIGIESOC_CLE_CHIFFREMENT=$(New-OctetsBase64 32)"
    'VIGIESOC_ADMIN_IDENTIFIANT=admin'
    "VIGIESOC_ADMIN_MOT_DE_PASSE_INITIAL=$(New-MotDePasse)"
    "VIGIESOC_DEMO_MOT_DE_PASSE=$(New-MotDePasse)"
)

# UTF-8 sans BOM : Docker Compose lit mal un fichier .env avec BOM
[System.IO.File]::WriteAllText($chemin, ($lignes -join "`n") + "`n", (New-Object System.Text.UTF8Encoding $false))

Write-Host 'Fichier .env cree avec des secrets aleatoires.'
Write-Host 'Le mot de passe temporaire du premier administrateur est dans .env (VIGIESOC_ADMIN_MOT_DE_PASSE_INITIAL).'

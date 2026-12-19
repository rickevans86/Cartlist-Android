# Run on your own Windows PC with JDK 17 and GitHub CLI installed.
# Creates the key outside the repository. It never prints the password or key.
[CmdletBinding()]
param([switch]$RepairSecrets)
$ErrorActionPreference = 'Stop'
$repo = 'rickevans86/Cartlist-Android'
$dir = Join-Path $HOME '.cartlist-signing'
$ks = Join-Path $dir 'cartlist-release.p12'
$cert = Join-Path $dir 'cartlist-release.der'
$gh = (Get-Command gh -ErrorAction Stop).Source
$keytool = (Get-Command keytool -ErrorAction Stop).Source

function Check-Exit([string]$Action) {
    if ($LASTEXITCODE -ne 0) { throw "$Action failed (exit $LASTEXITCODE)." }
}
function Read-PlainPassword([string]$Prompt) {
    $secure = Read-Host $Prompt -AsSecureString
    $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr); $secure.Dispose() }
}
function Set-ActionSecret([string]$Name, [string]$Value) {
    # Pass exact bytes over stdin, not command arguments or a plaintext file.
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $gh
    $psi.Arguments = "secret set $Name --repo $repo"
    $psi.UseShellExecute = $false
    $psi.RedirectStandardInput = $true
    $p = [Diagnostics.Process]::Start($psi)
    try {
        $p.StandardInput.Write($Value)
        $p.StandardInput.Close()
        $p.WaitForExit()
        if ($p.ExitCode -ne 0) { throw "Could not set $Name." }
    } finally { $p.Dispose() }
}

& $gh auth status --hostname github.com
Check-Exit 'GitHub authentication (run gh auth login first)'
$secretJson = & $gh secret list --repo $repo --json name
Check-Exit 'Listing repository secrets'
$secretNames = @($secretJson | ConvertFrom-Json | ForEach-Object { $_.name })
$variableJson = & $gh variable list --repo $repo --json name,value
Check-Exit 'Listing repository variables'
$pin = @($variableJson | ConvertFrom-Json | Where-Object { $_.name -eq 'CARTLIST_SIGNING_CERT_SHA256' }) | Select-Object -First 1
$existing = ($secretNames -contains 'CARTLIST_KEYSTORE_BASE64') -or ($secretNames -contains 'CARTLIST_KEYSTORE_PASSWORD')
if (($pin -or $existing) -and -not (Test-Path $ks)) {
    throw "Signing is already configured or partially configured. Restore the ORIGINAL keystore at $ks. Do not create a replacement."
}
if ($existing -and -not $pin) {
    throw 'Existing signing secrets lack a pinned certificate. Verify the original signing key before proceeding.'
}
New-Item -ItemType Directory -Force -Path $dir | Out-Null
$password = $null
try {
    if (Test-Path $ks) {
        $password = Read-PlainPassword 'Enter the existing keystore password'
    } else {
        Write-Host 'Choose a strong password and save it separately in your password manager.'
        $password = Read-PlainPassword 'New keystore password (16+ printable ASCII characters)'
        if ($password.Length -lt 16 -or $password -notmatch '^[\x21-\x7E]+$') { throw 'Use at least 16 printable ASCII characters, without spaces.' }
        $confirm = Read-PlainPassword 'Confirm password'
        if ($password -cne $confirm) { throw 'Passwords do not match.' }
        $confirm = $null
        $env:CARTLIST_BOOTSTRAP_PASSWORD = $password
        & $keytool -genkeypair -alias cartlist -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=Cartlist Android Release' -storetype PKCS12 -keystore $ks -storepass:env CARTLIST_BOOTSTRAP_PASSWORD
        Check-Exit 'Creating signing key'
    }
    $env:CARTLIST_BOOTSTRAP_PASSWORD = $password
    & $keytool -exportcert -alias cartlist -storetype PKCS12 -keystore $ks -storepass:env CARTLIST_BOOTSTRAP_PASSWORD -file $cert
    Check-Exit 'Exporting public signing certificate'
    $fingerprint = (Get-FileHash -Algorithm SHA256 -LiteralPath $cert).Hash.ToLowerInvariant()
    if ($pin -and (($pin.value -replace '[:\s]','').ToLowerInvariant() -ne $fingerprint)) { throw 'Certificate differs from the pinned signing identity. Nothing uploaded.' }
    if (-not $pin) {
        & $gh variable set CARTLIST_SIGNING_CERT_SHA256 --repo $repo --body $fingerprint
        Check-Exit 'Pinning signing certificate'
    }
    if ($RepairSecrets -or $secretNames -notcontains 'CARTLIST_KEYSTORE_PASSWORD') {
        Set-ActionSecret 'CARTLIST_KEYSTORE_PASSWORD' $password
    }
    if ($RepairSecrets -or $secretNames -notcontains 'CARTLIST_KEYSTORE_BASE64') {
        Set-ActionSecret 'CARTLIST_KEYSTORE_BASE64' ([Convert]::ToBase64String([IO.File]::ReadAllBytes($ks)))
    }
    Write-Host "Signing configured. Public SHA-256 certificate: $fingerprint"
    Write-Host "BACK UP $ks securely AND retain its password. Never commit or share the private key."
    Write-Host 'Open GitHub Actions and rerun the build, or run:'
    Write-Host "gh workflow run android.yml --repo $repo --ref main"
} finally {
    Remove-Item Env:CARTLIST_BOOTSTRAP_PASSWORD -ErrorAction SilentlyContinue
    $password = $null
    $confirm = $null
}

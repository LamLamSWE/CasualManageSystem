param(
    [switch]$StartServer,
    [switch]$ApplyAuditMigration
)

$ErrorActionPreference = 'Stop'
$workspaceRoot = Split-Path -Parent $PSScriptRoot
$securePassword = $null
$passwordPointer = [IntPtr]::Zero
$previousEnvironment = @{}
$originalLocation = Get-Location
foreach ($name in @('DB_URL', 'DB_USERNAME', 'DB_PASSWORD')) {
    $previousEnvironment[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
}

try {
    if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
        throw 'Maven was not found on PATH.'
    }

    Set-Location $workspaceRoot
    $env:DB_URL = 'jdbc:mariadb://127.0.0.1:3307/casual_manage_system'
    $env:DB_USERNAME = Read-Host 'MariaDB username'
    if ([string]::IsNullOrWhiteSpace($env:DB_USERNAME)) {
        throw 'MariaDB username is required.'
    }

    $securePassword = Read-Host 'MariaDB password' -AsSecureString
    $passwordPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
    $env:DB_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($passwordPointer)

    & mvn -pl server -am install -DskipTests
    if ($LASTEXITCODE -ne 0) {
        throw "Maven build/install failed with exit code $LASTEXITCODE."
    }

    if ($ApplyAuditMigration) {
        & mvn -pl server exec:java '-Dexec.mainClass=com.casualmanage.server.database.AuditMigrationMain'
        if ($LASTEXITCODE -ne 0) {
            throw "Audit migration failed with exit code $LASTEXITCODE."
        }
    }

    & mvn -pl server exec:java '-Dexec.mainClass=com.casualmanage.server.database.DatabaseConnectivityCheckMain'
    if ($LASTEXITCODE -ne 0) {
        throw "MariaDB schema check failed with exit code $LASTEXITCODE."
    }

    if ($StartServer) {
        & mvn -pl server exec:java '-Dexec.mainClass=com.casualmanage.server.ServerMain'
        if ($LASTEXITCODE -ne 0) {
            throw "Server stopped with exit code $LASTEXITCODE."
        }
    }
}
finally {
    if ($passwordPointer -ne [IntPtr]::Zero) {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($passwordPointer)
    }
    Remove-Item Env:DB_PASSWORD -ErrorAction SilentlyContinue
    Remove-Item Env:DB_USERNAME -ErrorAction SilentlyContinue
    Remove-Item Env:DB_URL -ErrorAction SilentlyContinue
    foreach ($name in @('DB_URL', 'DB_USERNAME', 'DB_PASSWORD')) {
        $previousValue = $previousEnvironment[$name]
        if ($null -ne $previousValue) {
            [Environment]::SetEnvironmentVariable($name, $previousValue, 'Process')
        }
    }
    Set-Location $originalLocation
}

#Requires -RunAsAdministrator
param(
    [string]$InstanceRoot = "$env:APPDATA\.minecraft"
)

$principal = New-Object Security.Principal.WindowsPrincipal([Security.Principal.WindowsIdentity]::GetCurrent())
if (-not $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
    $argList = @("-NoProfile", "-ExecutionPolicy", "Bypass", "-File", "`"$PSCommandPath`"")
    if ($PSBoundParameters.ContainsKey("InstanceRoot")) {
        $argList += @("-InstanceRoot", "`"$InstanceRoot`"")
    }
    Start-Process -FilePath "powershell.exe" -Verb RunAs -ArgumentList ($argList -join " ")
    exit
}

$candidates = @(
    (Join-Path $InstanceRoot "mods"),
    (Join-Path $InstanceRoot "libraries"),
    (Join-Path $InstanceRoot "versions")
)

foreach ($dir in $candidates) {
    if (Test-Path -LiteralPath $dir) {
        Write-Host "[OK] Opening: $dir" -ForegroundColor Green
        Start-Process -FilePath "explorer.exe" -ArgumentList "`"$dir`""
    } else {
        Write-Host "[SKIP] Not found: $dir" -ForegroundColor Yellow
    }
}

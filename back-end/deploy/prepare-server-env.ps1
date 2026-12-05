param(
    [Parameter(Mandatory = $true)]
    [string]$EnvFile,
    [switch]$DisableWebSearch
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path -LiteralPath $EnvFile)) {
    throw "Environment file not found: $EnvFile"
}

$content = Get-Content -LiteralPath $EnvFile -Raw
$tokenNames = @(
    "CARGO_AUTH_INTERNAL_TOKEN",
    "CARGO_PERMISSION_INTERNAL_TOKEN",
    "CARGO_ORGANIZATION_INTERNAL_TOKEN",
    "CARGO_VEHICLE_INTERNAL_TOKEN",
    "CARGO_AUCTION_INTERNAL_TOKEN",
    "CARGO_FLASH_SALE_INTERNAL_TOKEN"
)

foreach ($name in $tokenNames) {
    $pattern = "(?m)^$([Regex]::Escape($name))="
    if ($content -notmatch $pattern) {
        $value = ([Guid]::NewGuid().ToString("N") + [Guid]::NewGuid().ToString("N"))
        Add-Content -LiteralPath $EnvFile -Value "$name=$value"
        $content += "`n$name=$value"
        Write-Output "Added $name"
    }
}

$optionalValues = [ordered]@{
    "DASHSCOPE_API_KEY" = ""
    "DASHSCOPE_BASE_URL" = "https://dashscope.aliyuncs.com/compatible-mode/v1"
    "CARGO_WEB_SEARCH_ENABLED" = "false"
    "TAVILY_API_KEY" = ""
    "LANGFUSE_PUBLIC_KEY" = ""
    "LANGFUSE_SECRET_KEY" = ""
    "LANGFUSE_BASE_URL" = "http://host.docker.internal:3000"
}

foreach ($entry in $optionalValues.GetEnumerator()) {
    $pattern = "(?m)^$([Regex]::Escape($entry.Key))="
    if ($content -notmatch $pattern) {
        Add-Content -LiteralPath $EnvFile -Value "$($entry.Key)=$($entry.Value)"
        $content += "`n$($entry.Key)=$($entry.Value)"
        Write-Output "Added $($entry.Key)"
    }
}

if ($DisableWebSearch) {
    $lines = @(Get-Content -LiteralPath $EnvFile)
    $found = $false
    $lines = foreach ($line in $lines) {
        if ($line -match "^CARGO_WEB_SEARCH_ENABLED=") {
            $found = $true
            "CARGO_WEB_SEARCH_ENABLED=false"
        } else {
            $line
        }
    }
    if (-not $found) {
        $lines += "CARGO_WEB_SEARCH_ENABLED=false"
    }
    Set-Content -LiteralPath $EnvFile -Value $lines -Encoding UTF8
    Write-Output "Disabled external web-search fallback"
}

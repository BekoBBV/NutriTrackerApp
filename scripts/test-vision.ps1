<#
  Phase 0 test: can a Cloudflare vision model READ a Bulgarian nutrition label?

  Usage (from the project root, in PowerShell):
    .\scripts\test-vision.ps1
    .\scripts\test-vision.ps1 -Model "@cf/qwen/qwen3.8-27b" -Image "samples\other.jpg"

  Reads CF_ACCOUNT_ID and CF_API_TOKEN from .env, so no key is ever typed into
  this file. This is a throwaway test; the real call lives in Java from Phase 1.
#>
param(
    [string]$Model = "@cf/google/gemma-4-26b-a4b-it",
    [string]$Image = "samples\label-bg-banana-juice.jpg",
    # Gemma 4 "thinks" before answering; thinking tokens count against this limit.
    [int]$MaxTokens = 1500,
    # Ask the model to skip the thinking step (shorter, cheaper, faster answers).
    [switch]$NoThinking,
    # Optional: save Cloudflare's raw "result" JSON here (used as a unit-test fixture).
    [string]$SaveTo
)

$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot -Parent

# --- 1. Load KEY=VALUE lines from .env into this process only -------------
Get-Content (Join-Path $root ".env") | ForEach-Object {
    if ($_ -match '^\s*([A-Z_]+)\s*=\s*(.*)\s*$') {
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], "Process")
    }
}
if (-not $env:CF_ACCOUNT_ID -or -not $env:CF_API_TOKEN) {
    throw "CF_ACCOUNT_ID or CF_API_TOKEN is empty in .env"
}

# --- 2. Image -> base64 data URI (same idea the backend will use) ---------
$imgPath = Join-Path $root $Image
$bytes   = [IO.File]::ReadAllBytes($imgPath)
$mime    = if ($imgPath -match '\.png$') { "image/png" } elseif ($imgPath -match '\.webp$') { "image/webp" } else { "image/jpeg" }
$dataUri = "data:$mime;base64," + [Convert]::ToBase64String($bytes)
Write-Host ("Image: {0} ({1:N0} KB)" -f $Image, ($bytes.Length / 1KB))

# --- 3. Prompt: READ only, never calculate --------------------------------
# The model must copy what is printed. Missing values are null, so Java can
# later decide what to do (e.g. convert kJ -> kcal itself).
$prompt = @"
You are reading a food nutrition label. The label may be in Bulgarian (Cyrillic) or another language.
Extract ONLY the values printed in the "per 100 g" or "per 100 ml" column. Do not use the per-portion column.
Do NOT calculate or estimate anything. If a value is not printed, use null.
Bulgarian hints: Енергийна стойност = energy, Мазнини = fat, наситени мастни киселини = saturated fat,
Въглехидрати = carbohydrates, от които захари = of which sugars, Белтъци = protein, Сол = salt, Фибри = fiber.
Numbers use a dot as decimal separator in your answer (the label may use a comma).
Answer with ONLY this JSON object, no markdown, no extra text:
{"productName": string|null, "per100Unit": "g"|"ml", "energyKj": number|null, "energyKcal": number|null,
 "fatG": number|null, "saturatedFatG": number|null, "carbsG": number|null, "sugarsG": number|null,
 "proteinG": number|null, "saltG": number|null, "fiberG": number|null, "servingSize": string|null}
"@

# OpenAI-style "messages" with an image_url content part.
$request = @{
    messages = @(
        @{
            role    = "user"
            content = @(
                @{ type = "text"; text = $prompt },
                @{ type = "image_url"; image_url = @{ url = $dataUri } }
            )
        }
    )
    max_tokens  = $MaxTokens
    temperature = 0
}
if ($NoThinking) {
    # Gemma's chat template reads this flag (OpenAI-compatible servers pass it through).
    $request.chat_template_kwargs = @{ enable_thinking = $false }
}
$body = $request | ConvertTo-Json -Depth 10

# --- 4. Call Cloudflare --------------------------------------------------
$uri     = "https://api.cloudflare.com/client/v4/accounts/$($env:CF_ACCOUNT_ID)/ai/run/$Model"
$headers = @{ Authorization = "Bearer $($env:CF_API_TOKEN)" }
Write-Host "Model: $Model"

$sw = [Diagnostics.Stopwatch]::StartNew()
try {
    # Send UTF-8 bytes explicitly: Windows PowerShell 5.1 would otherwise mangle Cyrillic.
    $web = Invoke-WebRequest -UseBasicParsing -Method Post -Uri $uri -Headers $headers `
        -ContentType "application/json; charset=utf-8" `
        -Body ([Text.Encoding]::UTF8.GetBytes($body))
    # ...and decode the reply as UTF-8 ourselves, for the same reason.
    $json = [Text.Encoding]::UTF8.GetString($web.RawContentStream.ToArray())
    $resp = $json | ConvertFrom-Json
} catch {
    Write-Host "Request failed:" -ForegroundColor Red
    if ($_.ErrorDetails) { Write-Host $_.ErrorDetails.Message } else { Write-Host $_.Exception.Message }
    exit 1
}
$sw.Stop()

if ($SaveTo) {
    # Keep Cloudflare's own JSON for "result" untouched (UTF-8, no BOM).
    $resultJson = ($resp.result | ConvertTo-Json -Depth 20)
    [IO.File]::WriteAllText((Join-Path $root $SaveTo), $resultJson, (New-Object Text.UTF8Encoding $false))
    Write-Host "Saved raw result to $SaveTo"
}

$choice = $resp.result.choices[0]
Write-Host ("Took {0:N1} s | finish_reason={1} | tokens in/out={2}/{3} | neurons={4:N1}" -f `
    $sw.Elapsed.TotalSeconds, $choice.finish_reason, $resp.result.usage.prompt_tokens, `
    $resp.result.usage.completion_tokens, $resp.result.usage.neurons)
if ($choice.message.reasoning_content) {
    Write-Host ("(model also produced {0} chars of hidden reasoning)" -f $choice.message.reasoning_content.Length)
}
Write-Host "--- answer ---"
$choice.message.content

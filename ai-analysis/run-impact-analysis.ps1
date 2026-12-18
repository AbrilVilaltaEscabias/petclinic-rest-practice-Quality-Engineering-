param(
    [string]$OutputDir = "ai-analysis/reports"
)

$ErrorActionPreference = "Stop"

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
Set-Location $repoRoot

$reportsPath = Join-Path $repoRoot $OutputDir
New-Item -ItemType Directory -Force -Path $reportsPath | Out-Null

$contextFile = Join-Path $reportsPath "git-context.txt"
$mdReport = Join-Path $reportsPath "impact-analysis.md"
$htmlReport = Join-Path $reportsPath "impact-analysis.html"

# Recull el context real dels darrers canvis (backend i, si existeix, frontend)
$ctx = New-Object System.Text.StringBuilder
[void]$ctx.AppendLine("=== DARRERS COMMITS (BACKEND) ===")
[void]$ctx.AppendLine((git log -n 10 --oneline | Out-String))

$hasParent = $true
git rev-parse --verify HEAD~1 *> $null
if ($LASTEXITCODE -ne 0) { $hasParent = $false }

[void]$ctx.AppendLine("=== RESUM DE FITXERS MODIFICATS A L'ULTIM COMMIT ===")
if ($hasParent) {
    [void]$ctx.AppendLine((git diff --stat HEAD~1..HEAD | Out-String))
    [void]$ctx.AppendLine("=== DIFF DE L'ULTIM COMMIT (LIMITAT A 250 LINIES) ===")
    $diffLines = git diff HEAD~1..HEAD | Select-Object -First 250
    [void]$ctx.AppendLine(($diffLines | Out-String))
} else {
    [void]$ctx.AppendLine((git show --stat HEAD | Out-String))
}

$frontendDir = Join-Path $repoRoot "frontend"
if (Test-Path (Join-Path $frontendDir ".git")) {
    [void]$ctx.AppendLine("=== DARRERS COMMITS (FRONTEND) ===")
    [void]$ctx.AppendLine((git -C $frontendDir log -n 5 --oneline | Out-String))
}

[System.IO.File]::WriteAllText($contextFile, $ctx.ToString(), [System.Text.UTF8Encoding]::new($false))

$prompt = @'
Actua com un Quality Engineer senior fent una analisi d'impacte i estrategia de proves basada en risc en catala per al projecte Spring PetClinic (backend REST + frontend Angular + pipeline CI/CD).

Llegeix el resum de canvis recents a @ai-analysis/reports/git-context.txt i inspecciona el codi del repositori (per exemple @Jenkinsfile , @pom.xml , @src/main/resources/application.properties , @src/main/java/org/springframework/samples/petclinic/security/BasicAuthenticationConfig.java , @postman/PetClinic.postman_collection.json i @playwright/tests/smoke.spec.ts ).
NO editis ni creis cap fitxer: respon nomes amb l'informe en format Markdown estructurat.

L'informe ha de respondre explícitament totes aquestes preguntes amb dades concretes dels fitxers reals del projecte:
1. **Quines funcionalitats poden haver quedat afectades?**
2. **Quins components tenen mes risc de regressio?**
3. **Quines proves ja existents s'haurien de tornar a executar?** (indicant nivells: unitaries/integracio JUnit, frontend Karma, API Newman, E2E Playwright)
4. **Quines proves noves seria convenient crear?**
5. **Quin nivell de prioritat haurien de tenir aquestes proves?** (Critica / Alta / Mitjana / Baixa amb justificacio basada en risc)
6. **Quina es la seguretat de l'aplicacio?** (avaluant autenticacio/autoritzacio, configuracio de `petclinic.security.enable`, CORS, validacions de dades/codis HTTP, gestio de credencials al pipeline i possibles riscos pendents)
'@

$copilotCmd = Join-Path $PSScriptRoot "node_modules\.bin\copilot.cmd"
if (-not (Test-Path $copilotCmd)) {
    throw "No s'ha trobat copilot.cmd a $copilotCmd. Executa 'npm ci' dins d'ai-analysis/."
}

Write-Host "Executant GitHub Copilot CLI en mode headless..."

$prevEAP = $ErrorActionPreference
$ErrorActionPreference = "Continue"
$output = & $copilotCmd `
    --prompt $prompt `
    --silent `
    --no-color `
    --no-ask-user `
    --trust-folder `
    --disable-builtin-mcps `
    --allow-all-tools `
    --deny-tool=write `
    2>&1
$exitCode = $LASTEXITCODE
$ErrorActionPreference = $prevEAP

if ($exitCode -ne 0) {
    $output | ForEach-Object { Write-Host $_ }
    throw "GitHub Copilot CLI ha fallat amb codi $exitCode"
}

$markdown = ($output | Out-String).Trim()
if ([string]::IsNullOrWhiteSpace($markdown)) {
    throw "GitHub Copilot CLI no ha retornat cap contingut."
}

[System.IO.File]::WriteAllText($mdReport, $markdown, [System.Text.UTF8Encoding]::new($false))

Add-Type -AssemblyName System.Web
$encoded = [System.Web.HttpUtility]::HtmlEncode($markdown)
$timestamp = (Get-Date).ToString("yyyy-MM-dd HH:mm:ss")
$html = @"
<!DOCTYPE html>
<html lang="ca">
<head>
  <meta charset="utf-8" />
  <title>AI Impact Analysis - PetClinic</title>
  <style>
    body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; margin: 2rem auto; max-width: 960px; line-height: 1.55; color: #1f2328; background: #ffffff; padding: 0 1rem; }
    header { border-bottom: 2px solid #0969da; margin-bottom: 1.5rem; padding-bottom: 0.75rem; }
    h1 { margin: 0 0 0.25rem 0; font-size: 1.6rem; color: #0969da; }
    .meta { color: #59636e; font-size: 0.9rem; }
    pre { white-space: pre-wrap; word-wrap: break-word; background: #f6f8fa; border: 1px solid #d0d7de; border-radius: 8px; padding: 1.25rem; font-family: Consolas, "Courier New", monospace; font-size: 0.92rem; }
  </style>
</head>
<body>
  <header>
    <h1>AI Impact Analysis &amp; Risk-Based Test Strategy</h1>
    <div class="meta">Generat amb GitHub Copilot CLI (mode headless) &middot; $timestamp</div>
  </header>
  <pre>$encoded</pre>
</body>
</html>
"@

[System.IO.File]::WriteAllText($htmlReport, $html, [System.Text.UTF8Encoding]::new($false))

Write-Host "Informe generat a:"
Write-Host " - $mdReport"
Write-Host " - $htmlReport"
Write-Host "------------------------------------------------------------"
Write-Host $markdown

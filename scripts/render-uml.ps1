param(
    [string]$PlantUmlJar = $env:PLANTUML_JAR
)

$ErrorActionPreference = 'Stop'
if (-not $PlantUmlJar -or -not (Test-Path -LiteralPath $PlantUmlJar -PathType Leaf)) {
    throw 'Provide a PlantUML JAR via -PlantUmlJar or PLANTUML_JAR.'
}

$umlDirectory = Join-Path $PSScriptRoot '..\doc\uml'
$sources = @(Get-ChildItem -LiteralPath $umlDirectory -Filter '*.puml' | Sort-Object Name)
& java '-Djava.awt.headless=true' -jar $PlantUmlJar -charset UTF-8 -checkonly @($sources.FullName)
if ($LASTEXITCODE -ne 0) { throw 'PlantUML syntax check failed.' }

$temporary = New-Item -ItemType Directory -Path (Join-Path ([IO.Path]::GetTempPath()) ([guid]::NewGuid()))
try {
    $overview = @($sources | Where-Object { $_.BaseName -in @('packages', 'domain-model') })
    foreach ($format in @('svg', 'png')) {
        & java '-Djava.awt.headless=true' -jar $PlantUmlJar -charset UTF-8 "-t$format" -o $temporary.FullName @($overview.FullName)
        if ($LASTEXITCODE -ne 0) { throw "PlantUML $format failed" }
    }
    & python -X utf8 (Join-Path $PSScriptRoot 'render-uml.py') $temporary.FullName
    if ($LASTEXITCODE -ne 0) { throw 'UML layout failed' }
} finally {
    Get-ChildItem -LiteralPath $temporary.FullName -File | Remove-Item
    Remove-Item -LiteralPath $temporary.FullName
}
Write-Output "Rendered $($sources.Count) sources. Check the PNG files before committing."

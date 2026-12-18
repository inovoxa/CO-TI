<#
  CTI - instala o lançador de acesso remoto para o usuário atual (não precisa ser administrador).
  Dê dois cliques em instalar.cmd (ele chama este script).
  Copia esta pasta para %LOCALAPPDATA%\CTI\acesso e registra o endereço cti-acesso:// no Windows.
  Coloque antes, nesta mesma pasta, os programas que você usa (tvnviewer.exe, aspia_client.exe...): eles são copiados junto.
#>
$ErrorActionPreference = 'Stop'
$destino = Join-Path $env:LOCALAPPDATA 'CTI\acesso'
New-Item -ItemType Directory -Force -Path $destino | Out-Null

$manter = Join-Path $destino 'config.json'
foreach ($f in Get-ChildItem -Path $PSScriptRoot -File) {
    # um config.json já ajustado neste computador não é sobrescrito
    if ($f.Name -eq 'config.json' -and (Test-Path $manter)) {
        $novo = Get-Content -Raw -Encoding UTF8 $f.FullName | ConvertFrom-Json
        $atual = Get-Content -Raw -Encoding UTF8 $manter | ConvertFrom-Json
        $atual.servidor = $novo.servidor
        # programas novos desta versão entram; os caminhos já ajustados aqui ficam
        foreach ($prop in $novo.programas.PSObject.Properties) {
            if (-not $atual.programas.PSObject.Properties[$prop.Name]) {
                $atual.programas | Add-Member -NotePropertyName $prop.Name -NotePropertyValue $prop.Value
            }
        }
        $atual | ConvertTo-Json -Depth 5 | Set-Content -Encoding UTF8 $manter
        continue
    }
    Copy-Item -Force $f.FullName $destino
}

# arquivo baixado vem marcado como "da internet"; tira a marca para o Windows não bloquear o lançador
Get-ChildItem -Path $destino -File | Unblock-File

$script = Join-Path $destino 'cti-acesso.ps1'
$base = 'HKCU:\Software\Classes\cti-acesso'
New-Item -Force -Path "$base\shell\open\command" | Out-Null
Set-ItemProperty -Path $base -Name '(default)' -Value 'URL:CTI Acesso remoto'
Set-ItemProperty -Path $base -Name 'URL Protocol' -Value ''
$ps = Join-Path $env:SystemRoot 'System32\WindowsPowerShell\v1.0\powershell.exe'
Set-ItemProperty -Path "$base\shell\open\command" -Name '(default)' `
    -Value ('"{0}" -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File "{1}" "%1"' -f $ps, $script)

Write-Host ''
Write-Host "Lançador instalado em $destino" -ForegroundColor Green
Write-Host 'No navegador, na primeira vez, marque "Sempre permitir" ao abrir o cti-acesso.'
Write-Host 'Para mudar o caminho de um programa, edite o config.json dessa pasta.'

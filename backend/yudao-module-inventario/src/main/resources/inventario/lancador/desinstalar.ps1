# CTI - remove o lançador de acesso remoto do usuário atual
Remove-Item -Recurse -Force 'HKCU:\Software\Classes\cti-acesso' -ErrorAction SilentlyContinue
Remove-Item -Recurse -Force (Join-Path $env:LOCALAPPDATA 'CTI\acesso') -ErrorAction SilentlyContinue
Write-Host 'Lançador de acesso remoto removido.'

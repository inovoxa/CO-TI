<#
  CTI - lançador de acesso remoto
  O navegador abre cti-acesso://abrir/<ticket> quando o técnico clica em "Acesso remoto" na ficha da máquina.
  Este script troca o ticket (uso único, 60 s) pela conexão no servidor do CTI e abre o programa já conectado.

  Segurança:
  - o endereço do servidor vem só do config.json desta pasta, nunca do link;
  - o servidor escolhe o programa pela chave (tightvnc, aspia...), e o executável é o que está no config.json;
  - endereço e argumentos são conferidos antes de executar.
#>
param([string]$Link)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Windows.Forms

function Show-Aviso([string]$texto, [string]$icone = 'Warning') {
    [System.Windows.Forms.MessageBox]::Show($texto, 'CTI - Acesso remoto', 'OK', $icone) | Out-Null
}

# Junta argumentos numa linha de comando do Windows com as aspas certas (regras do CommandLineToArgvW)
function Join-Argumentos([string[]]$lista) {
    $partes = foreach ($a in $lista) {
        if ($a -ne '' -and $a -notmatch '[\s"]') { $a; continue }
        $s = '"'
        $barras = 0
        foreach ($c in $a.ToCharArray()) {
            if ($c -eq '\') { $barras++; continue }
            if ($c -eq '"') { $s += ('\' * ($barras * 2 + 1)) + '"' }
            else { $s += ('\' * $barras) + $c }
            $barras = 0
        }
        $s + ('\' * ($barras * 2)) + '"'
    }
    $partes -join ' '
}

try {
    $m = [regex]::Match($Link, '^cti-acesso:(//)?(abrir/)?([A-Za-z0-9_-]{40,60})/?$')
    if (-not $m.Success) { Show-Aviso 'Link de acesso remoto inválido.'; exit 1 }
    $ticket = $m.Groups[3].Value

    $config = Get-Content -Raw -Encoding UTF8 (Join-Path $PSScriptRoot 'config.json') | ConvertFrom-Json
    $servidor = ([string]$config.servidor).TrimEnd('/')
    if ($servidor -notmatch '^https?://[A-Za-z0-9.\-]+(:\d{1,5})?$') { Show-Aviso 'Servidor do CTI inválido no config.json.'; exit 1 }

    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    if ($config.ignorarCertificado -eq $true) {
        [Net.ServicePointManager]::ServerCertificateValidationCallback = { $true }
    }

    $corpo = @{ ticket = $ticket } | ConvertTo-Json -Compress
    try {
        $r = Invoke-RestMethod -Method Post -Uri "$servidor/admin-api/inventario/acesso-remoto/resgatar" `
            -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($corpo)) -TimeoutSec 20
    } catch {
        Show-Aviso ("Não foi possível falar com o CTI em $servidor.`n`n" + $_.Exception.Message +
            "`n`nSe o certificado do servidor não for reconhecido por este computador, instale-o ou ponha `"ignorarCertificado`": true no config.json.")
        exit 1
    }
    if ($r.code -ne 0) { Show-Aviso ([string]$r.msg); exit 1 }
    $c = $r.data

    $chave = [string]$c.programa
    if ($chave -notmatch '^[a-z]{2,20}$') { Show-Aviso 'Resposta do servidor inválida.'; exit 1 }
    $alvo = [string]$c.alvo
    if ($alvo -notmatch '^[0-9A-Za-z][0-9A-Za-z.\-:\[\]]{0,99}$') { Show-Aviso 'Endereço da máquina inválido.'; exit 1 }
    $argumentos = @($c.argumentos | ForEach-Object { [string]$_ })
    foreach ($a in $argumentos) {
        if ($a -match "[`r`n`0]") { Show-Aviso 'Resposta do servidor inválida.'; exit 1 }
    }

    $exe = [string]$config.programas.$chave
    if (-not $exe) { Show-Aviso "O programa '$chave' não está no config.json deste computador."; exit 1 }
    if (-not [IO.Path]::IsPathRooted($exe)) {
        $local = Join-Path $PSScriptRoot $exe
        if (Test-Path $local) { $exe = $local }
        else {
            $achado = Get-Command $exe -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
            if ($achado) { $exe = $achado.Source }
        }
    }
    if (-not (Test-Path $exe)) {
        Show-Aviso "Não encontrei o programa '$chave' ($exe).`nCopie o executável para $PSScriptRoot ou ajuste o caminho no config.json."
        exit 1
    }

    if ($chave -eq 'rdp' -and $c.rdpUsuario) {
        # a credencial vai para o Gerenciador de Credenciais só durante a conexão
        $alvoCred = "TERMSRV/$alvo"
        Start-Process cmdkey.exe -ArgumentList (Join-Argumentos @("/generic:$alvoCred", "/user:$($c.rdpUsuario)", "/pass:$($c.rdpSenha)")) -WindowStyle Hidden -Wait
        Start-Process $exe -ArgumentList (Join-Argumentos $argumentos)
        Start-Sleep -Seconds 20
        Start-Process cmdkey.exe -ArgumentList (Join-Argumentos @("/delete:$alvoCred")) -WindowStyle Hidden -Wait
    } else {
        Start-Process $exe -ArgumentList (Join-Argumentos $argumentos) -WorkingDirectory (Split-Path $exe)
    }
} catch {
    Show-Aviso ("Erro no lançador de acesso remoto:`n" + $_.Exception.Message)
    exit 1
}

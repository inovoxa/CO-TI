@echo off
setlocal EnableExtensions
title Ferramenta de Limpeza e Reparo

:: ===============================================================
:: Duas etapas:
::  1) ETAPA DO USUARIO (sem elevacao): perguntas, senha salva da
::     impressora compartilhada, arquivos recentes e %%temp%%.
::     Precisa rodar na conta de quem usa o computador: o
::     Gerenciador de Credenciais e as pastas sao de cada usuario.
::  2) ETAPA DO SISTEMA (elevada): spooler, RPC/SMB da impressao,
::     Windows Update, DISM, SFC, CHKDSK, limpeza de disco e rede.
::
:: Use com DUPLO CLIQUE, na conta do usuario. Quando o Windows pedir,
:: digite a senha de administrador (a do tecnico serve).
:: Nao use "Executar como administrador" com outra conta: a senha da
:: impressora iria para a conta errada.
:: ===============================================================

if /i "%~1"=="ELEVADO" goto :SISTEMA

set "HOSTIMP="
set "USRIMP="
set "COMPAT=0"
set "REDE=0"
set "JA_ELEVADO=0"
fltmc >nul 2>&1
if %errorlevel% equ 0 set "JA_ELEVADO=1"

echo ===================================================
echo      FERRAMENTA DE LIMPEZA E REPARO
echo ===================================================
echo.
echo ATENCAO: feche seus programas e salve seus trabalhos.
echo Impressoes pendentes na fila serao canceladas.
echo.
if "%JA_ELEVADO%"=="1" (
    echo [AVISO] O script ja abriu como administrador, na conta "%USERNAME%".
    echo         A senha da impressora e a limpeza de recentes e temporarios
    echo         valem so para essa conta. Se o usuario do computador for
    echo         outro, feche e abra com duplo clique, sem "Executar como
    echo         administrador".
    echo.
)

:: ---------------------------------------------------------------
:: PERGUNTAS
:: ---------------------------------------------------------------
echo --- 1. IMPRESSORA COMPARTILHADA ---------------------
echo Se a impressora de outro computador da o erro
echo "Nome de usuario ou senha incorretos", informe o nome
echo ou IP do computador que COMPARTILHA a impressora.
echo Exemplos: PC-RECEPCAO  ou  192.168.0.10
set /p "HOSTIMP=Nome ou IP (Enter para pular): "
:: Aceita tambem "\\PC-RECEPCAO\HP": fica so com o nome do computador
if defined HOSTIMP for /f "tokens=1 delims=\ " %%h in ("%HOSTIMP%") do set "HOSTIMP=%%h"
:: So letras, numeros, ponto e hifen (o nome vai para comandos e para a etapa elevada)
if defined HOSTIMP (
    echo %HOSTIMP%| findstr /r /x "[A-Za-z0-9.-]*" >nul || (
        echo [AVISO] Nome invalido: "%HOSTIMP%". A correcao da impressora sera ignorada.
        set "HOSTIMP="
    )
)

if defined HOSTIMP (
    echo.
    echo Informe uma conta COM SENHA que exista no computador %HOSTIMP%.
    echo O Windows 11 recusa contas sem senha.
    echo Exemplo: %HOSTIMP%\joao   ^(Enter para nao salvar credencial^)
    set /p "USRIMP=Usuario: "
    echo.
    echo Modo de compatibilidade: necessario se o computador ou a
    echo impressora usa Windows antigo, acesso sem senha ^(convidado^)
    echo ou nao suporta assinatura SMB.
    echo ATENCAO: reduz a seguranca e fica ativo ate ser desfeito.
    echo Use apenas em rede confiavel.
    choice /c SN /n /m "Ativar modo de compatibilidade? [S/N]: "
    if errorlevel 2 (set "COMPAT=0") else (set "COMPAT=1")
)
echo.

echo --- 2. REDE ----------------------------------------
echo A redefinicao de rede corrige internet que nao conecta,
echo mas pode apagar IP fixo e exigir reconfigurar VPNs.
choice /c SN /n /m "Deseja redefinir a rede no final? [S/N]: "
if errorlevel 2 (set "REDE=0") else (set "REDE=1")
echo.
echo ===================================================
echo.

:: ---------------------------------------------------------------
:: ETAPA DO USUARIO
:: ---------------------------------------------------------------
echo [Usuario 1/3] Limpando a pasta Recent (Arquivos recentes)...
del /q /f "%APPDATA%\Microsoft\Windows\Recent\*.*" >nul 2>&1

echo [Usuario 2/3] Limpando a pasta %%temp%% do usuario...
del /q /f /s "%temp%\*.*" >nul 2>&1
for /d %%i in ("%temp%\*") do rmdir /q /s "%%i" >nul 2>&1

echo [Usuario 3/3] Senha salva da impressora compartilhada...
if defined HOSTIMP (
    call :CREDENCIAIS
) else (
    echo        Ignorado ^(nenhum computador informado^).
)
echo.

:: ---------------------------------------------------------------
:: Passa para a etapa do sistema
:: ---------------------------------------------------------------
set "HOSTARG=%HOSTIMP%"
if not defined HOSTARG set "HOSTARG=-"
if "%JA_ELEVADO%"=="1" (
    call :SISTEMA ELEVADO %HOSTARG% %COMPAT% %REDE%
    exit /b
)
echo Agora o Windows vai pedir a senha de administrador para a
echo etapa do sistema. Ela continua em outra janela.
powershell -NoProfile -Command "try { Start-Process -FilePath '%~f0' -ArgumentList 'ELEVADO','%HOSTARG%','%COMPAT%','%REDE%' -Verb RunAs -ErrorAction Stop } catch { exit 1 }"
if %errorlevel% neq 0 (
    echo.
    echo [AVISO] A elevacao foi cancelada. So a etapa do usuario foi feita.
    pause
)
exit /b


:: ===============================================================
:: ETAPA DO SISTEMA (elevada)
:: ===============================================================
:SISTEMA
setlocal
set "HOSTIMP=%~2"
if "%HOSTIMP%"=="-" set "HOSTIMP="
set "COMPAT=%~3"
set "REDE=%~4"
set "FALHAS=0"
title Ferramenta de Limpeza e Reparo - etapa do sistema

fltmc >nul 2>&1
if %errorlevel% neq 0 (
    echo [ERRO] Esta etapa precisa de administrador.
    pause
    exit /b 1
)

echo ===================================================
echo      ETAPA DO SISTEMA
echo ===================================================
echo.

:: ---------------------------------------------------------------
echo [1/14] Criando ponto de restauracao do sistema...
:: O Windows so cria 1 ponto a cada 24h e exige a Protecao do
:: Sistema ativada; se falhar, o script apenas avisa e continua.
powershell -NoProfile -Command "Checkpoint-Computer -Description 'Antes da Limpeza e Reparo' -RestorePointType MODIFY_SETTINGS -ErrorAction Stop" >nul 2>&1
if %errorlevel% neq 0 (
    echo [AVISO] Ponto de restauracao nao criado ^(Protecao do Sistema desativada ou ja existe um nas ultimas 24h^).
)

echo [2/14] Limpando a pasta Temp do Sistema...
del /q /f /s "%SystemRoot%\Temp\*.*" >nul 2>&1
for /d %%i in ("%SystemRoot%\Temp\*") do rmdir /q /s "%%i" >nul 2>&1

:: ---------------------------------------------------------------
echo [3/14] Ajustes do sistema para a impressora compartilhada...
if defined HOSTIMP (
    call :IMPRESSORA_SISTEMA
) else (
    echo        Ignorado ^(nenhum computador informado^).
)

:: ---------------------------------------------------------------
echo [4/14] Limpando o spooler de impressao (todas as impressoras)...
:: Resolve trabalhos travados ("Excluindo...", "Erro - Imprimindo").
net stop spooler /y >nul 2>&1
del /q /f /s "%SystemRoot%\System32\spool\PRINTERS\*.*" >nul 2>&1
net start spooler >nul 2>&1
if %errorlevel% neq 0 (
    echo [AVISO] O servico de spooler nao reiniciou. Reinicie o computador.
    set "FALHAS=1"
)

:: ---------------------------------------------------------------
echo [5/14] Redefinindo os componentes do Windows Update...
:: Corrige atualizacoes que travam, falham sempre ou ficam em loop.
net stop wuauserv /y >nul 2>&1
net stop bits /y >nul 2>&1
net stop cryptsvc /y >nul 2>&1
del /q /f /s "%SystemRoot%\SoftwareDistribution\Download\*.*" >nul 2>&1
for /d %%i in ("%SystemRoot%\SoftwareDistribution\Download\*") do rmdir /q /s "%%i" >nul 2>&1
if exist "%SystemRoot%\System32\catroot2.old" rmdir /q /s "%SystemRoot%\System32\catroot2.old" >nul 2>&1
ren "%SystemRoot%\System32\catroot2" catroot2.old >nul 2>&1
net start cryptsvc >nul 2>&1
net start bits >nul 2>&1
net start wuauserv >nul 2>&1

:: ---------------------------------------------------------------
echo [6/14] Limpando o cache de DNS...
ipconfig /flushdns >nul 2>&1

echo [7/14] Sincronizando o relogio com o servidor de hora...
:: Relogio errado causa "Sua conexao nao e particular", falha no
:: Windows Update e no login em sites e sistemas.
net start w32time >nul 2>&1
w32tm /resync /force >nul 2>&1
if %errorlevel% neq 0 (
    echo [AVISO] Nao foi possivel sincronizar a hora. Verifique a rede.
)

echo [8/14] Reconstruindo o cache de icones...
ie4uinit.exe -show >nul 2>&1

:: ---------------------------------------------------------------
echo [9/14] Executando a Limpeza de Disco (Cleanmgr)...
:: Marca as categorias do perfil 1 (/sagerun:1). Ficam de fora:
:: Downloads e Lixeira (arquivos do usuario) e Instalacoes anteriores
:: do Windows (Windows.old: apagar impede voltar a versao anterior).
set "VC=HKLM\SOFTWARE\Microsoft\Windows\CurrentVersion\Explorer\VolumeCaches"
for /f "delims=" %%k in ('reg query "%VC%" ^| findstr /i /v /c:"DownloadsFolder" /c:"Recycle Bin" /c:"Previous Installations"') do (
    reg add "%%k" /v StateFlags0001 /t REG_DWORD /d 2 /f >nul 2>&1
)
:: Remove a marca das excluidas, caso uma versao antiga do script tenha marcado
for %%c in ("DownloadsFolder" "Recycle Bin" "Previous Installations") do (
    reg delete "%VC%\%%~c" /v StateFlags0001 /f >nul 2>&1
)
cleanmgr /sagerun:1

:: ---------------------------------------------------------------
echo [10/14] Verificando erros no disco (CHKDSK)...
:: Modo /scan: verifica com o Windows ligado, sem reiniciar.
:: Codigos: 0 sem erros; 1 corrigiu; 2 so limpeza pendente (normal);
:: 3 ou mais: nao conseguiu verificar ou corrigir.
chkdsk %SystemDrive% /scan
if %errorlevel% geq 3 (
    echo [AVISO] Foram encontrados problemas no disco que precisam de reparo.
    echo         Execute "chkdsk %SystemDrive% /f" e reinicie o computador.
    set "FALHAS=1"
)

:: ---------------------------------------------------------------
echo [11/14] Reparando a imagem do sistema (DISM RestoreHealth)...
echo Requer internet. Este processo pode demorar varios minutos...
dism /online /cleanup-image /restorehealth
if %errorlevel% neq 0 (
    echo [AVISO] O DISM RestoreHealth terminou com erro ^(codigo %errorlevel%^).
    set "FALHAS=1"
)

echo [12/14] Removendo componentes antigos de atualizacoes (DISM)...
:: Sem /ResetBase: as atualizacoes instaladas continuam podendo ser desinstaladas.
dism /online /cleanup-image /startcomponentcleanup
if %errorlevel% neq 0 (
    echo [AVISO] A limpeza de componentes terminou com erro ^(codigo %errorlevel%^).
    set "FALHAS=1"
)

:: ---------------------------------------------------------------
echo [13/14] Verificando integridade dos arquivos (SFC /scannow)...
echo Este processo pode demorar alguns minutos...
:: O SFC devolve erro tambem quando CORRIGIU arquivos: o resultado
:: que vale e a frase que ele mostra na tela.
set "SFC_AVISO=0"
sfc /scannow
if %errorlevel% neq 0 set "SFC_AVISO=1"

:: ---------------------------------------------------------------
:: Fica por ultimo porque derruba a conexao, e o DISM precisa dela.
if "%REDE%"=="1" (
    echo [14/14] Redefinindo a rede ^(Winsock e TCP/IP^)...
    netsh winsock reset >nul 2>&1
    netsh int ip reset >nul 2>&1
    ipconfig /flushdns >nul 2>&1
) else (
    echo [14/14] Redefinicao de rede ignorada.
)

:: ---------------------------------------------------------------
echo.
echo ===================================================
if "%FALHAS%"=="0" (
    echo      PROCESSO CONCLUIDO COM SUCESSO!
) else (
    echo      PROCESSO CONCLUIDO COM AVISOS - veja acima.
)
echo ===================================================
if "%SFC_AVISO%"=="1" (
    echo O SFC encontrou arquivos com problema. Se a mensagem dele disse
    echo que os reparou, esta resolvido. Se disse que NAO conseguiu,
    echo rode o script de novo depois de reiniciar.
    echo Log: %SystemRoot%\Logs\CBS\CBS.log
    echo.
)
if defined HOSTIMP (
    echo Ajustes que FICAM ATIVOS para a impressora compartilhada:
    echo  - Protocolo RPC da impressao por Named Pipes.
    if "%COMPAT%"=="1" (
        echo  - MODO DE COMPATIBILIDADE SMB: o computador aceita pastas e
        echo    impressoras sem assinatura e sem senha de QUALQUER maquina.
        echo    Para desfazer, como administrador:
        echo    reg add "HKLM\SYSTEM\CurrentControlSet\Services\LanmanWorkstation\Parameters" /v RequireSecuritySignature /t REG_DWORD /d 1 /f
        echo    reg delete "HKLM\SYSTEM\CurrentControlSet\Services\LanmanWorkstation\Parameters" /v AllowInsecureGuestAuth /f
        echo    reg delete "HKLM\SOFTWARE\Policies\Microsoft\Windows\LanmanWorkstation" /v AllowInsecureGuestAuth /f
    )
    echo.
    echo Depois de reiniciar, teste a impressora de %HOSTIMP%.
    echo Se ainda falhar, remova a impressora e adicione de novo
    echo digitando \\%HOSTIMP% no Explorador de Arquivos.
    echo.
)
if "%REDE%%COMPAT%"=="00" (
    echo Recomenda-se reiniciar o computador.
) else (
    echo REINICIE O COMPUTADOR para aplicar as correcoes.
)
pause
endlocal
exit /b


:: ===============================================================
:: ETAPA DO USUARIO: senha salva para o computador da impressora
:: ===============================================================
:CREDENCIAIS
:: Uma senha antiga ou errada salva no Gerenciador de Credenciais e
:: enviada automaticamente e causa "usuario ou senha incorretos".
:: Remove so as credenciais de rede desse computador.
set "QTD=0"
for /f "tokens=1,*" %%a in ('cmdkey /list ^| findstr /i /r /c:"Domain:target=%HOSTIMP%$" /c:"Domain:target=%HOSTIMP%\."') do (
    cmdkey /delete:"%%b" >nul 2>&1
    set /a QTD+=1
)
echo        Credenciais antigas removidas: %QTD%

:: Encerra a conexao aberta com o computador, que pode estar presa
:: a um usuario antigo.
net use "\\%HOSTIMP%\IPC$" /delete /y >nul 2>&1

:: Salva a credencial correta do computador que compartilha.
if defined USRIMP (
    echo        Digite a senha da conta %USRIMP% quando solicitado:
    cmdkey /add:%HOSTIMP% /user:%USRIMP% /pass
)
goto :eof


:: ===============================================================
:: ETAPA DO SISTEMA: ajustes da impressao compartilhada
:: ===============================================================
:IMPRESSORA_SISTEMA
:: Protocolo RPC da impressao: forca o uso de Named Pipes.
:: Correcao conhecida para os erros 0x0000011b, 0x00000709 e
:: 0x00000bcb ao conectar impressoras compartilhadas.
set "RPC=HKLM\SOFTWARE\Policies\Microsoft\Windows NT\Printers\RPC"
reg add "%RPC%" /v RpcUseNamedPipeProtocol /t REG_DWORD /d 1 /f >nul 2>&1
reg add "%RPC%" /v RpcProtocols /t REG_DWORD /d 7 /f >nul 2>&1
reg add "%RPC%" /v ForceKerberosForRpc /t REG_DWORD /d 0 /f >nul 2>&1
echo        Protocolo RPC de impressao ajustado.

:: Modo de compatibilidade (opcional - reduz a seguranca).
:: O Windows 11 24H2 passou a exigir assinatura SMB e a bloquear
:: acesso de convidado (sem senha) por padrao.
if "%COMPAT%"=="1" (
    reg add "HKLM\SYSTEM\CurrentControlSet\Services\LanmanWorkstation\Parameters" /v RequireSecuritySignature /t REG_DWORD /d 0 /f >nul 2>&1
    reg add "HKLM\SYSTEM\CurrentControlSet\Services\LanmanWorkstation\Parameters" /v AllowInsecureGuestAuth /t REG_DWORD /d 1 /f >nul 2>&1
    reg add "HKLM\SOFTWARE\Policies\Microsoft\Windows\LanmanWorkstation" /v AllowInsecureGuestAuth /t REG_DWORD /d 1 /f >nul 2>&1
    echo        Modo de compatibilidade SMB ativado.
)
goto :eof

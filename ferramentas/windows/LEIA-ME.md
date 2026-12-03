# Ferramenta de limpeza e reparo do Windows

`limpeza_e_reparo.bat`: para o técnico usar na máquina do usuário (direto ou pelo acesso remoto da ficha do ativo).
Não é distribuído pelo CO-TI; publique na Base de Conhecimento com o arquivo anexado.

## Quando usar

- Impressora compartilhada de outro computador dá "Nome de usuário ou senha incorretos" ou os erros 0x0000011b,
  0x00000709 ou 0x00000bcb.
- Impressão travada na fila ("Excluindo...", "Erro - Imprimindo").
- Windows Update falha sempre, trava ou fica em loop.
- Sites não abrem, "Sua conexão não é particular" ou relógio errado.
- Internet não conecta (com a opção de redefinir a rede).
- Ícones em branco, disco cheio ou suspeita de arquivos do sistema corrompidos.

## Antes de começar

- O usuário salva o trabalho e fecha os programas; a fila de impressão será apagada.
- Leva de 20 a 40 minutos (DISM e SFC) e precisa de internet.

## Como executar

1. Copie o arquivo para a máquina.
2. Com o **usuário logado**, dê **duplo clique**. Não use "Executar como administrador" com a sua conta: a senha da
   impressora iria para a conta errada.
3. Responda às perguntas:
   - **Impressora compartilhada**: nome ou IP do computador que compartilha (ex.: `PC-RECEPCAO`), ou Enter para pular.
     Se informar, uma conta **com senha** desse computador (ex.: `PC-RECEPCAO\joao`).
   - **Modo de compatibilidade**: só para Windows antigo ou compartilhamento sem senha. Reduz a segurança e fica ativo
     até ser desfeito.
   - **Redefinir a rede**: só se a internet não conecta; apaga IP fixo e pode exigir reconfigurar VPN.
4. Quando o Windows pedir, digite a senha de administrador; a etapa do sistema continua em outra janela.
5. Leia os avisos do final e **reinicie o computador**.

## O que faz

- **Na conta do usuário**: limpa arquivos recentes e temporários; troca a senha salva do computador da impressora.
- **No sistema**: ponto de restauração; temporários do Windows; fila de impressão; protocolo da impressão compartilhada;
  Windows Update; cache de DNS; relógio; cache de ícones; Limpeza de Disco (sem Downloads, Lixeira e Windows.old);
  CHKDSK; DISM; SFC; rede (se escolhido).

## Avisos no final

- **CHKDSK com problemas**: `chkdsk C: /f` como administrador e reinicie.
- **SFC não conseguiu reparar**: reinicie e rode de novo; se persistir, anexe `C:\Windows\Logs\CBS\CBS.log` ao chamado.
- **Impressora ainda falha**: remova e adicione de novo digitando `\\NOME-DO-COMPUTADOR` no Explorador de Arquivos.
- **Desfazer o modo de compatibilidade**: os comandos aparecem na tela no fim do script.

Registre no chamado o que foi feito e os avisos que apareceram.

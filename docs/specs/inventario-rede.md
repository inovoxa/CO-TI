# Inventário: descoberta de rede (F3c-1)

Usa o IPDiscover que já existe no agente OCS (Windows e Unix): o próprio agente varre a sub-rede dele (ARP/ICMP), sem
instalar nada novo. Referência: `Apache/Ocsinventory/Server/Capacities/Ipdiscover.pm` do OCS Inventory NG 2.12.6
(GPL-2.0-or-later; ver NOTICE).

## Protocolo

1. **Escolha do varredor:** no PROLOG, se o agente vai mandar inventário (`SEND`), o CO-TI olha as sub-redes das
   placas físicas do último inventário (`IPSUBNET`/`IPMASK` de NETWORKS, ignorando placas virtuais, 127.x e
   169.254.x).
   - Se a sub-rede tem menos varredores que `CO_TI_INVENTARIO_IPDISCOVER_POR_REDE` (padrão 1), o agente é escolhido
     (`cmdb.rede_varredor`).
   - Um varredor sem contato há 7 dias, baixado ou fora de uso perde a vaga para o próximo agente que aparecer.
2. **Pedido de varredura:** para o varredor, a resposta ao PROLOG leva:

   ```xml
   <OPTION><NAME>IPDISCOVER</NAME>
     <PARAM IPDISC_LAT="100" SCAN_TYPE_IPDISCOVER="ICMP" SCAN_ARP_BANDWIDTH="256">10.20.5.0</PARAM>
   </OPTION>
   ```

3. **Resultado:** no inventário seguinte, o agente manda `<IPDISCOVER><H><I>ip</I><M>mac</M><N>nome</N></H>…`. O
   CO-TI grava cada host em `cmdb.rede_dispositivo` (um registro por MAC). Regras:
   - IPv4 e MAC são validados. MACs zerados ou de broadcast são descartados. Hífens viram dois-pontos. O nome "-" é
     ignorado.
   - A varredura de quem não é varredor é ignorada.
   - O MAC é comparado com os ativos (MAC principal e placas de rede): se bater, o equipamento fica "conhecido".
   - O equipamento herda a unidade do varredor, para o escopo de dados.
4. **Agentes sem suporte:** o GLPI Agent não usa este mecanismo. A descoberta dele (NetDiscovery/SNMP) fica para a
   próxima etapa.

## Tela (Inventário → Rede)

- **Sub-redes:** quantidade de equipamentos e de desconhecidos, quem varre e a última varredura.
- **Lista de equipamentos:** desconhecidos (padrão), já cadastrados, ignorados ou todos; busca por IP, MAC ou nome.
- **Cadastrar:** cria um ativo manual (tipo, nome, fabricante, modelo, patrimônio, unidade) com o IP e o MAC
  descobertos.
- **Ignorar:** marca como conhecido sem cadastro (ex.: celular de visitante), com um motivo; dá para desfazer.
- **Permissões:** consulta com `inventario:ativo:query`; cadastrar e ignorar com `inventario:ativo:update`.

## Tela (Inventário → Telefones)

Os ativos do tipo telefone, com as mesmas permissões de Ativos.

- **Colunas:**
  - ramal, com o nome e o setor da lista "Ramais e telefones" quando o ramal está lá (a da mesma unidade primeiro);
  - MAC, fabricante, modelo, série, IP e unidade;
  - switch e porta (SNMP dos switches);
  - última vez visto pela descoberta de rede.
- **Busca:** nome, ramal, IP, série, patrimônio e MAC, este em qualquer formato (`00:1B:4F`, `00-1b-4f`, `001b4f`,
  `001b.4f12`).
- **Atalhos:**
  - "Sem ramal".
  - "Sem sinal na rede": nem a descoberta nem o SNMP viram o telefone nos últimos `CO_TI_INVENTARIO_SEM_CONTATO_DIAS`
    dias. Quem nunca foi visto conta a partir do cadastro.
- **Aviso:** quantos telefones a descoberta achou (pelo fabricante do MAC) e ainda não estão cadastrados, com link para
  a tela Rede já filtrada.
- **O ramal:** o telefone não informa o ramal pela rede. A equipe preenche na tela ou importa a planilha.
- **Planilha (só Administrador):**
  - Exporta com os filtros da tela. A importação aceita o mesmo arquivo ou o da central telefônica, desde que tenha
    MAC e Ramal; títulos como Extensão, Extension, MAC Address e Endereço MAC também valem.
  - Atualiza pelo ID ou pelo MAC e cadastra os MACs novos.
  - Célula vazia apaga ramal, patrimônio e observação. Coluna ausente não mexe em nada.
  - Nome, fabricante, modelo, série e IP de telefone lido pelo SNMP não mudam pela planilha.
  - Telefone ausente do arquivo só vira Baixado se marcado na prévia.
- **IP por DHCP:** o telefone cadastrado à mão ou pela descoberta acompanha o IP que a descoberta vê.

## Alerta

A regra `rede_desconhecido` alerta para equipamentos desconhecidos e não ignorados vistos nos últimos N dias (limite
padrão 1). Ela vem **desligada**, porque a primeira varredura costuma achar muita coisa: a ideia é cadastrar ou
ignorar o que já existe e só então ligar. Ignorar ou cadastrar o equipamento encerra o alerta.

## Configuração

| Variável | Padrão | O que faz |
|---|---|---|
| `CO_TI_INVENTARIO_IPDISCOVER` | `true` | liga ou desliga a descoberta |
| `CO_TI_INVENTARIO_IPDISCOVER_POR_REDE` | `1` | quantos varredores por sub-rede |
| `CO_TI_INVENTARIO_IPDISCOVER_REDES` | vazio (todas) | lista CIDR das sub-redes que podem ser varridas |
| `CO_TI_INVENTARIO_TELEFONES_AUTOMATICO` | `true` | telefone IP reconhecido pelo MAC vira ativo sozinho (os ignorados ficam de fora) |

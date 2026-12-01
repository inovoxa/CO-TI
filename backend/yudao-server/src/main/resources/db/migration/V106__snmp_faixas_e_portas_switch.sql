-- SNMP: faixas extras que o servidor consulta direto (VLAN de gerência de switches e APs, onde não há agente para a
-- descoberta de rede). Uma linha só: a lista de faixas CIDR, uma por linha.
CREATE TABLE IF NOT EXISTS cmdb.snmp_config (
    id           smallint PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    faixas       text,
    alterado_por bigint,
    alterado_em  timestamp
);
INSERT INTO cmdb.snmp_config (id, faixas) VALUES (1, NULL) ON CONFLICT DO NOTHING;

-- Portas dos switches, lidas pelo SNMP: a tabela de MACs (que equipamento aparece em que porta) e os vizinhos LLDP
-- (outro switch, AP ou telefone ligado na porta). Trocada inteira a cada leitura do switch.
CREATE TABLE IF NOT EXISTS cmdb.switch_porta (
    id                bigserial PRIMARY KEY,
    switch_id         bigint       NOT NULL,
    porta             varchar(100),
    if_index          integer,
    tipo              varchar(10)  NOT NULL,          -- mac | lldp
    mac               varchar(17),
    vlan              integer,
    vizinho           varchar(255),
    vizinho_porta     varchar(255),
    macs_na_porta     integer,
    visto_em          timestamp    NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS switch_porta_switch_idx ON cmdb.switch_porta (switch_id);
CREATE INDEX IF NOT EXISTS switch_porta_mac_idx ON cmdb.switch_porta (mac) WHERE mac IS NOT NULL;
COMMENT ON TABLE cmdb.switch_porta IS 'MACs e vizinhos LLDP em cada porta dos switches (SNMP)';

-- Mapa de impacto (etapa 1): quem depende de quem na rede. Calculado das portas dos switches (cmdb.switch_porta) a
-- cada leitura do SNMP. origem é o equipamento que, se parar, deixa o destino sem rede.
-- Uma ligação que não é vista de novo (máquina desligada) fica até 7 dias; se o equipamento aparece em outro lugar, a
-- antiga sai na hora.
CREATE TABLE IF NOT EXISTS cmdb.ligacao (
    id               bigserial    PRIMARY KEY,
    origem_id        bigint       NOT NULL,
    destino_id       bigint       NOT NULL,
    tipo             varchar(10)  NOT NULL,           -- lldp (vizinho) | porta (tabela de MACs)
    fonte            varchar(10)  NOT NULL DEFAULT 'auto',
    porta            varchar(255),                    -- porta da origem onde o destino está
    primeiro_visto   timestamp    NOT NULL DEFAULT now(),
    visto_em         timestamp    NOT NULL DEFAULT now(),
    CONSTRAINT ck_cmdb_ligacao_tipo CHECK (tipo IN ('lldp', 'porta')),
    CONSTRAINT ck_cmdb_ligacao_fonte CHECK (fonte IN ('auto')),
    CONSTRAINT ck_cmdb_ligacao_diferentes CHECK (origem_id <> destino_id)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_cmdb_ligacao ON cmdb.ligacao (origem_id, destino_id);
CREATE INDEX IF NOT EXISTS idx_cmdb_ligacao_destino ON cmdb.ligacao (destino_id);
COMMENT ON TABLE cmdb.ligacao IS 'Mapa de impacto: origem parada deixa o destino sem rede (calculado do SNMP)';

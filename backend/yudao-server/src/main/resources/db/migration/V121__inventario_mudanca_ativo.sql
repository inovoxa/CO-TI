-- Mudança com itens afetados (mapa de impacto, etapa 3): os equipamentos em que a mudança mexe. O que fica sem rede
-- vem do mapa (cmdb.ligacao); durante a janela prevista, com a mudança aberta, os monitores do que é afetado ficam em
-- manutenção, sem avisar.
CREATE TABLE IF NOT EXISTS cmdb.mudanca_ativo (
    id           bigserial  PRIMARY KEY,
    mudanca_id   bigint     NOT NULL,
    ativo_id     bigint     NOT NULL,
    user_id      bigint,
    criado_em    timestamp  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_cmdb_mudanca_ativo ON cmdb.mudanca_ativo (mudanca_id, ativo_id);
CREATE INDEX IF NOT EXISTS idx_cmdb_mudanca_ativo_ativo ON cmdb.mudanca_ativo (ativo_id);
COMMENT ON TABLE cmdb.mudanca_ativo IS 'Equipamentos em que uma mudança (itsm.mudanca) mexe';

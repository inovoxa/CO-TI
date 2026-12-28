-- Telefones: o número (ramal) e o nº de série vêm do próprio aparelho, pelo OID que cada modelo usa, e o gateway de
-- rede passa a aparecer na lista.

-- Gateway que o aparelho informa por SNMP (rota padrão). Sem ele, a tela mostra o das máquinas da mesma sub-rede.
ALTER TABLE cmdb.ativo ADD COLUMN gateway varchar(45) NULL;
-- De onde veio o ramal: 'snmp' = lido do aparelho; 'manual' = digitado ou da planilha; nulo = antigo (como manual)
ALTER TABLE cmdb.ativo ADD COLUMN ramal_origem varchar(10) NULL;
ALTER TABLE cmdb.ativo ADD CONSTRAINT ck_cmdb_ativo_ramal_origem CHECK (ramal_origem IS NULL OR ramal_origem IN ('snmp', 'manual'));

-- OID de cada modelo de telefone para um campo (número ou série). Aprendido sozinho: num aparelho com o ramal já
-- conhecido, a varredura procura na árvore SNMP dele o OID que devolve esse número; os outros aparelhos do mesmo
-- modelo passam a ser lidos por ele. A equipe também pode informar o OID à mão.
CREATE TABLE cmdb.telefone_oid (
    id              int8          NOT NULL,
    modelo          varchar(255)  NOT NULL,
    campo           varchar(10)   NOT NULL,
    oid             varchar(200)  NULL,
    origem          varchar(10)   NOT NULL DEFAULT 'aprendido',
    -- OIDs que deram o valor certo em todos os aparelhos vistos até agora (um por linha); o primeiro é o usado
    candidatos      text          NULL,
    confirmacoes    int4          NOT NULL DEFAULT 0,
    aprendido_de    int8          NULL,
    aprendido_em    timestamp     NULL,
    creator         varchar(64)   NULL DEFAULT '',
    create_time     timestamp     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater         varchar(64)   NULL DEFAULT '',
    update_time     timestamp     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         int2          NOT NULL DEFAULT 0,
    CONSTRAINT pk_cmdb_telefone_oid PRIMARY KEY (id),
    CONSTRAINT ck_cmdb_telefone_oid_campo CHECK (campo IN ('numero', 'serie')),
    CONSTRAINT ck_cmdb_telefone_oid_origem CHECK (origem IN ('aprendido', 'manual'))
);
CREATE UNIQUE INDEX uk_cmdb_telefone_oid ON cmdb.telefone_oid (lower(modelo), campo) WHERE deleted = 0;
CREATE SEQUENCE cmdb.telefone_oid_seq START 1;
COMMENT ON TABLE cmdb.telefone_oid IS 'OID do número e do nº de série por modelo de telefone (aprendido ou informado)';

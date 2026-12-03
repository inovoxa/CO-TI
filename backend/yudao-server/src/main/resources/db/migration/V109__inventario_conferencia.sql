-- ========== Conferência de patrimônio (pelo celular) ==========
-- Ao iniciar, os equipamentos da unidade (com os subsetores) viram itens "pendente"; o técnico marca cada um como
-- encontrado ou não encontrado, ou lê o patrimônio/série: o que é de outra unidade ou não está cadastrado entra como
-- item extra. Ao concluir, o que ficou pendente vira "não encontrado".
CREATE TABLE cmdb.conferencia (
    id            int8          GENERATED ALWAYS AS IDENTITY,
    dept_id       int8          NOT NULL,
    unidade       varchar(255)  NOT NULL,   -- o nome no dia, para o relatório não mudar se a unidade for renomeada
    iniciada_em   timestamp     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    iniciada_por  int8          NULL,
    concluida_em  timestamp     NULL,
    concluida_por int8          NULL,
    observacao    varchar(500)  NULL,
    CONSTRAINT pk_cmdb_conferencia PRIMARY KEY (id)
);
CREATE INDEX ix_cmdb_conferencia_dept ON cmdb.conferencia (dept_id, iniciada_em DESC);
-- uma conferência aberta por unidade
CREATE UNIQUE INDEX uk_cmdb_conferencia_aberta ON cmdb.conferencia (dept_id) WHERE concluida_em IS NULL;

CREATE TABLE cmdb.conferencia_item (
    id              int8          GENERATED ALWAYS AS IDENTITY,
    conferencia_id  int8          NOT NULL REFERENCES cmdb.conferencia (id) ON DELETE CASCADE,
    ativo_id        int8          NULL,       -- vazio = patrimônio lido que não está cadastrado
    esperado        bool          NOT NULL,   -- estava na unidade quando a conferência começou
    resultado       varchar(20)   NOT NULL DEFAULT 'pendente',
    lido            varchar(100)  NULL,       -- o que foi digitado ou lido no código de barras
    observacao      varchar(500)  NULL,
    user_id         int8          NULL,
    quando          timestamp     NULL,
    CONSTRAINT pk_cmdb_conferencia_item PRIMARY KEY (id),
    CONSTRAINT ck_cmdb_conferencia_item_resultado
        CHECK (resultado IN ('pendente', 'encontrado', 'nao_encontrado', 'de_outra_unidade', 'nao_cadastrado'))
);
CREATE INDEX ix_cmdb_conferencia_item ON cmdb.conferencia_item (conferencia_id);

-- Menu "Conferência" logo abaixo de "Telefones"; os demais descem uma posição
UPDATE system_menu SET sort = sort + 1 WHERE parent_id = 53000 AND sort >= 3 AND deleted = 0;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted) VALUES
(53080, 'Conferência', '', 2, 3, 53000, 'conferencia', 'ep:finished', 'inventario/conferencia/index', 'InventarioConferencia', 0, true, true, true, '1', '1', 0);

-- Quem vê "Ativos" vê "Conferência" (ver: inventario:ativo:query; conferir: inventario:ativo:update)
INSERT INTO system_role_menu (id, role_id, menu_id, creator, updater, deleted, tenant_id)
SELECT nextval('system_role_menu_seq'), rm.role_id, 53080, '1', '1', 0, rm.tenant_id
FROM system_role_menu rm
WHERE rm.menu_id = 53010 AND rm.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = rm.role_id AND x.menu_id = 53080 AND x.deleted = 0);

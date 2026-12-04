-- 1) Exceções com prazo nas regras de software: "Java 7 liberado no PC-FARMACIA-01 até 30/06/2027 (sistema X)". Enquanto
--    vale, o problema fica como aceito e não abre alerta; vencida, volta sozinho. Vale para um computador ou para uma
--    unidade inteira (com os subsetores).
CREATE TABLE cmdb.software_excecao (
    id           int8          NOT NULL,
    regra_id     int8          NOT NULL,
    ativo_id     int8          NULL,
    dept_id      int8          NULL,
    motivo       varchar(300)  NOT NULL,
    responsavel  varchar(150)  NOT NULL,
    valido_ate   date          NOT NULL,
    creator      varchar(64)   NULL DEFAULT '',
    create_time  timestamp     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater      varchar(64)   NULL DEFAULT '',
    update_time  timestamp     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted      int2          NOT NULL DEFAULT 0,
    CONSTRAINT pk_cmdb_software_excecao PRIMARY KEY (id),
    CONSTRAINT ck_cmdb_software_excecao_alvo CHECK (ativo_id IS NOT NULL OR dept_id IS NOT NULL)
);
CREATE INDEX idx_cmdb_software_excecao_regra ON cmdb.software_excecao (regra_id) WHERE deleted = 0;
CREATE SEQUENCE cmdb.software_excecao_seq START 1;

-- 2) Pacote do OCS que remove o software da regra (criado pela TI em Inventário → Pacotes): "Remover nas N máquinas"
ALTER TABLE cmdb.software_regra ADD COLUMN IF NOT EXISTS pacote_remocao_id int8 NULL;

-- 3) Nota de segurança por computador e por unidade (Inventário → Segurança), para quem vê os alertas do inventário
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted) VALUES
(53090, 'Segurança', '', 2, 5, 53000, 'seguranca', 'ep:lock', 'inventario/seguranca/index', 'InventarioSeguranca', 0, true, true, true, '1', '1', 0);

INSERT INTO system_role_menu (id, role_id, menu_id, creator, updater, deleted, tenant_id)
SELECT nextval('system_role_menu_seq'), rm.role_id, 53090, '1', '1', 0, rm.tenant_id
FROM system_role_menu rm
WHERE rm.menu_id = 53040 AND rm.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = rm.role_id AND x.menu_id = 53090 AND x.deleted = 0);

-- 4) "Meu computador": para todo perfil que já vê "Meus chamados" (só mostra os computadores da própria pessoa)
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted) VALUES
(59460, 'Meu computador', '', 2, 3, 0, '/meu-computador', 'ep:monitor', 'inventario/meuComputador/index', 'InventarioMeuComputador', 0, true, true, false, '1', '1', 0);

INSERT INTO system_role_menu (id, role_id, menu_id, creator, updater, deleted, tenant_id)
SELECT nextval('system_role_menu_seq'), rm.role_id, 59460, '1', '1', 0, 1
FROM (SELECT DISTINCT role_id FROM system_role_menu WHERE menu_id = 51100 AND deleted = 0) rm;

-- Acesso remoto pela ficha da máquina: perfis (VNC, Aspia, RustDesk, RDP...) com a senha guardada no cofre.
-- O lançador instalado no computador do técnico troca um ticket de uso único pela conexão.

CREATE TABLE cmdb.acesso_remoto_perfil (
    id                   int8          NOT NULL,
    nome                 varchar(60)   NOT NULL,
    programa             varchar(20)   NOT NULL,
    porta                int4          NULL,
    segredo_id           int8          NULL,
    roteador_endereco    varchar(100)  NULL,
    roteador_porta       int4          NULL,
    roteador_segredo_id  int8          NULL,
    faixas               varchar(2000) NULL,
    ordem                int4          NOT NULL DEFAULT 0,
    ativo                bool          NOT NULL DEFAULT true,
    creator              varchar(64)   NULL DEFAULT '',
    create_time          timestamp     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater              varchar(64)   NULL DEFAULT '',
    update_time          timestamp     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted              int2          NOT NULL DEFAULT 0,
    CONSTRAINT pk_cmdb_acesso_remoto_perfil PRIMARY KEY (id),
    CONSTRAINT ck_cmdb_acesso_remoto_perfil_porta CHECK (porta IS NULL OR porta BETWEEN 1 AND 65535)
);
CREATE SEQUENCE cmdb.acesso_remoto_perfil_seq START 1;
COMMENT ON TABLE cmdb.acesso_remoto_perfil IS 'Formas de acessar uma máquina; senha no cofre (segredo_id), nunca aqui';

-- ========== Menu Inventário → Acesso remoto ==========
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted) VALUES
(53110, 'Acesso remoto', '', 2, 11, 53000, 'acesso-remoto', 'ep:monitor', 'inventario/acessoRemoto/index', 'InventarioAcessoRemoto', 0, true, true, true, '1', '1', 0),
(53111, 'Ver perfis de acesso remoto',    'inventario:acesso-remoto:query',  3, 1, 53110, '', '', '', NULL, 0, true, true, true, '1', '1', 0),
(53112, 'Editar perfis de acesso remoto', 'inventario:acesso-remoto:update', 3, 2, 53110, '', '', '', NULL, 0, true, true, true, '1', '1', 0);

-- Quem configura o SNMP vê e mantém os perfis (as senhas continuam presas às pastas do cofre)
INSERT INTO system_role_menu (id, role_id, menu_id, creator, updater, deleted, tenant_id)
SELECT nextval('system_role_menu_seq'), rm.role_id, m.menu_id, '1', '1', 0, rm.tenant_id
FROM system_role_menu rm
JOIN (VALUES (53061, 53110), (53061, 53111), (53061, 53112)) AS m(origem, menu_id)
  ON m.origem = rm.menu_id
WHERE rm.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = rm.role_id AND x.menu_id = m.menu_id AND x.deleted = 0);

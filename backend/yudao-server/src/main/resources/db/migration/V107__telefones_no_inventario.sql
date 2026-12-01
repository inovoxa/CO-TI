-- ========== Telefones no inventário ==========
-- O ramal é preenchido pela equipe (ou importado da planilha da central): o telefone não diz o ramal pela rede.
ALTER TABLE cmdb.ativo ADD COLUMN ramal varchar(20) NULL;
CREATE INDEX idx_cmdb_ativo_ramal ON cmdb.ativo (ramal) WHERE deleted = 0 AND ramal IS NOT NULL;

-- Menu "Telefones" logo abaixo de "Ativos"; os demais descem uma posição
UPDATE system_menu SET sort = sort + 1 WHERE parent_id = 53000 AND sort >= 2 AND deleted = 0;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted) VALUES
(53015, 'Telefones', '', 2, 2, 53000, 'telefones', 'ep:phone', 'inventario/telefone/index', 'InventarioTelefone', 0, true, true, true, '1', '1', 0);

-- Quem vê "Ativos" vê "Telefones" (as permissões são as mesmas: inventario:ativo:query e :update)
INSERT INTO system_role_menu (id, role_id, menu_id, creator, updater, deleted, tenant_id)
SELECT nextval('system_role_menu_seq'), rm.role_id, 53015, '1', '1', 0, rm.tenant_id
FROM system_role_menu rm
WHERE rm.menu_id = 53010 AND rm.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = rm.role_id AND x.menu_id = 53015 AND x.deleted = 0);

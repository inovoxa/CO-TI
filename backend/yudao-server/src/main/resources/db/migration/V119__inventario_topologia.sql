-- Menu "Topologia" logo abaixo de "Rede": a árvore de equipamentos de cada unidade pelo mapa de impacto (cmdb.ligacao)
UPDATE system_menu SET sort = sort + 1 WHERE parent_id = 53000 AND sort >= 8 AND deleted = 0;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted) VALUES
(53100, 'Topologia', '', 2, 8, 53000, 'topologia', 'ep:share', 'inventario/topologia/index', 'InventarioTopologia', 0, true, true, true, '1', '1', 0);

-- Quem vê "Ativos" vê "Topologia" (a mesma permissão: inventario:ativo:query)
INSERT INTO system_role_menu (id, role_id, menu_id, creator, updater, deleted, tenant_id)
SELECT nextval('system_role_menu_seq'), rm.role_id, 53100, '1', '1', 0, rm.tenant_id
FROM system_role_menu rm
WHERE rm.menu_id = 53010 AND rm.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = rm.role_id AND x.menu_id = 53100 AND x.deleted = 0);

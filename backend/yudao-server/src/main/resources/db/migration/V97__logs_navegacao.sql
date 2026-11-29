-- Logs → Navegação: sites, categorias e bloqueios do Web Filter do FortiGate, por pessoa, máquina e unidade.
-- É dado pessoal: permissão própria; consultas de uma pessoa ou IP e exportações vão para a auditoria.
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted) VALUES
(56040, 'Navegação',                '', 2, 3, 56000, 'navegacao', 'ep:compass', 'logs/navegacao/index', 'LogsNavegacao', 0, true, true, true, '1', '1', 0),
(56041, 'Ver navegação na internet', 'logs:navegacao', 3, 1, 56040, '', '', '', NULL, 0, true, true, true, '1', '1', 0)
ON CONFLICT (id) DO NOTHING;

-- Fontes passa para depois da Navegação
UPDATE system_menu SET sort = 4 WHERE id = 56030;

-- SOC e Gestão de TI (já veem o fluxo Firewall na busca); o Administrador vê tudo
INSERT INTO system_role_menu (id, role_id, menu_id, creator, updater, deleted, tenant_id)
SELECT nextval('system_role_menu_seq'), r, m, '1', '1', 0, 1
FROM (VALUES (50003), (50007)) AS papeis(r)
CROSS JOIN (VALUES (56040), (56041)) AS menus(m)
WHERE EXISTS (SELECT 1 FROM system_role WHERE id = r AND deleted = 0);

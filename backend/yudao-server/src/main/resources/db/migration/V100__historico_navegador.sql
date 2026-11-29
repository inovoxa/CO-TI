-- Logs → Histórico do navegador: abre o arquivo History do Chrome para consultar os links com horários, os sites mais
-- visitados, um dia ou um período, e gera o relatório em PDF. O arquivo não fica guardado.
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted) VALUES
(56050, 'Histórico do navegador', '', 2, 4, 56000, 'historico-navegador', 'ep:reading', 'logs/historico/index', 'LogsHistoricoNavegador', 0, true, true, true, '1', '1', 0)
ON CONFLICT (id) DO NOTHING;

-- Fontes passa para depois
UPDATE system_menu SET sort = 5 WHERE id = 56030;

-- quem vê a Navegação vê também o histórico do navegador (a API usa a mesma permissão, logs:navegacao)
INSERT INTO system_role_menu (id, role_id, menu_id, creator, updater, deleted, tenant_id)
SELECT nextval('system_role_menu_seq'), rm.role_id, 56050, '1', '1', 0, 1
FROM (SELECT DISTINCT role_id FROM system_role_menu WHERE menu_id = 56040 AND deleted = 0) rm
WHERE NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = rm.role_id AND x.menu_id = 56050 AND x.deleted = 0);

-- Cabeçalho dos relatórios em PDF (uma linha: cada órgão tem a própria instalação)
CREATE TABLE IF NOT EXISTS logs.relatorio_cabecalho (
    id          smallint PRIMARY KEY CHECK (id = 1),
    orgao       varchar(150),
    setor       varchar(150),
    endereco    varchar(250),
    logo        bytea,
    logo_tipo   varchar(20),
    update_time timestamp NOT NULL DEFAULT now()
);

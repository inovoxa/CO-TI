-- Service Desk: o Coordenador de chamados vê todos os chamados e distribui para equipes e técnicos; o Técnico atende o que
-- é dele ou das suas equipes, mas não atribui mais (pode assumir, incluir observador e devolver o chamado à fila).

-- Papel Coordenador de chamados: o que o Técnico tem, mais ver todos, atribuir e configurar as equipes
INSERT INTO system_role (id, name, code, sort, data_scope, data_scope_dept_ids, status, type, remark, creator, updater, deleted, tenant_id) VALUES
(50013, 'Coordenador de chamados', 'coordenador_chamados', 22, 1, '', 0, 2,
 'Vê os chamados de todas as equipes e distribui para equipes e técnicos', '1', '1', 0, 1)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_role_menu (id, role_id, menu_id, creator, updater, deleted, tenant_id)
SELECT nextval('system_role_menu_seq'), 50013, m.menu_id, '1', '1', 0, 1
FROM (SELECT menu_id FROM system_role_menu WHERE role_id = 50012 AND deleted = 0
      UNION SELECT unnest(ARRAY[51014, 51029, 51041, 51043]::bigint[])) m
WHERE EXISTS (SELECT 1 FROM system_menu WHERE id = m.menu_id AND deleted = 0)
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = 50013 AND x.menu_id = m.menu_id AND x.deleted = 0);

-- Técnico deixa de atribuir (51014 = "Atribuir técnicos")
UPDATE system_role_menu SET deleted = 1, update_time = CURRENT_TIMESTAMP
WHERE role_id = 50012 AND menu_id = 51014 AND deleted = 0;

-- Distribuição dentro da equipe: nenhuma (fica com a equipe), rodizio ou menos_ocupado
ALTER TABLE itsm.equipe ADD COLUMN IF NOT EXISTS distribuicao varchar(16) NOT NULL DEFAULT 'nenhuma';
ALTER TABLE itsm.equipe ADD COLUMN IF NOT EXISTS ultimo_distribuido_id bigint;
ALTER TABLE itsm.equipe DROP CONSTRAINT IF EXISTS equipe_distribuicao_chk;
ALTER TABLE itsm.equipe ADD CONSTRAINT equipe_distribuicao_chk CHECK (distribuicao IN ('nenhuma', 'rodizio', 'menos_ocupado'));

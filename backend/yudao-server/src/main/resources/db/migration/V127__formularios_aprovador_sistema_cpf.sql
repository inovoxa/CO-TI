-- Formulários de usuários e acessos (1.x) mais seguros de preencher, trazidos do Solicita Login:
--  * superior direto escolhido numa lista de quem tem o papel Aprovador (guarda o e-mail, como antes);
--  * sistema escolhido no novo cadastro de Sistemas (Saúde, Educação, gerais) em vez de digitado;
--  * CPF com os dígitos verificadores conferidos e e-mail pessoal digitado duas vezes.
-- Só muda a pergunta que ainda está como veio no catálogo padrão: o que o órgão editou fica como está.

-- ========== Cadastro de sistemas ==========
CREATE TABLE itsm.sistema (
    id          int8         NOT NULL,
    nome        varchar(150) NOT NULL,
    escopo      varchar(10)  NOT NULL DEFAULT 'geral',
    ativo       bool         NOT NULL DEFAULT true,
    creator     varchar(64)  NULL DEFAULT '',
    create_time timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater     varchar(64)  NULL DEFAULT '',
    update_time timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted     int2         NOT NULL DEFAULT 0,
    CONSTRAINT pk_itsm_sistema PRIMARY KEY (id),
    CONSTRAINT ck_itsm_sistema_escopo CHECK (escopo IN ('saude', 'educacao', 'geral'))
);
CREATE SEQUENCE itsm.sistema_seq START 1;
COMMENT ON TABLE itsm.sistema IS 'Sistemas oferecidos nas perguntas do tipo sistema dos formulários do catálogo';
COMMENT ON COLUMN itsm.sistema.escopo IS 'saude, educacao ou geral: agrupa a lista no formulário';

-- Lista do Solicita Login (sem os pedidos de pasta, que têm o formulário 1.5); outra instituição adapta na tela
INSERT INTO itsm.sistema (id, nome, escopo, creator, updater)
SELECT nextval('itsm.sistema_seq'), s.nome, s.escopo, '1', '1'
FROM (VALUES
('PEC - ESUS', 'saude'),
('BOLSA FAMÍLIA', 'saude'),
('FAA', 'saude'),
('E-GESTOR', 'saude'),
('ACESSO A REDE PMA', 'geral'),
('E-MAIL', 'geral'),
('GIAP - PROTOCOLO', 'geral'),
('GIAP - ALMOXARIFADO (SOLICITAÇÃO DE MATERIAIS)', 'geral'),
('CROSS', 'saude'),
('AIH', 'saude'),
('APAC', 'saude'),
('SISPREF', 'geral'),
('SISCAN', 'saude'),
('CTMGEO', 'saude'),
('AUXÍLIO BRASIL', 'saude'),
('SICOM - SISTEMA DE COMPRAS', 'geral'),
('SIRF - RECEITA E FISCALIZAÇÃO', 'geral'),
('SIOP - ORÇAMENTO, CONTABILIDADE E FINANÇAS', 'geral'),
('ADMINISTRAÇÃO DE FROTAS', 'geral'),
('PATRIMÔNIO', 'geral'),
('SICEM - CEMITÉRIO', 'geral'),
('SIAT - ATENDIMENTO E OUVIDORIA', 'geral'),
('JURÍDICO', 'geral'),
('SIPEX - PROTOCOLO E EXPEDIENTE', 'geral'),
('AJUIZAMENTO ELETRÔNICO', 'geral'),
('PORTAL DA INFORMAÇÃO', 'geral'),
('SISTEMA DE INFORMAÇÕES GERENCIAIS - BI', 'geral'),
('E-SIC - PORTAL DA INFORMAÇÃO', 'geral'),
('GIAP - PORTAL DA TRANSPARÊNCIA', 'geral'),
('GIAP - SAC', 'geral'),
('E-OUVE', 'geral'),
('MTAPONTA', 'geral'),
('CONTRATOS', 'geral'),
('E-CRIE', 'geral'),
('1DOC PROTOCOLO', 'geral'),
('REGULARIZAÇÃO CEMITÉRIOS', 'geral'),
('SISTEMA DE CARTEIRINHAS DE ESTACIONAMENTO', 'geral'),
('SICOP - PATRIMÔNIO', 'geral'),
('SIEX - EXECUÇÃO', 'geral'),
('SIFROT - FROTAS', 'geral'),
('SISA - SEGURANÇA', 'geral'),
('SIJUR - JURÍDICO', 'geral'),
('SIAT - OUVIDORIA', 'geral'),
('SICAD - GUARDA', 'geral'),
('ACESSO FORMSUS', 'saude'),
('SISPREF - CEMITÉRIO', 'geral'),
('ACOMPANHAMENTO DE OBRAS', 'geral'),
('SISTEMA ASSITENCIA SOCIAL', 'geral'),
('DIÁRIO OFICIAL DO MUNICÍPIO (1DOM)', 'geral'),
('SISTEMA CENTRO DE REFERÊNCIA DA MULHER', 'geral'),
('SISTEMA CASA DA MULHER SP', 'geral'),
('CADASTRO DE ANIMAIS - SISPREF', 'geral'),
('SISTEMA FARMÁCIA SOLIDÁRIA', 'geral')
) AS s(nome, escopo);

-- ========== Menu e permissões (logo abaixo de Formulários, onde ele estiver) ==========
UPDATE system_menu SET sort = sort + 1
WHERE deleted = 0
  AND parent_id = (SELECT parent_id FROM system_menu WHERE id = 51080)
  AND sort > (SELECT sort FROM system_menu WHERE id = 51080);

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
SELECT 51300, 'Sistemas', '', 2, f.sort + 1, f.parent_id, 'sistemas', 'ep:monitor', 'itsm/sistema/index', 'ItsmSistema', 0, true, true, true, '1', '1', 0
FROM system_menu f WHERE f.id = 51080;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted) VALUES
(51301, 'Ver sistemas',     'itsm:sistema:query',  3, 1, 51300, '', '', '', NULL, 0, true, true, true, '1', '1', 0),
(51302, 'Criar sistema',    'itsm:sistema:create', 3, 2, 51300, '', '', '', NULL, 0, true, true, true, '1', '1', 0),
(51303, 'Editar sistema',   'itsm:sistema:update', 3, 3, 51300, '', '', '', NULL, 0, true, true, true, '1', '1', 0),
(51304, 'Excluir sistema',  'itsm:sistema:delete', 3, 4, 51300, '', '', '', NULL, 0, true, true, true, '1', '1', 0);

-- Quem vê os formulários vê os sistemas; quem configura os formulários mantém os sistemas
INSERT INTO system_role_menu (id, role_id, menu_id, creator, updater, deleted, tenant_id)
SELECT nextval('system_role_menu_seq'), rm.role_id, m.menu_id, '1', '1', 0, rm.tenant_id
FROM system_role_menu rm
JOIN (VALUES (51081, 51300), (51081, 51301), (51082, 51302), (51082, 51303), (51082, 51304)) AS m(origem, menu_id)
  ON m.origem = rm.menu_id
WHERE rm.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = rm.role_id AND x.menu_id = m.menu_id AND x.deleted = 0);

-- ========== Perguntas dos formulários 1.x ==========
UPDATE itsm.formulario f
SET definicao = jsonb_set(f.definicao::jsonb, '{secoes}', (
        SELECT jsonb_agg(
                   jsonb_set(s.secao, '{perguntas}', COALESCE((
                       SELECT jsonb_agg(CASE
                           WHEN q.p->>'name' = 'cpf' AND q.p->>'type' = 'regex' AND q.p->>'regex' = '/^[0-9]{11}$/'
                               THEN q.p || jsonb_build_object('type', 'cpf', 'regex', NULL,
                                       'label', CASE WHEN q.p->>'label' = 'CPF (11 digitos)' THEN 'CPF' ELSE q.p->>'label' END)
                           WHEN f.aprovacao = 'campo' AND q.p->>'name' = f.aprovador_campo AND q.p->>'type' = 'email'
                               THEN q.p || jsonb_build_object('type', 'aprovador',
                                       'label', CASE q.p->>'label'
                                                    WHEN 'E-mail do superior direto (quem vai aprovar)' THEN 'Superior direto (quem vai aprovar)'
                                                    WHEN 'E-mail do novo superior direto (quem vai aprovar)' THEN 'Novo superior direto (quem vai aprovar)'
                                                    ELSE q.p->>'label' END,
                                       'ajuda', 'Secretário(a), subsecretário(a) ou chefia imediata. Se não estiver na lista, '
                                                || 'procure a TI: só aprova quem tem o papel Aprovador.')
                           WHEN q.p->>'name' = 'email_pessoal' AND q.p->>'type' = 'email'
                               THEN q.p || jsonb_build_object('confirmar', true)
                           WHEN q.p->>'name' = 'qual_sistema' AND q.p->>'type' = 'text'
                               THEN q.p || jsonb_build_object('type', 'sistema')
                           ELSE q.p END ORDER BY q.i)
                       FROM jsonb_array_elements(s.secao->'perguntas') WITH ORDINALITY AS q(p, i)), '[]'::jsonb))
                   ORDER BY s.j)
        FROM jsonb_array_elements(f.definicao::jsonb->'secoes') WITH ORDINALITY AS s(secao, j)))::text,
    update_time = CURRENT_TIMESTAMP
WHERE f.codigo ~ '^1\.[0-9]+$'
  AND jsonb_typeof(f.definicao::jsonb->'secoes') = 'array';

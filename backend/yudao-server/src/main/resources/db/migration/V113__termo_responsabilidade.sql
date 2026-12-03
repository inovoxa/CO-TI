-- Termo de responsabilidade digital: na retirada de um item do estoque (controle por unidade) para um usuário do CO-TI,
-- nasce um termo pendente; a pessoa assina em "Meus termos" com o próprio login. Fica guardado o texto exato (documento),
-- o resumo SHA-256 dele (hash), a data, o IP e o navegador. Na devolução, manutenção ou baixa o termo é encerrado (o
-- assinado continua valendo como histórico; o pendente é cancelado). O termo não se apaga.
CREATE TABLE itsm.termo (
    id             int8          NOT NULL,
    movimento_id   int8          NOT NULL,       -- a retirada que originou o termo
    item_id        int8          NOT NULL,
    user_id        int8          NOT NULL,       -- quem assina
    pessoa         varchar(150)  NOT NULL,
    documento      text          NOT NULL,       -- texto exato apresentado e assinado; não muda depois de criado
    hash           varchar(64)   NOT NULL,       -- SHA-256 do documento (código de verificação)
    situacao       varchar(12)   NOT NULL DEFAULT 'pendente', -- pendente | assinado | cancelado
    assinado_em    timestamp     NULL,
    ip             varchar(64)   NULL,
    navegador      varchar(300)  NULL,
    encerrado_em   timestamp     NULL,           -- devolução, manutenção, baixa ou cancelamento
    encerramento   varchar(200)  NULL,           -- o motivo do encerramento
    avisado_em     timestamp     NULL,           -- último aviso à pessoa (sino e e-mail)
    entregue_por   int8          NULL,           -- quem registrou a retirada
    creator        varchar(64)   NULL DEFAULT '',
    create_time    timestamp     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater        varchar(64)   NULL DEFAULT '',
    update_time    timestamp     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted        int2          NOT NULL DEFAULT 0,
    CONSTRAINT pk_itsm_termo PRIMARY KEY (id),
    CONSTRAINT ck_itsm_termo_situacao CHECK (situacao IN ('pendente', 'assinado', 'cancelado'))
);
CREATE UNIQUE INDEX uk_itsm_termo_movimento ON itsm.termo (movimento_id) WHERE deleted = 0;
CREATE INDEX idx_itsm_termo_pessoa ON itsm.termo (user_id, situacao);
CREATE INDEX idx_itsm_termo_item ON itsm.termo (item_id);
CREATE INDEX idx_itsm_termo_hash ON itsm.termo (hash);
CREATE SEQUENCE itsm.termo_seq START 1;

-- "Meus termos": para todo perfil que já vê "Meus chamados" (a tela só mostra os termos da própria pessoa)
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted) VALUES
(59450, 'Meus termos', '', 2, 2, 0, '/meus-termos', 'ep:document-checked', 'itsm/termo/index', 'ItsmMeusTermos', 0, true, true, false, '1', '1', 0);

INSERT INTO system_role_menu (id, role_id, menu_id, creator, updater, deleted, tenant_id)
SELECT nextval('system_role_menu_seq'), rm.role_id, 59450, '1', '1', 0, 1
FROM (SELECT DISTINCT role_id FROM system_role_menu WHERE menu_id = 51100 AND deleted = 0) rm;

-- Aviso no sino para quem precisa assinar
INSERT INTO system_notify_template (id, name, code, nickname, content, type, params, status, remark, creator, updater, deleted) VALUES
(9023, 'Termo para assinar', 'coti_termo_pendente', 'Estoque GTI',
 'Termo de responsabilidade para assinar: {item}', 2, '["termo","item","link"]', 0,
 'Para quem recebeu um equipamento do estoque', '1', '1', 0);

-- E-mail para quem precisa assinar (só sai com o e-mail do CO-TI configurado e ligado)
INSERT INTO itsm.email_evento (evento, nome, ativo, ordem, assunto, corpo, destinatarios_fixos, variaveis) VALUES
('termo-pendente', 'Termo de responsabilidade para assinar', true, 45,
 '[CO-TI] Termo de responsabilidade: {{item}}',
 '<p>Olá, {{pessoa}}.</p>'
 || '<p>Você recebeu da equipe de TI o equipamento <b>{{item}}</b>. Leia e assine o termo de responsabilidade no portal, '
 || 'com o seu login.</p>'
 || '<p><a href="{{link}}">Abrir meus termos</a></p>',
 'Quem recebeu o equipamento',
 '{{pessoa}} {{item}} {{link}}')
ON CONFLICT (evento) DO NOTHING;

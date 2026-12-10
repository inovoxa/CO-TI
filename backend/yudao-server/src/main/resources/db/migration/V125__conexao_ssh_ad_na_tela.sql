-- Conexão SSH com o servidor do AD (execução dos pedidos do catálogo) configurada na tela do Service Desk.
-- Sem linha aqui, valem as variáveis CO_TI_AD_EXECUCAO e CO_TI_AD_SSH_*. Chave privada e senha ficam cifradas com a chave-mestra.
CREATE TABLE itsm.ad_ssh_config (
    id                int2          NOT NULL DEFAULT 1,
    modo              varchar(10)   NOT NULL DEFAULT 'desligado',  -- desligado | simulado | ssh
    host              varchar(255)  NULL,
    porta             int4          NOT NULL DEFAULT 22,
    usuario           varchar(255)  NULL,
    autenticacao      varchar(10)   NOT NULL DEFAULT 'chave',      -- chave | senha
    chave_privada     text          NULL,                          -- cifrada (AES-GCM)
    chave_publica     text          NULL,                          -- linha do authorized_keys, para mostrar na tela
    senha             text          NULL,                          -- cifrada (AES-GCM)
    impressao_digital varchar(255)  NULL,                          -- SHA256:... da chave do servidor
    script            varchar(500)  NOT NULL DEFAULT 'C:\Scripts\Executar_AD_Automatico.ps1',
    tempo_limite_seg  int4          NOT NULL DEFAULT 120,
    tentativas        int4          NOT NULL DEFAULT 3,
    updater           varchar(64)   NULL,
    update_time       timestamp     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_itsm_ad_ssh_config PRIMARY KEY (id),
    CONSTRAINT ck_itsm_ad_ssh_config_uma_linha CHECK (id = 1),
    CONSTRAINT ck_itsm_ad_ssh_config_modo CHECK (modo IN ('desligado', 'simulado', 'ssh')),
    CONSTRAINT ck_itsm_ad_ssh_config_autenticacao CHECK (autenticacao IN ('chave', 'senha'))
);

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted) VALUES
(51260, 'Conexão SSH com o AD', '', 2, 3, 51000, 'conexao-ad', 'ep:connection', 'itsm/conexaoAd/index', 'ItsmConexaoAd', 0, true, true, false, '1', '1', 0),
(51261, 'Ver conexão com o AD', 'itsm:conexao-ad:query', 3, 1, 51260, '', '', '', NULL, 0, true, true, true, '1', '1', 0),
(51262, 'Configurar conexão com o AD', 'itsm:conexao-ad:update', 3, 2, 51260, '', '', '', NULL, 0, true, true, true, '1', '1', 0);

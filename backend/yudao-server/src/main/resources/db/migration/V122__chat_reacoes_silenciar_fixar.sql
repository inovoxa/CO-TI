-- Chat: cada pessoa silencia e fixa as próprias conversas; reações rápidas nas mensagens; o chamado aberto a partir
-- de uma mensagem do chat fica com a origem "Chat interno".
ALTER TABLE chat.participante ADD COLUMN IF NOT EXISTS silenciada bool NOT NULL DEFAULT false;
ALTER TABLE chat.participante ADD COLUMN IF NOT EXISTS fixada bool NOT NULL DEFAULT false;
COMMENT ON COLUMN chat.participante.silenciada IS 'Sem aviso, sem janela e fora do contador; menção ainda avisa';
COMMENT ON COLUMN chat.participante.fixada IS 'Fica no topo da lista de conversas';

CREATE TABLE IF NOT EXISTS chat.reacao (
    id           int8         NOT NULL,
    mensagem_id  int8         NOT NULL,
    user_id      int8         NOT NULL,
    emoji        varchar(16)  NOT NULL,   -- só os da lista fixa (ChatRegras.REACOES)
    creator      varchar(64)  NULL DEFAULT '',
    create_time  timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater      varchar(64)  NULL DEFAULT '',
    update_time  timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted      int2         NOT NULL DEFAULT 0,
    CONSTRAINT pk_chat_reacao PRIMARY KEY (id)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_chat_reacao ON chat.reacao (mensagem_id, user_id, emoji);
CREATE SEQUENCE IF NOT EXISTS chat.reacao_seq START 1;
GRANT SELECT, INSERT, UPDATE, DELETE ON chat.reacao TO coti_app;
GRANT USAGE, SELECT, UPDATE ON SEQUENCE chat.reacao_seq TO coti_app;

INSERT INTO itsm.origem (id, nome, padrao_portal, padrao_email) VALUES (8, 'Chat interno', false, false)
ON CONFLICT (id) DO NOTHING;

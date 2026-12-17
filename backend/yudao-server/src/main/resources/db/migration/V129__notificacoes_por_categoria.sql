-- Sino em abas por categoria (Service Desk, Monitoramento, Inventário, Agenda, Outros): cada pessoa pode desligar
-- uma categoria no próprio sino. As categorias saem do prefixo do código do modelo (ver NotifyCategorias).
CREATE TABLE system_notify_categoria_desligada (
    id          int8        NOT NULL,
    user_id     int8        NOT NULL,
    categoria   varchar(30) NOT NULL,
    creator     varchar(64) NULL DEFAULT '',
    create_time timestamp   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater     varchar(64) NULL DEFAULT '',
    update_time timestamp   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted     int2        NOT NULL DEFAULT 0,
    CONSTRAINT pk_system_notify_categoria_desligada PRIMARY KEY (id)
);
CREATE SEQUENCE system_notify_categoria_desligada_seq START 1;
CREATE UNIQUE INDEX uk_system_notify_categoria_desligada
    ON system_notify_categoria_desligada (user_id, categoria) WHERE deleted = 0;
COMMENT ON TABLE system_notify_categoria_desligada IS 'Categorias do sino que cada pessoa desligou: não recebe avisos delas no sino';

-- As abas filtram as não lidas da pessoa pelo prefixo do modelo
CREATE INDEX IF NOT EXISTS idx_system_notify_message_nao_lidas
    ON system_notify_message (user_id, user_type, template_code) WHERE read_status = false;

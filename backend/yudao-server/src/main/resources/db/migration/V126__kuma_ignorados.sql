-- Sincronizar com o Kuma: monitores que a pessoa não quer trazer para o CO-TI (redes de teste, grupos, lixo do Kuma).
-- Ficam guardados por Kuma e deixam de aparecer como "novos" na prévia; dá para voltar a mostrar na própria tela.
CREATE TABLE monitor.kuma_ignorado (
    servidor_id   int8          NOT NULL,
    chave         varchar(500)  NOT NULL,       -- id no Kuma (2.x) ou o nome (1.x): o mesmo valor de "consulta" no monitor
    nome          varchar(300)  NULL,           -- como estava no Kuma quando foi ignorado, para mostrar mesmo se mudar lá
    ignorado_por  int8          NULL,
    ignorado_em   timestamp     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_monitor_kuma_ignorado PRIMARY KEY (servidor_id, chave)
);

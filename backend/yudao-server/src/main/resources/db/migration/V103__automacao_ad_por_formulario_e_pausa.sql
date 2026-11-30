-- Automação no AD ligada ou desligada em cada formulário. Desligada, a operação continua sendo criada, mas espera um
-- técnico confirmar na tela Execuções no AD (também depois da aprovação, quando houver).
ALTER TABLE itsm.formulario ADD COLUMN automacao_ligada boolean NOT NULL DEFAULT true;
ALTER TABLE itsm.execucao_ad ADD COLUMN confirmar_antes boolean NOT NULL DEFAULT false;

-- Pausa geral (só o Administrador): as operações entram na fila, mas nada roda até retomar.
CREATE TABLE itsm.automacao_ad_pausa (
    id          int4         NOT NULL DEFAULT 1,
    pausada     boolean      NOT NULL DEFAULT false,
    motivo      varchar(500),
    alterado_por int8,
    alterado_em timestamp,
    CONSTRAINT pk_itsm_automacao_ad_pausa PRIMARY KEY (id),
    CONSTRAINT ck_itsm_automacao_ad_pausa_unica CHECK (id = 1)
);
INSERT INTO itsm.automacao_ad_pausa (id, pausada) VALUES (1, false);

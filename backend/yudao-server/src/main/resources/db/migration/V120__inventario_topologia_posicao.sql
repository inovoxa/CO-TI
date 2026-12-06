-- Topologia arrumada à mão: a posição de cada elemento do desenho, por unidade. Quem não tem posição salva entra na
-- arrumação automática. "Reorganizar" apaga as da unidade.
-- chave: link | a:<id do ativo> | g:<id do switch>:<tipo> (grupo) | d:<id do switch>:<MAC> (desconhecido)
CREATE TABLE IF NOT EXISTS cmdb.topologia_posicao (
    id               bigserial         PRIMARY KEY,
    dept_id          bigint            NOT NULL,
    chave            varchar(160)      NOT NULL,
    x                double precision  NOT NULL,
    y                double precision  NOT NULL,
    atualizado_por   bigint,
    atualizado_em    timestamp         NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_cmdb_topologia_posicao ON cmdb.topologia_posicao (dept_id, chave);
COMMENT ON TABLE cmdb.topologia_posicao IS 'Posições arrumadas à mão no desenho da topologia de cada unidade';

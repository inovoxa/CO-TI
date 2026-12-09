-- ========== Cofre: pasta por unidade e "quem viu" lido da trilha de auditoria ==========

-- A pasta guarda só o vínculo com a unidade; o nome vem sempre de system_dept. Ter a unidade não dá acesso:
-- continua vendo só quem é membro da pasta.
ALTER TABLE cofre.pasta ADD COLUMN unidade_id bigint NULL;
CREATE INDEX idx_cofre_pasta_unidade ON cofre.pasta (unidade_id) WHERE deleted = 0;

-- "Quem viu esta senha" e "precisa trocar" saem da própria trilha de auditoria (não há cópia que diverge).
-- Índice para achar depressa os registros de uma senha.
CREATE INDEX idx_auditoria_cofre_segredo ON identidade.auditoria (((detalhes::jsonb ->> 'segredo')::bigint), momento)
    WHERE acao IN ('cofre.senha_vista', 'cofre.senha_criada', 'cofre.senha_alterada');

-- Quem tem perfil sensível pode adiar o cadastro da verificação em duas etapas por alguns dias
-- (coti.seguranca.mfa.prazo-dias), contados da primeira vez que o aviso apareceu. Passado o prazo,
-- o aviso trava a tela até a pessoa cadastrar.
CREATE TABLE identidade.mfa_aviso (
    user_id         int8      NOT NULL,
    primeiro_aviso  timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_mfa_aviso PRIMARY KEY (user_id)
);

COMMENT ON TABLE identidade.mfa_aviso IS 'Primeira vez que o aviso de cadastrar a verificação em duas etapas apareceu para a pessoa';

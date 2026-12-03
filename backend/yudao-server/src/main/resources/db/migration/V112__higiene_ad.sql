-- Higiene do AD: uma varredura diária (só leitura no AD) guarda o uso de cada conta, e a tela Infraestrutura → Higiene
-- do AD aponta o que a auditoria costuma cobrar: contas sem uso, pessoas desativadas no CO-TI com a conta ainda ativa,
-- senhas que nunca expiram ou muito antigas e contas privilegiadas. A tabela é refeita a cada varredura.
CREATE TABLE identidade.ad_conta (
    guid                 varchar(64)   NOT NULL,
    login                varchar(256)  NOT NULL,
    nome                 varchar(256)  NULL,
    dn                   varchar(1024) NOT NULL,
    descricao            varchar(1024) NULL,
    ativa                bool          NOT NULL,   -- sem o sinalizador "conta desativada"
    bloqueada            bool          NOT NULL DEFAULT false,
    senha_nunca_expira   bool          NOT NULL DEFAULT false,
    privilegiada         bool          NOT NULL DEFAULT false,   -- adminCount = 1: protegida como administrativa pelo AD
    grupos_privilegiados varchar(1000) NULL,       -- grupos de administradores de que é membro direto
    ultimo_login         timestamp     NULL,       -- lastLogonTimestamp (replicado; atraso de até 14 dias)
    senha_trocada_em     timestamp     NULL,       -- pwdLastSet
    criada_em            timestamp     NULL,       -- whenCreated
    expira_em            timestamp     NULL,       -- accountExpires
    lida_em              timestamp     NOT NULL,
    CONSTRAINT pk_identidade_ad_conta PRIMARY KEY (guid)
);
CREATE INDEX ix_identidade_ad_conta_login ON identidade.ad_conta (lower(login));

-- Menu "Higiene do AD" logo abaixo de "Diretório LDAP (AD)", com as mesmas permissões (ver: infra:ad:query;
-- varrer agora: infra:ad:update)
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted) VALUES
(59440, 'Higiene do AD', '', 2, 7, 2, 'higiene-ad', 'ep:first-aid-kit', 'infra/higieneAd/index', 'InfraHigieneAd', 0, true, true, false, '1', '1', 0);

INSERT INTO system_role_menu (id, role_id, menu_id, creator, updater, deleted, tenant_id)
SELECT nextval('system_role_menu_seq'), rm.role_id, 59440, '1', '1', 0, rm.tenant_id
FROM system_role_menu rm
WHERE rm.menu_id = 59430 AND rm.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = rm.role_id AND x.menu_id = 59440 AND x.deleted = 0);

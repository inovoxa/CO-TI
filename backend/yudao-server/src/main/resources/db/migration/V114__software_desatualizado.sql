-- Softwares desatualizados e sem suporte: regras por software, avaliadas sobre o que o agente OCS informou.
--   minima      : versão instalada abaixo da versão mínima informada
--   recente     : versão principal atrás da mais recente vista no parque por mais que a tolerância (ex.: navegadores)
--   sem_suporte : qualquer instalação é problema (fim do suporte do fabricante ou software não permitido no órgão)
-- O nome do software casa pelas palavras do padrão (todas precisam aparecer, sem acento e sem caixa;
-- "2.7" também casa com "2.7.18"); as palavras de "excluir" descartam o software (ex.: "Microsoft Edge Update" não é o
-- navegador).
CREATE TABLE cmdb.software_regra (
    id             int8          NOT NULL,
    nome           varchar(100)  NOT NULL,
    padrao         varchar(200)  NOT NULL,
    excluir        varchar(200)  NULL,
    tipo           varchar(12)   NOT NULL,
    versao_minima  varchar(50)   NULL,
    tolerancia     int2          NOT NULL DEFAULT 0,
    motivo         varchar(300)  NULL,
    ativo          bool          NOT NULL DEFAULT true,
    creator        varchar(64)   NULL DEFAULT '',
    create_time    timestamp     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater        varchar(64)   NULL DEFAULT '',
    update_time    timestamp     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted        int2          NOT NULL DEFAULT 0,
    CONSTRAINT pk_cmdb_software_regra PRIMARY KEY (id),
    CONSTRAINT ck_cmdb_software_regra_tipo CHECK (tipo IN ('minima', 'recente', 'sem_suporte')),
    CONSTRAINT ck_cmdb_software_regra_tolerancia CHECK (tolerancia BETWEEN 0 AND 20)
);
CREATE SEQUENCE cmdb.software_regra_seq START 100;

-- Ponto de partida: navegadores e utilitários que costumam ficar para trás, e o que já perdeu o suporte do fabricante.
-- A equipe ajusta, desliga ou acrescenta (ex.: programas de acesso remoto não permitidos no órgão).
INSERT INTO cmdb.software_regra (id, nome, padrao, excluir, tipo, versao_minima, tolerancia, motivo, creator, updater) VALUES
(1,  'Google Chrome',        'google chrome',          NULL,                    'recente', NULL, 2, 'Navegador: atualiza sozinho; muito atrás indica atualização travada', '1', '1'),
(2,  'Mozilla Firefox',      'mozilla firefox',        'esr',                   'recente', NULL, 2, 'Navegador: atualiza sozinho; muito atrás indica atualização travada', '1', '1'),
(3,  'Microsoft Edge',       'microsoft edge',         'update',                'recente', NULL, 2, 'Navegador: atualiza sozinho; muito atrás indica atualização travada', '1', '1'),
(4,  'Adobe Acrobat Reader', 'adobe reader',           NULL,                    'recente', NULL, 1, 'Leitor de PDF: alvo frequente de ataques por arquivo', '1', '1'),
(5,  '7-Zip',                '7 zip',                  NULL,                    'recente', NULL, 1, 'Compactador: versões antigas têm falhas conhecidas', '1', '1'),
(6,  'WinRAR',               'winrar',                 NULL,                    'recente', NULL, 0, 'Compactador: versões antigas têm falhas exploradas por arquivo', '1', '1'),
(7,  'Adobe Flash Player',   'flash player',           NULL,                    'sem_suporte', NULL, 0, 'Fim do suporte em 31/12/2020', '1', '1'),
(8,  'Microsoft Office 2010','microsoft office 2010',  'visual studio runtime', 'sem_suporte', NULL, 0, 'Fim do suporte em 13/10/2020', '1', '1'),
(9,  'Microsoft Office 2013','microsoft office 2013',  'visual studio runtime', 'sem_suporte', NULL, 0, 'Fim do suporte em 11/04/2023', '1', '1'),
(10, 'Microsoft Office 2016','microsoft office 2016',  'visual studio runtime', 'sem_suporte', NULL, 0, 'Fim do suporte em 14/10/2025', '1', '1'),
(11, 'Microsoft Office 2019','microsoft office 2019',  'visual studio runtime', 'sem_suporte', NULL, 0, 'Fim do suporte em 14/10/2025', '1', '1'),
(12, 'Java 6',               'java 6 update',          NULL,                    'sem_suporte', NULL, 0, 'Sem atualizações de segurança públicas', '1', '1'),
(13, 'Java 7',               'java 7 update',          NULL,                    'sem_suporte', NULL, 0, 'Sem atualizações de segurança públicas', '1', '1'),
(14, 'Python 2.7',           'python 2.7',             NULL,                    'sem_suporte', NULL, 0, 'Fim do suporte em 01/01/2020', '1', '1'),
(15, 'QuickTime',            'quicktime',              NULL,                    'sem_suporte', NULL, 0, 'A Apple encerrou o suporte no Windows em 2016', '1', '1');

-- Alerta do inventário: um por computador com software desatualizado ou sem suporte
INSERT INTO cmdb.alerta_regra (id, codigo, nome, ativo, abrir_chamado, limite, urgencia) VALUES
(9, 'software_desatualizado', 'Software desatualizado ou sem suporte', true, false, NULL, 3)
ON CONFLICT DO NOTHING;

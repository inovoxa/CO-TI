-- Software suspeito ou não autorizado: qualquer instalação vira alerta próprio, com urgência alta. Não substitui o
-- antivírus: o agente OCS só vê o que aparece em "Adicionar ou remover programas".
ALTER TABLE cmdb.software_regra DROP CONSTRAINT ck_cmdb_software_regra_tipo;
ALTER TABLE cmdb.software_regra ADD CONSTRAINT ck_cmdb_software_regra_tipo
    CHECK (tipo IN ('minima', 'recente', 'sem_suporte', 'suspeito'));

-- Ponto de partida. Os de acesso remoto valem para órgão que usa outro programa (ex.: Aspia): se a TI usa um deles,
-- desligue a regra dele.
INSERT INTO cmdb.software_regra (id, nome, padrao, excluir, tipo, motivo, creator, updater) VALUES
(16, 'KMSpico',            'kmspico',        NULL, 'suspeito', 'Ativador pirata do Windows/Office; costuma vir com malware', '1', '1'),
(17, 'KMSAuto',            'kmsauto',        NULL, 'suspeito', 'Ativador pirata do Windows/Office; costuma vir com malware', '1', '1'),
(18, 'AutoKMS',            'autokms',        NULL, 'suspeito', 'Ativador pirata do Windows/Office; costuma vir com malware', '1', '1'),
(19, 'Wave Browser',       'wave browser',   NULL, 'suspeito', 'Navegador indesejado que entra escondido em instaladores', '1', '1'),
(20, 'OneLaunch',          'onelaunch',      NULL, 'suspeito', 'Programa indesejado que entra escondido em instaladores', '1', '1'),
(21, 'Shift Browser',      'shift browser',  NULL, 'suspeito', 'Navegador indesejado que entra escondido em instaladores', '1', '1'),
(22, 'WebDiscover',        'webdiscover',    NULL, 'suspeito', 'Navegador indesejado que entra escondido em instaladores', '1', '1'),
(23, 'Segurazo',           'segurazo',       NULL, 'suspeito', 'Falso antivírus difícil de remover', '1', '1'),
(24, 'SAntivirus',         'santivirus',     NULL, 'suspeito', 'Falso antivírus difícil de remover (Segurazo)', '1', '1'),
(25, 'ByteFence',          'bytefence',      NULL, 'suspeito', 'Programa indesejado que entra escondido em instaladores', '1', '1'),
(26, 'Reimage Repair',     'reimage repair', NULL, 'suspeito', 'Falso otimizador que entra escondido em instaladores', '1', '1'),
(27, 'uTorrent',           'utorrent',       NULL, 'suspeito', 'Cliente de torrent: pirataria e risco de malware', '1', '1'),
(28, 'BitTorrent',         'bittorrent',     NULL, 'suspeito', 'Cliente de torrent: pirataria e risco de malware', '1', '1'),
(29, 'AnyDesk',            'anydesk',        NULL, 'suspeito', 'Acesso remoto instalado fora da TI: porta de entrada comum em golpes', '1', '1'),
(30, 'TeamViewer',         'teamviewer',     NULL, 'suspeito', 'Acesso remoto instalado fora da TI: porta de entrada comum em golpes', '1', '1'),
(31, 'RustDesk',           'rustdesk',       NULL, 'suspeito', 'Acesso remoto instalado fora da TI: porta de entrada comum em golpes', '1', '1');

INSERT INTO cmdb.alerta_regra (id, codigo, nome, ativo, abrir_chamado, limite, urgencia) VALUES
(10, 'software_suspeito', 'Software suspeito ou não autorizado', true, false, NULL, 4)
ON CONFLICT DO NOTHING;

-- Sino do monitoramento sem enxurrada: a queda só vira aviso se continuar fora por alguns minutos (uma piscada na rede
-- não avisa), e as quedas confirmadas na mesma rodada viram um aviso só ("12 monitores fora do ar") por pessoa.
-- sino_avisado_desde guarda o estado_desde da queda já avisada: a mesma queda nunca avisa duas vezes.
ALTER TABLE monitor.monitor ADD COLUMN sino_avisado_desde timestamp NULL;
COMMENT ON COLUMN monitor.monitor.sino_avisado_desde IS 'estado_desde da queda já avisada no sino (a mesma queda não avisa de novo)';

-- o que já está fora agora já foi avisado do jeito antigo: não avisa de novo ao subir esta versão
UPDATE monitor.monitor SET sino_avisado_desde = estado_desde WHERE estado = 0 AND deleted = 0;

INSERT INTO system_notify_template (id, name, code, nickname, content, type, params, status, remark, creator, updater, deleted) VALUES
(9024, 'Vários monitores fora do ar', 'coti_monitor_cairam', 'Monitoramento', '{quantidade} monitores fora do ar: {monitores}', 2,
 '["quantidade","monitores","link"]', 0, 'Quedas confirmadas na mesma rodada, num aviso só', '1', '1', 0);

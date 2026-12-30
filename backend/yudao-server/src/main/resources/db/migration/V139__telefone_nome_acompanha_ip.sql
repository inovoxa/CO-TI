-- Telefones com nome automático mostravam o IP de quando foram cadastrados (o IP muda por DHCP e só a coluna IP
-- acompanhava), "Avaya 10.0.0.1" ou um nome AVX… do DNS que às vezes era de outro aparelho (IP reaproveitado).
-- Passam a ter o nome real do telefone, o mesmo que ele devolve no sysName: o de fábrica do Avaya, "AVX" + os 6
-- últimos dígitos do MAC (Normalizacao.nomeDoTelefone). O SNMP troca pelo nome configurado no aparelho, se houver.
-- Nome digitado pela equipe não muda. Prefixos: os da Avaya em inventario/fabricantes-mac.tsv.
UPDATE cmdb.ativo
   SET nome = 'AVX' || upper(right(regexp_replace(mac, '[^0-9A-Fa-f]', '', 'g'), 6))
 WHERE tipo = 'telefone' AND deleted = 0
   AND length(regexp_replace(mac, '[^0-9A-Fa-f]', '', 'g')) = 12
   AND upper(left(mac, 8)) IN (
        '00:04:0D', '00:1B:4F', '00:54:9F', '00:E0:07', '04:8A:15', '10:CD:AE', '14:61:2F', '24:B2:09', '24:D9:21', '2C:F4:C5',
        '34:75:C7', '38:BB:3C', '3C:3A:73', '3C:B1:5B', '44:32:2A', '50:61:84', '50:CD:22', '58:16:26', '60:49:C1', '64:6A:52',
        '64:A7:DD', '64:C3:54', '6C:A8:49', '6C:FA:58', '70:30:18', '70:38:EE', '70:52:C5', '70:7C:69', '80:1D:AA', '84:83:71',
        '90:FB:5B', 'A0:09:ED', 'A0:12:90', 'A0:51:C6', 'A4:25:1B', 'A4:78:86', 'A4:D5:30', 'B0:AD:AA', 'B4:47:5E', 'B4:A9:5A',
        'B4:B0:17', 'BC:AD:AB', 'C0:57:BC', 'C4:BE:D4', 'C8:1F:EA', 'C8:F4:06', 'CC:F9:54', 'D4:78:56', 'D4:EA:0E', 'E4:5D:52',
        'F8:15:47', 'F8:73:A2', 'FC:83:99', 'FC:A8:41')
   AND (btrim(nome) ~ '^([[:alpha:]]+ )?\d{1,3}(\.\d{1,3}){3}$' OR btrim(nome) ~* '^AVX[0-9A-F]{6}(\..*)?$')
   AND nome IS DISTINCT FROM 'AVX' || upper(right(regexp_replace(mac, '[^0-9A-Fa-f]', '', 'g'), 6));

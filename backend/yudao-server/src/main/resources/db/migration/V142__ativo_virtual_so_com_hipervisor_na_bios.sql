-- Máquina virtual passa a ser só quem tem hipervisor no fabricante ou no modelo da BIOS (Normalizacao.tipo).
-- Antes bastava o agente informar virtualização (VMSYSTEM) diferente de "Physical": no Windows 10 e 11 com Hyper-V ou
-- Integridade da memória (VBS) ligados ele informa "Hyper-V" numa máquina física, e Dell OptiPlex, Vostro, placas
-- Gigabyte e Positivo apareciam como máquina virtual (e contavam como servidor nos relatórios).
--
-- Aqui corrigem-se as que já estão cadastradas. O chassi não fica guardado, então volta como servidor quem tem sistema
-- de servidor e como desktop o resto; um notebook acerta sozinho no próximo inventário do agente.
WITH corrigidos AS (
    UPDATE cmdb.ativo a
    SET tipo = CASE WHEN a.so_nome ILIKE '%server%' THEN 'servidor' ELSE 'desktop' END,
        update_time = now()
    WHERE a.deleted = 0
      AND a.tipo = 'virtual'
      AND coalesce(btrim(a.fabricante), '') || coalesce(btrim(a.modelo), '') <> ''
      AND lower(coalesce(a.fabricante, '') || ' ' || coalesce(a.modelo, '')) !~
          '(vmware|virtualbox|innotek|kvm|qemu|xen|hyper-v|virtual machine|proxmox|bochs|parallels|openstack|google compute engine|amazon ec2)'
    RETURNING a.id, a.tipo
)
INSERT INTO cmdb.historico (id, ativo_id, quando, tipo, campo, antes, depois, creator, updater)
SELECT nextval('cmdb.historico_seq'), c.id, now(), 'campo', 'tipo', 'virtual', c.tipo, 'V142', 'V142'
FROM corrigidos c;

package cn.iocoder.yudao.module.infraestrutura.service;

import cn.iocoder.yudao.module.infraestrutura.controller.admin.vo.InfraVOs;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

/** A situação do backup sai dos arquivos que o container de backup grava (deploy/backup/backup.sh). */
class BackupServiceTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 3, 12, 0);

    private static String iso(LocalDateTime t) {
        return t.atZone(ZoneId.systemDefault()).toOffsetDateTime().toString();
    }

    private static void ultimo(Path d, LocalDateTime quando) throws Exception {
        Files.writeString(d.resolve("ultimo.json"), "{\"quando\":\"" + iso(quando) + "\",\"banco\":\"coti-x.dump\",\"bytesBanco\":1000,"
                + "\"anexos\":\"arquivos-x.tar.gz\",\"bytesAnexos\":50}\n");
    }

    @Test
    void semPasta(@TempDir Path d) {
        assertEquals("sem_pasta", BackupService.ler(d.resolve("nao-existe"), AGORA).situacao());
    }

    @Test
    void recenteEstaOk(@TempDir Path d) throws Exception {
        ultimo(d, AGORA.minusHours(10));
        Files.writeString(d.resolve("coti-20261203-0230.dump"), "x".repeat(100));
        Files.writeString(d.resolve("arquivos-20261203-0230.tar.gz"), "x".repeat(20));
        Files.writeString(d.resolve("agenda.json"), "{\"hora\":\"02:30\",\"dias\":14}\n");
        InfraVOs.Backup b = BackupService.ler(d, AGORA);
        assertEquals("ok", b.situacao());
        assertEquals(1000L, b.bytesBanco());
        assertEquals(1, b.arquivos());
        assertEquals(120, b.totalBytes());
        assertEquals("02:30", b.hora());
        assertEquals(14, b.dias());
    }

    @Test
    void antigoEstaAtrasado(@TempDir Path d) throws Exception {
        ultimo(d, AGORA.minusHours(50));
        InfraVOs.Backup b = BackupService.ler(d, AGORA);
        assertEquals("atrasado", b.situacao());
        assertTrue(b.mensagem().contains("50 horas"), b.mensagem());
    }

    @Test
    void nenhumBackupEstaAtrasado(@TempDir Path d) {
        assertEquals("atrasado", BackupService.ler(d, AGORA).situacao());
    }

    @Test
    void falhaDepoisDoUltimoBomPrevalece(@TempDir Path d) throws Exception {
        ultimo(d, AGORA.minusHours(30));
        Files.writeString(d.resolve("ultimo-erro.json"), "{\"quando\":\"" + iso(AGORA.minusHours(6))
                + "\",\"erro\":\"pg_dump: error: connection to server failed\"}\n");
        InfraVOs.Backup b = BackupService.ler(d, AGORA);
        assertEquals("falhou", b.situacao());
        assertTrue(b.mensagem().contains("connection to server failed"), b.mensagem());
    }

    @Test
    void falhaAntigaNaoContaDepoisDeUmBackupBom(@TempDir Path d) throws Exception {
        Files.writeString(d.resolve("ultimo-erro.json"), "{\"quando\":\"" + iso(AGORA.minusHours(30)) + "\",\"erro\":\"x\"}\n");
        ultimo(d, AGORA.minusHours(2));
        assertEquals("ok", BackupService.ler(d, AGORA).situacao());
    }

    @Test
    void arquivoEstragadoNaoDerruba(@TempDir Path d) throws Exception {
        Files.writeString(d.resolve("ultimo.json"), "{meio escrito");
        assertEquals("atrasado", BackupService.ler(d, AGORA).situacao());
        // a data do script vem com fuso (date -Iseconds)
        assertNotNull(OffsetDateTime.parse("2026-12-01T13:29:36-03:00"));
    }
}

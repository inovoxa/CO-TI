package cn.iocoder.yudao.module.infraestrutura.service;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.infraestrutura.controller.admin.vo.InfraVOs;
import cn.iocoder.yudao.module.system.service.retencao.AvisoInfraService;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.stream.Stream;

/**
 * Saúde do próprio CO-TI: o backup (pela pasta que o container de backup grava, montada só para leitura no backend) e as
 * rotinas agendadas com erro. Problema vira aviso no sino dos administradores, no máximo uma vez por dia por assunto.
 */
@Slf4j
@Service
public class BackupService {

    /** Backup diário: com mais que isto desde o último bom, está atrasado (um dia e uma folga) */
    static final Duration ATRASO = Duration.ofHours(26);

    @Value("${coti.infra.backup-pasta:/backups}")
    private String pasta;

    @Resource
    private AvisoInfraService avisoInfra;
    @Resource
    private JdbcTemplate jdbcTemplate;

    public InfraVOs.Backup situacao() {
        return ler(Path.of(pasta), LocalDateTime.now());
    }

    /** Lê a pasta: ultimo.json (o último bom), ultimo-erro.json (a última falha), agenda.json e os arquivos guardados. */
    static InfraVOs.Backup ler(Path dir, LocalDateTime agora) {
        if (!Files.isDirectory(dir)) {
            return new InfraVOs.Backup("sem_pasta", "A pasta de backups não está ligada ao CO-TI: não dá para conferir daqui."
                    + " No docker-compose, o backend precisa de \"./backups:/backups:ro\".", null, null, null, null, null, 0, 0, null, null, null);
        }
        JsonNode ultimo = json(dir.resolve("ultimo.json"));
        JsonNode erro = json(dir.resolve("ultimo-erro.json"));
        JsonNode agenda = json(dir.resolve("agenda.json"));
        LocalDateTime quando = data(ultimo, "quando");
        LocalDateTime falhaEm = data(erro, "quando");
        int arquivos = 0;
        long total = 0;
        LocalDateTime maisAntigo = null;
        try (Stream<Path> s = Files.list(dir)) {
            for (Path p : s.toList()) {
                String n = p.getFileName().toString();
                if (!(n.startsWith("coti-") && n.endsWith(".dump")) && !(n.startsWith("arquivos-") && n.endsWith(".tar.gz"))) {
                    continue;
                }
                total += Files.size(p);
                if (n.endsWith(".dump")) {
                    arquivos++;
                    LocalDateTime m = LocalDateTime.ofInstant(Files.getLastModifiedTime(p).toInstant(), ZoneId.systemDefault());
                    maisAntigo = maisAntigo == null || m.isBefore(maisAntigo) ? m : maisAntigo;
                }
            }
        } catch (IOException e) {
            log.warn("[ler][{}]", e.getMessage());
        }
        String hora = agenda == null ? null : texto(agenda, "hora");
        Integer dias = agenda == null || !agenda.hasNonNull("dias") ? null : agenda.get("dias").asInt();
        Long bytesBanco = ultimo == null || !ultimo.hasNonNull("bytesBanco") ? null : ultimo.get("bytesBanco").asLong();
        Long bytesAnexos = ultimo == null || !ultimo.hasNonNull("bytesAnexos") ? null : ultimo.get("bytesAnexos").asLong();

        String situacao;
        String mensagem;
        if (falhaEm != null && (quando == null || falhaEm.isAfter(quando))) {
            situacao = "falhou";
            mensagem = "O último backup falhou em " + texto(falhaEm) + ". Motivo: " + texto(erro, "erro");
        } else if (quando == null) {
            situacao = "atrasado";
            mensagem = "Nenhum backup feito ainda. Confira se o container de backup está rodando (docker compose up -d backup).";
        } else if (Duration.between(quando, agora).compareTo(ATRASO) > 0) {
            situacao = "atrasado";
            mensagem = "O último backup é de " + texto(quando) + " (há " + Duration.between(quando, agora).toHours() + " horas)."
                    + " Confira se o container de backup está rodando e se o servidor fica ligado no horário"
                    + (hora == null ? "" : " (" + hora + ")") + ".";
        } else {
            situacao = "ok";
            mensagem = "Último backup em " + texto(quando) + ".";
        }
        return new InfraVOs.Backup(situacao, mensagem, quando, bytesBanco, bytesAnexos, falhaEm,
                erro == null ? null : texto(erro, "erro"), arquivos, total, maisAntigo, hora, dias);
    }

    /** De hora em hora (junto da capacidade): avisa no sino se o backup falhou ou atrasou, e se há rotina com erro. */
    public void conferir() {
        InfraVOs.Backup b = situacao();
        if ("falhou".equals(b.situacao()) || "atrasado".equals(b.situacao())) {
            avisoInfra.avisar("backup-" + b.situacao(), "Backup do CO-TI: " + b.mensagem());
        }
        conferirRotinas();
    }

    /** Rotinas agendadas que falharam nas últimas 24 horas e continuam com erro. */
    void conferirRotinas() {
        List<String> comErro = jdbcTemplate.queryForList("""
                SELECT nome FROM infra_rotina WHERE status = 'erro' AND ultima_falha >= now() - interval '24 hours' ORDER BY nome
                """, String.class);
        if (!comErro.isEmpty()) {
            avisoInfra.avisar("rotinas-com-erro", comErro.size() + " rotina(s) agendada(s) do CO-TI com erro nas últimas 24 horas: "
                    + String.join(", ", comErro.stream().limit(5).toList()) + (comErro.size() > 5 ? "…" : "")
                    + ". Veja o erro em Infraestrutura → Rotinas.");
        }
    }

    private static JsonNode json(Path p) {
        try {
            return Files.isRegularFile(p) ? JsonUtils.parseTree(Files.readString(p)) : null;
        } catch (IOException | RuntimeException e) {
            return null;   // arquivo sendo escrito ou estragado: tratado como ausente
        }
    }

    private static LocalDateTime data(JsonNode n, String campo) {
        String s = n == null ? null : texto(n, campo);
        if (s == null) {
            return null;
        }
        try {
            return OffsetDateTime.parse(s).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String texto(JsonNode n, String campo) {
        return n.hasNonNull(campo) ? n.get(campo).asText() : null;
    }

    private static String texto(LocalDateTime t) {
        return String.format("%02d/%02d às %02d:%02d", t.getDayOfMonth(), t.getMonthValue(), t.getHour(), t.getMinute());
    }

}

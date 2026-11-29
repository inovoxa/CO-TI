package cn.iocoder.yudao.module.logs.service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.util.Base64;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.logs.enums.ErrorCodeConstants.HISTORICO_INVALIDO;

/**
 * Cabeçalho dos relatórios em PDF: nome do órgão, setor, endereço e logo. Uma linha só, porque cada órgão tem a própria
 * instalação do CO-TI.
 */
@Service
public class CabecalhoRelatorioService {

    static final int MAX_LOGO = 900 * 1024;

    @Resource
    private DataSource dataSource;

    private JdbcTemplate jdbc;

    @PostConstruct
    void iniciar() {
        jdbc = new JdbcTemplate(dataSource);
    }

    /** {@code logo} são os bytes da imagem (PNG ou JPEG); {@code logoTipo}, o tipo MIME */
    public record Cabecalho(String orgao, String setor, String endereco, byte[] logo, String logoTipo) {

        /** Para {@code <img src>}: o PDF e a tela usam a imagem embutida, sem buscar nada fora */
        public String logoDataUrl() {
            return logo == null ? null : "data:" + logoTipo + ";base64," + Base64.getEncoder().encodeToString(logo);
        }
    }

    /** O que a tela mostra e edita */
    public record CabecalhoVO(String orgao, String setor, String endereco, String logo) {
    }

    /** Nulo quando ainda não foi preenchido */
    public Cabecalho obter() {
        List<Cabecalho> l = jdbc.query("SELECT orgao, setor, endereco, logo, logo_tipo FROM logs.relatorio_cabecalho WHERE id = 1",
                (rs, i) -> new Cabecalho(rs.getString(1), rs.getString(2), rs.getString(3), rs.getBytes(4), rs.getString(5)));
        return l.isEmpty() ? null : l.get(0);
    }

    public CabecalhoVO tela() {
        Cabecalho c = obter();
        return c == null ? new CabecalhoVO(null, null, null, null) : new CabecalhoVO(c.orgao(), c.setor(), c.endereco(), c.logoDataUrl());
    }

    public void salvarTextos(String orgao, String setor, String endereco) {
        jdbc.update("INSERT INTO logs.relatorio_cabecalho (id, orgao, setor, endereco, update_time) VALUES (1, ?, ?, ?, now())"
                        + " ON CONFLICT (id) DO UPDATE SET orgao = EXCLUDED.orgao, setor = EXCLUDED.setor,"
                        + " endereco = EXCLUDED.endereco, update_time = now()",
                limitar(orgao, 150), limitar(setor, 150), limitar(endereco, 250));
    }

    /** Só PNG ou JPEG, até 900 KB; {@code null} tira o logo */
    public void salvarLogo(byte[] imagem) {
        String tipo = null;
        if (imagem != null) {
            if (imagem.length > MAX_LOGO) {
                throw exception(HISTORICO_INVALIDO, "o logo pode ter até 900 KB");
            }
            tipo = tipoImagem(imagem);
            if (tipo == null) {
                throw exception(HISTORICO_INVALIDO, "o logo precisa ser uma imagem PNG ou JPEG");
            }
        }
        jdbc.update("INSERT INTO logs.relatorio_cabecalho (id, logo, logo_tipo, update_time) VALUES (1, ?, ?, now())"
                + " ON CONFLICT (id) DO UPDATE SET logo = EXCLUDED.logo, logo_tipo = EXCLUDED.logo_tipo, update_time = now()",
                imagem, tipo);
    }

    /** Pelo conteúdo, não pela extensão do arquivo */
    static String tipoImagem(byte[] b) {
        if (b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "image/png";
        }
        if (b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        return null;
    }

    private static String limitar(String s, int max) {
        if (s == null || s.isBlank()) {
            return null;
        }
        String t = s.strip();
        return t.length() > max ? t.substring(0, max) : t;
    }

}

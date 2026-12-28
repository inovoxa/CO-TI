package cn.iocoder.yudao.module.inventario.service;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.inventario.controller.admin.vo.AtivoVOs;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TelefoneInventarioTest {

    @Test
    void buscaAchaMacEmQualquerFormatoSemConfundirComRamalOuIp() {
        assertEquals("001b4f", AtivoService.pedacoDeMac("00:1B:4F"));
        assertEquals("001b4f", AtivoService.pedacoDeMac("00-1b-4f"));
        assertEquals("001b4f", AtivoService.pedacoDeMac("001b4f"));
        assertEquals("001b4f1234", AtivoService.pedacoDeMac("001b.4f12.34"));
        assertEquals("a4b2", AtivoService.pedacoDeMac("a4b2"));
        // ramal, patrimônio e IP seguem pela busca de texto normal
        assertNull(AtivoService.pedacoDeMac("2031"));
        assertNull(AtivoService.pedacoDeMac("123456"));
        assertNull(AtivoService.pedacoDeMac("10.20.5.30"));
        assertNull(AtivoService.pedacoDeMac("recepção"));
        assertNull(AtivoService.pedacoDeMac("0a"));
    }

    @Test
    void macDigitadoViraOFormatoDaCasa() {
        assertEquals("00:1B:4F:12:34:56", AtivoService.mac("00-1b-4f-12-34-56"));
        assertEquals("00:1B:4F:12:34:56", AtivoService.mac("001B4F123456"));
        assertEquals("00:1B:4F:12:34:56", AtivoService.mac(" 001b.4f12.3456 "));
        assertNull(AtivoService.mac("  "));
        assertThrows(ServiceException.class, () -> AtivoService.mac("00:1B:4F:12:34"));
        assertThrows(ServiceException.class, () -> AtivoService.mac("00:00:00:00:00:00"));
        assertThrows(ServiceException.class, () -> AtivoService.mac("ramal 2031 00:1B:4F:12:34:56"));
    }

    @Test
    void situacaoAceitaORotuloOuOValor() {
        assertEquals("em_uso", TelefoneInventarioService.situacao("Em uso"));
        assertEquals("manutencao", TelefoneInventarioService.situacao("MANUTENÇÃO"));
        assertEquals("baixado", TelefoneInventarioService.situacao("baixado"));
        assertEquals("em_uso", TelefoneInventarioService.situacao("em_uso"));
        assertNull(TelefoneInventarioService.situacao(" "));
        assertThrows(IllegalArgumentException.class, () -> TelefoneInventarioService.situacao("quebrado"));
    }

    @Test
    void planilhaSaiNaOrdemDasColunasESemDadoPessoal() {
        AtivoVOs.Resp a = new AtivoVOs.Resp();
        a.setId(7L);
        a.setNome("Recepção UBS");
        a.setRamal("2031");
        a.setMac("00:1B:4F:12:34:56");
        a.setFabricante("Avaya");
        a.setSituacao("manutencao");
        a.setVistoNaRede(LocalDateTime.of(2026, 12, 1, 9, 5));
        a.setSwitchNome("SW-UBS");
        a.setSwitchPorta("Gi1/0/7");
        a.setUsuarioNome("Fulano");
        List<Object> l = TelefoneInventarioService.linha(a);
        assertEquals(TelefoneInventarioService.COLUNAS.size(), l.size());
        assertEquals(7L, l.get(TelefoneInventarioService.COLUNAS.indexOf("ID")));
        assertEquals("2031", l.get(TelefoneInventarioService.COLUNAS.indexOf("Número (ramal)")));
        assertEquals("Manutenção", l.get(TelefoneInventarioService.COLUNAS.indexOf("Situação")));
        assertEquals("01/12/2026 09:05", l.get(TelefoneInventarioService.COLUNAS.indexOf("Visto na rede")));
        assertEquals("SW-UBS · Gi1/0/7", l.get(TelefoneInventarioService.COLUNAS.indexOf("Switch / porta")));
        assertFalse(l.contains("Fulano"));
        assertEquals("Recepção UBS · ramal 2031 · 00:1B:4F:12:34:56", TelefoneInventarioService.rotulo("Recepção UBS", "2031", "00:1B:4F:12:34:56"));
    }

    @Test
    void buscaPorMacESemSinalSaoLidosPeloJSqlParser() {
        assertDoesNotThrow(() -> CCJSqlParserUtil.parse("SELECT id FROM cmdb.ativo WHERE deleted = 0 AND (nome ILIKE ? OR ramal ILIKE ?"
                + " OR mac ILIKE ? OR regexp_replace(lower(mac), '[^0-9a-f]', '', 'g') LIKE ?)"));
        assertDoesNotThrow(() -> CCJSqlParserUtil.parse("SELECT id FROM cmdb.ativo WHERE deleted = 0 AND tipo = ? AND situacao <> ? AND "
                + AtivoService.ULTIMO_SINAL + " < ?"));
    }

    @Test
    void planilhaDaCentralComOutrosTitulosTambemEntra() {
        for (String t : new String[]{"Extensão", "Extension", "Ramal"}) {
            assertEquals("ramal", TelefoneInventarioService.TITULOS.get(cn.iocoder.yudao.framework.excel.core.util.Planilha.titulo(t)), t);
        }
        for (String t : new String[]{"MAC Address", "Endereço MAC", "Endereço físico", "MAC"}) {
            assertEquals("mac", TelefoneInventarioService.TITULOS.get(cn.iocoder.yudao.framework.excel.core.util.Planilha.titulo(t)), t);
        }
        // o que só sai na planilha não volta
        assertNull(TelefoneInventarioService.TITULOS.get(cn.iocoder.yudao.framework.excel.core.util.Planilha.titulo("Na lista de ramais")));
        assertNull(TelefoneInventarioService.TITULOS.get(cn.iocoder.yudao.framework.excel.core.util.Planilha.titulo("Visto na rede")));
    }

}

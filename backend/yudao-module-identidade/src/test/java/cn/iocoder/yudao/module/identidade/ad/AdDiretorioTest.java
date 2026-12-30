package cn.iocoder.yudao.module.identidade.ad;

import cn.iocoder.yudao.module.identidade.config.AdProperties;
import cn.iocoder.yudao.module.system.service.auth.AutenticadorExterno.Motivo;
import com.unboundid.ldap.listener.InMemoryDirectoryServer;
import com.unboundid.ldap.listener.InMemoryDirectoryServerConfig;
import com.unboundid.ldap.sdk.LDAPConnection;
import com.unboundid.ldap.sdk.LDAPConnectionPool;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Servidor LDAP em memória com a forma de um AD: OUs aninhadas, sAMAccountName, memberOf e userAccountControl.
 */
class AdDiretorioTest {

    private static final String BASE = "DC=empresa,DC=local";
    private static InMemoryDirectoryServer servidor;
    private static AdDiretorio diretorio;

    @BeforeAll
    static void subir() throws Exception {
        InMemoryDirectoryServerConfig cfg = new InMemoryDirectoryServerConfig(BASE);
        cfg.setSchema(null); // atributos do AD (sAMAccountName, memberOf...) não estão no schema padrão
        cfg.addAdditionalBindCredentials("CN=svc-coti,DC=empresa,DC=local", "senha-servico");
        servidor = new InMemoryDirectoryServer(cfg);
        servidor.startListening();
        servidor.add("dn: " + BASE, "objectClass: domain", "dc: empresa");
        servidor.add("dn: OU=Sede," + BASE, "objectClass: organizationalUnit", "ou: Sede");
        servidor.add("dn: OU=TI,OU=Sede," + BASE, "objectClass: organizationalUnit", "ou: TI");
        servidor.add("dn: OU=Suporte,OU=TI,OU=Sede," + BASE, "objectClass: organizationalUnit", "ou: Suporte");
        conta("ana.souza", "CN=Ana Souza,OU=Suporte,OU=TI,OU=Sede," + BASE, "Senha#Forte2026", 512,
                "CN=GG-TI-NOC,OU=Grupos," + BASE);
        conta("bruno", "CN=Bruno Lima,OU=Sede," + BASE, "outra-senha", 514); // 514 = 512 + conta desativada
        for (int i = 0; i < 7; i++) {
            conta("lote" + i, "CN=Lote " + i + ",OU=TI,OU=Sede," + BASE, "x", 512);
        }

        AdProperties props = new AdProperties();
        props.setBaseUsuarios(BASE);
        props.setOuRaiz("OU=Sede," + BASE);
        props.setFiltroUsuarios("(objectClass=user)");
        props.setTamanhoPagina(3); // força várias páginas na listagem

        LDAPConnection c = servidor.getConnection();
        c.bind("CN=svc-coti,DC=empresa,DC=local", "senha-servico");
        diretorio = new AdDiretorio(props, new LDAPConnectionPool(c, 2), false);
    }

    private static void conta(String login, String dn, String senha, int uac, String... grupos) throws Exception {
        List<String> ldif = new ArrayList<>(List.of("dn: " + dn, "objectClass: top", "objectClass: user",
                "sAMAccountName: " + login, "displayName: " + dn.substring(3, dn.indexOf(',')),
                "mail: " + login + "@empresa.local", "userPassword: " + senha, "userAccountControl: " + uac));
        for (String g : grupos) {
            ldif.add("memberOf: " + g);
        }
        servidor.add(ldif.toArray(new String[0]));
    }

    @AfterAll
    static void descer() {
        diretorio.close();
        servidor.shutDown(true);
    }

    @Test
    void varreduraDaHigieneLeUsoSenhaEPrivilegio() throws Exception {
        // OU própria, apagada no fim: as outras contagens deste teste não mudam
        String ou = "OU=Higiene," + BASE;
        String adm = "CN=Admin Antigo," + ou;
        String comum = "CN=Maria," + ou;
        servidor.add("dn: " + ou, "objectClass: organizationalUnit", "ou: Higiene");
        try {
            // 66048 = 512 + senha nunca expira; FILETIME de 2025-06-01 (UTC) = 133932096000000000; meio do ano, para o fuso não mudar o ano
            servidor.add("dn: " + adm, "objectClass: user", "sAMAccountName: admin.antigo", "userAccountControl: 66048",
                    "adminCount: 1", "memberOf: CN=Admins. do domínio,CN=Users," + BASE, "memberOf: CN=GG-Qualquer," + BASE,
                    "lastLogonTimestamp: 133932096000000000", "pwdLastSet: 133932096000000000", "whenCreated: 20200101120000.0Z");
            servidor.add("dn: " + comum, "objectClass: user", "sAMAccountName: maria", "userAccountControl: 512",
                    "lastLogonTimestamp: 0", "lockoutTime: 0");
            AdProperties p = new AdProperties();
            p.setBaseUsuarios(ou);
            p.setFiltroUsuarios("(objectClass=user)");
            p.setTamanhoPagina(1);
            LDAPConnection c = servidor.getConnection();
            c.bind("CN=svc-coti,DC=empresa,DC=local", "senha-servico");
            List<AdContaUso> lidas = new ArrayList<>();
            try (AdDiretorio d = new AdDiretorio(p, new LDAPConnectionPool(c, 1), false)) {
                d.listarUso(lidas::add);
            }
            assertEquals(2, lidas.size());
            AdContaUso a = lidas.stream().filter(x -> x.getLogin().equals("admin.antigo")).findFirst().orElseThrow();
            assertTrue(a.isAtiva());
            assertTrue(a.isSenhaNuncaExpira());
            assertTrue(a.isPrivilegiada());
            assertEquals(List.of("Admins. do domínio"), a.getGruposPrivilegiados());
            assertEquals(2025, a.getUltimoLogin().getYear());
            assertEquals(2020, a.getCriadaEm().getYear());
            AdContaUso m = lidas.stream().filter(x -> x.getLogin().equals("maria")).findFirst().orElseThrow();
            assertFalse(m.isPrivilegiada());
            assertFalse(m.isBloqueada());
            assertNull(m.getUltimoLogin());   // 0 = nunca entrou
        } finally {
            for (String dn : List.of(adm, comum, ou)) {
                try {
                    servidor.delete(dn);
                } catch (Exception ignorada) {
                    // não existia
                }
            }
        }
    }

    @Test
    void buscaPorAtributoDizQuantasContasAcharam() {
        assertEquals(1, diretorio.buscarPorAtributo("sAMAccountName", "ana.souza").size());
        assertEquals(0, diretorio.buscarPorAtributo("sAMAccountName", "ninguem").size());
        // caractere especial não vira curinga
        assertEquals(0, diretorio.buscarPorAtributo("sAMAccountName", "*").size());
        assertThrows(IllegalArgumentException.class, () -> diretorio.buscarPorAtributo("userPassword", "x"));
    }

    @Test
    void autenticaComSenhaCorretaELeAsOus() {
        AdUsuario ana = diretorio.autenticar("ana.souza", "Senha#Forte2026").orElseThrow();
        assertEquals("Ana Souza", ana.getNome());
        assertEquals("ana.souza@empresa.local", ana.getEmail());
        assertEquals(List.of("TI", "Suporte"), ana.getCaminhoOus());
        assertTrue(ana.getGrupos().contains("CN=GG-TI-NOC,OU=Grupos," + BASE));
        assertTrue(ana.isAtivo());
    }

    @Test
    void recusaSenhaErrada() {
        assertEquals(Optional.empty(), diretorio.autenticar("ana.souza", "Senha#Errada"));
    }

    @Test
    void senhaVaziaNuncaAutentica() {
        // no AD um bind com senha vazia "funciona" como anônimo; aqui tem que ser recusado antes
        assertEquals(Optional.empty(), diretorio.autenticar("ana.souza", ""));
        assertEquals(Optional.empty(), diretorio.autenticar("ana.souza", null));
    }

    @Test
    void loginComCaracteresDeFiltroNaoViraCuringa() {
        assertEquals(Optional.empty(), diretorio.buscarPorLogin("*"));
        assertEquals(Optional.empty(), diretorio.buscarPorLogin("ana*"));
        assertEquals(Optional.empty(), diretorio.buscarPorLogin("x)(sAMAccountName=ana.souza"));
    }

    @Test
    void contaDesativadaVemMarcada() {
        assertFalse(diretorio.buscarPorLogin("bruno").orElseThrow().isAtivo());
    }

    @Test
    void listaTodasAsContasEmPaginas() {
        List<String> logins = new ArrayList<>();
        diretorio.listarUsuarios(u -> logins.add(u.getLogin()));
        assertEquals(9, logins.size());
        assertTrue(logins.containsAll(List.of("ana.souza", "bruno", "lote0", "lote6")));
    }

    @Test
    void contaDiretoNaRaizTemCaminhoVazio() throws Exception {
        assertEquals(List.of(), AdDiretorio.caminhoOus("CN=Bruno,OU=Sede," + BASE, "OU=Sede," + BASE));
        assertEquals(List.of(), AdDiretorio.caminhoOus("CN=Fora,OU=Outra," + BASE, "OU=Sede," + BASE));
    }

    @Test
    void propriedadesComoNoAd() throws Exception {
        String dn = "CN=Carla Dias,OU=TI,OU=Sede," + BASE;
        // 2026-01-15 12:00:00 UTC em FILETIME
        long ft = (java.time.Instant.parse("2026-01-15T12:00:00Z").getEpochSecond() + 11_644_473_600L) * 10_000_000L;
        servidor.add("dn: " + dn, "objectClass: user", "sAMAccountName: carla", "userPrincipalName: carla@empresa.local",
                "displayName: Carla Dias", "mail: carla@empresa.local", "title: Analista", "department: TI",
                "company: Prefeitura", "manager: CN=Ana Souza,OU=Suporte,OU=TI,OU=Sede," + BASE,
                "userAccountControl: 66048" /* 512 + senha nunca expira */, "lastLogon: " + ft, "lastLogonTimestamp: 0",
                "badPwdCount: 2", "badPasswordTime: " + ft, "pwdLastSet: 0", "accountExpires: 9223372036854775807",
                "lockoutTime: " + ft, "whenCreated: 20200310143000.0Z", "profilePath: \\\\srv\\perfis\\carla",
                "homeDirectory: \\\\srv\\home\\carla", "homeDrive: H:", "primaryGroupID: 513",
                "memberOf: CN=GG-TI,OU=Grupos," + BASE, "memberOf: CN=Acesso VPN,OU=Grupos," + BASE);

        AdPropriedades p = diretorio.propriedades(dn, "carla").orElseThrow();
        assertEquals("carla@empresa.local", p.getUpn());
        assertEquals("Ana Souza", p.getGestorNome());
        assertTrue(p.isAtiva());
        assertTrue(p.isSenhaNuncaExpira());
        assertTrue(p.isTrocarSenhaNoLogon());
        assertTrue(p.isBloqueada());            // sem o atributo calculado, vale lockoutTime > 0
        assertNull(p.getContaExpiraEm());       // máximo = nunca
        assertNull(p.getUltimoLogonReplicado()); // 0 = nunca
        assertEquals(java.time.LocalDateTime.ofInstant(java.time.Instant.parse("2026-01-15T12:00:00Z"), java.time.ZoneId.systemDefault()),
                p.getUltimoLogon());
        assertEquals(2, p.getSenhasErradas());
        assertEquals(java.time.LocalDateTime.ofInstant(java.time.Instant.parse("2020-03-10T14:30:00Z"), java.time.ZoneId.systemDefault()),
                p.getCriadaEm());
        assertEquals("H:", p.getUnidadePastaBase());
        assertTrue(p.getGrupoPrincipal().startsWith("Domain Users"));
        assertEquals(List.of("Acesso VPN", "GG-TI"), p.getGrupos().stream().map(AdPropriedades.Grupo::getNome).toList());

        // mudou de OU: o DN guardado não existe mais, acha pelo login
        assertEquals(dn, diretorio.propriedades("CN=Carla Dias,OU=Velha," + BASE, "carla").orElseThrow().getDn());
        assertEquals(Optional.empty(), diretorio.propriedades("CN=Ninguem," + BASE, "ninguem"));
    }

    @Test
    void converteObjectGuidDoAd() {
        // GUID {01234567-89ab-cdef-0123-456789abcdef} como o AD guarda (3 primeiros campos invertidos)
        byte[] b = {0x67, 0x45, 0x23, 0x01, (byte) 0xab, (byte) 0x89, (byte) 0xef, (byte) 0xcd,
                0x01, 0x23, 0x45, 0x67, (byte) 0x89, (byte) 0xab, (byte) 0xcd, (byte) 0xef};
        assertEquals("01234567-89ab-cdef-0123-456789abcdef", AdDiretorio.guidParaTexto(b, "x"));
    }

    @Test
    void motivoDaRecusaVemDoCodigoDoAd() {
        String base = "80090308: LdapErr: DSID-0C09044E, comment: AcceptSecurityContext error, data %s, v4563";
        assertEquals(Motivo.SENHA, AdDiretorio.motivoDaRecusa(String.format(base, "52e")));
        assertEquals(Motivo.SENHA, AdDiretorio.motivoDaRecusa(String.format(base, "525")));
        assertEquals(Motivo.BLOQUEADA, AdDiretorio.motivoDaRecusa(String.format(base, "775")));
        assertEquals(Motivo.SENHA_VENCIDA, AdDiretorio.motivoDaRecusa(String.format(base, "532")));
        assertEquals(Motivo.TROCAR_SENHA, AdDiretorio.motivoDaRecusa(String.format(base, "773")));
        assertEquals(Motivo.DESATIVADA, AdDiretorio.motivoDaRecusa(String.format(base, "533")));
        assertEquals(Motivo.CONTA_VENCIDA, AdDiretorio.motivoDaRecusa(String.format(base, "701")));
        assertEquals(Motivo.FORA_DO_HORARIO, AdDiretorio.motivoDaRecusa(String.format(base, "530")));
        assertEquals(Motivo.SENHA, AdDiretorio.motivoDaRecusa("Invalid credentials"));
        assertEquals(Motivo.SENHA, AdDiretorio.motivoDaRecusa(null));
    }

}

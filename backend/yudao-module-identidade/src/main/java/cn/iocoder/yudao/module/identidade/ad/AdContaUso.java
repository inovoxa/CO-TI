package cn.iocoder.yudao.module.identidade.ad;

import lombok.Builder;
import lombok.Value;

import java.time.LocalDateTime;
import java.util.List;

/** Conta do AD com os dados de uso, para a higiene do AD (sem ler os grupos aninhados: a varredura fica leve). */
@Value
@Builder
public class AdContaUso {

    String guid;
    String login;
    String nome;
    String dn;
    String descricao;
    boolean ativa;
    boolean bloqueada;
    boolean senhaNuncaExpira;
    /** adminCount = 1: o AD protege a conta como administrativa (é ou foi membro de grupo de administradores) */
    boolean privilegiada;
    /** Grupos de administradores de que a conta é membro direto (nome do grupo) */
    List<String> gruposPrivilegiados;
    LocalDateTime ultimoLogin;
    LocalDateTime senhaTrocadaEm;
    LocalDateTime criadaEm;
    LocalDateTime expiraEm;

}

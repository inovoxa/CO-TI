package cn.iocoder.yudao.module.system.service.auth;

import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * CTI: diretório externo consultado no login antes da senha local (implementado pelo módulo identidade, para o AD).
 *
 * <p>Regras que a implementação deve seguir:
 * <ul>
 *   <li>{@link Tipo#ACEITO}: credencial válida no diretório; devolve o usuário local já provisionado/atualizado;</li>
 *   <li>{@link Tipo#RECUSADO}: a conta pertence ao diretório e a senha está errada (ou a conta está desativada lá).
 *       Nunca cai para a senha local, senão uma senha antiga do banco continuaria valendo;</li>
 *   <li>{@link Tipo#NAO_APLICAVEL}: a conta não é do diretório (ex.: administrador de contingência) ou o diretório
 *       está desligado; o login segue pela senha local.</li>
 * </ul>
 */
public interface AutenticadorExterno {

    enum Tipo { ACEITO, RECUSADO, NAO_APLICAVEL }

    /**
     * Por que o diretório recusou. Fora {@link #SENHA} e {@link #BLOQUEADA}, o AD só conta o motivo quando a senha
     * confere, então mostrar a mensagem não ajuda quem está chutando senha.
     */
    enum Motivo { SENHA, BLOQUEADA, SENHA_VENCIDA, TROCAR_SENHA, DESATIVADA, CONTA_VENCIDA, FORA_DO_HORARIO, INDISPONIVEL }

    @Getter
    @AllArgsConstructor
    class Resultado {
        private final Tipo tipo;
        private final AdminUserDO usuario;
        /** Só em {@link Tipo#RECUSADO} */
        private final Motivo motivo;

        public static Resultado aceito(AdminUserDO usuario) {
            return new Resultado(Tipo.ACEITO, usuario, null);
        }

        public static Resultado recusado(AdminUserDO usuario) {
            return new Resultado(Tipo.RECUSADO, usuario, Motivo.SENHA);
        }

        public static Resultado recusado(AdminUserDO usuario, Motivo motivo) {
            return new Resultado(Tipo.RECUSADO, usuario, motivo == null ? Motivo.SENHA : motivo);
        }

        public static Resultado naoAplicavel() {
            return new Resultado(Tipo.NAO_APLICAVEL, null, null);
        }
    }

    Resultado autenticar(String username, String password);

    /**
     * A conta é do diretório: nome, e-mail, telefone e senha vêm de lá (o login regrava os dados), então o perfil não
     * deixa mudar esses campos nem a senha local, que nunca é usada.
     */
    default boolean gerencia(Long userId) {
        return false;
    }

}

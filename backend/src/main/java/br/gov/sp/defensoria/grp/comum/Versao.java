package br.gov.sp.defensoria.grp.comum;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Objects;
import java.util.function.Supplier;
import org.hibernate.Hibernate;

/**
 * Versão do registro que vai para a tela junto com os dados. Ao gravar, a tela devolve o mesmo texto no
 * cabeçalho {@link EdicaoSimultanea#CABECALHO}, e o servidor avisa se alguém alterou o registro nesse meio-tempo.
 * <p>
 * O texto só é montado quando a resposta é escrita, depois do commit: assim a resposta de uma gravação já traz a
 * versão nova.
 */
public final class Versao {

    private final Supplier<String> texto;

    private Versao(Supplier<String> texto) {
        this.texto = texto;
    }

    /** Versão de um registro; nula se ele ainda não existe. */
    public static Versao de(EntidadeAuditavel registro) {
        if (registro == null) {
            return null;
        }
        EntidadeAuditavel e = (EntidadeAuditavel) Hibernate.unproxy(registro);
        return new Versao(() -> texto(e));
    }

    /** Versão calculada pelo conteúdo, para listas gravadas inteiras que não têm um registro próprio. */
    public static Versao doConteudo(String nome, Object... conteudo) {
        String t = nome + ":" + Integer.toHexString(Objects.hash(conteudo)) + ":" + conteudo.length;
        return new Versao(() -> t);
    }

    static String texto(EntidadeAuditavel e) {
        return prefixo(e) + e.getVersao();
    }

    /** Tipo e número do registro: identificam a qual registro a versão se refere. */
    static String prefixo(EntidadeAuditavel e) {
        return Hibernate.getClass(e).getSimpleName() + ":" + e.getId() + ":";
    }

    @JsonValue
    @Override
    public String toString() {
        return texto.get();
    }
}

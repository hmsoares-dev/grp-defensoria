package br.gov.sp.defensoria.grp.comum;

import jakarta.persistence.PostLoad;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Aviso de edição simultânea. A tela manda, ao gravar, a {@link Versao} do registro que ela abriu; se o banco já
 * tem outra, a gravação é recusada com {@link EdicaoSimultaneaException}.
 * <p>
 * A conferência acontece quando o registro é carregado, dentro da própria transação da gravação, e por isso vale
 * para todos os módulos sem código em cada um. Dali até o commit, quem protege é o {@code @Version}.
 * <p>
 * Só precisam chamar esta classe as gravações que incluem ou alteram conforme o registro exista
 * ({@link #conferirExistencia}) e as listas sem registro próprio ({@link #conferirConteudo}).
 */
public class EdicaoSimultanea {

    public static final String CABECALHO = "X-GRP-Versao";

    /** Versão mandada quando a tela abriu um cadastro ainda não preenchido. */
    public static final String NOVO = "novo";

    private static final String CONFERIDO = EdicaoSimultanea.class.getName() + ".conferido";

    @PostLoad
    void conferirAoCarregar(EntidadeAuditavel e) {
        String esperada = versaoDaTela();
        if (esperada == null || !emGravacao() || !esperada.startsWith(Versao.prefixo(e)) || jaConferido()) {
            return;
        }
        if (!esperada.equals(Versao.texto(e))) {
            throw alterado(e);
        }
        marcarConferido();
        marcarAlteracaoNoCommit(e);
    }

    /**
     * Para gravações que incluem quando o registro não existe e alteram quando existe.
     *
     * @param atual registro que está no banco, ou nulo
     */
    public static void conferirExistencia(EntidadeAuditavel atual) {
        String esperada = versaoDaTela();
        if (esperada == null) {
            return;
        }
        if (atual != null && NOVO.equals(esperada)) {
            throw alterado(atual);
        }
        if (atual == null && !NOVO.equals(esperada)) {
            throw new EdicaoSimultaneaException("Outra pessoa excluiu este registro depois que você o abriu. "
                    + "Nada foi gravado ainda.", NOVO, null, null);
        }
    }

    /** Para listas gravadas inteiras, sem registro próprio: compara com a versão do conteúdo atual. */
    public static void conferirConteudo(Versao atual) {
        String esperada = versaoDaTela();
        if (esperada != null && !esperada.equals(atual.toString())) {
            throw new EdicaoSimultaneaException("Outra pessoa alterou estes dados depois que você os abriu. "
                    + "Nada foi gravado ainda.", atual.toString(), null, null);
        }
    }

    private static EdicaoSimultaneaException alterado(EntidadeAuditavel e) {
        return new EdicaoSimultaneaException("Outra pessoa alterou este registro depois que você o abriu. "
                + "Nada foi gravado ainda.", Versao.texto(e),
                e.getAlteradoPor() != null ? e.getAlteradoPor() : e.getCriadoPor(),
                e.getAlteradoEm() != null ? e.getAlteradoEm() : e.getCriadoEm());
    }

    /**
     * Mudar só as listas do registro (itens de uma medição, corridas de um atestado...) não muda a versão dele.
     * Marcar a alteração garante que a versão, a data e o autor mudem em toda gravação feita pela tela.
     */
    private static void marcarAlteracaoNoCommit(EntidadeAuditavel e) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void beforeCommit(boolean somenteLeitura) {
                if (!somenteLeitura) {
                    e.marcarAlteracao();
                }
            }
        });
    }

    /** Fora disso é consulta: por exemplo, o perfil de quem está gravando, lido antes para conferir o acesso. */
    private static boolean emGravacao() {
        return TransactionSynchronizationManager.isActualTransactionActive()
                && !TransactionSynchronizationManager.isCurrentTransactionReadOnly();
    }

    private static String versaoDaTela() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes r
                ? r.getRequest().getHeader(CABECALHO) : null;
    }

    private static boolean jaConferido() {
        return RequestContextHolder.currentRequestAttributes()
                .getAttribute(CONFERIDO, RequestAttributes.SCOPE_REQUEST) != null;
    }

    private static void marcarConferido() {
        RequestContextHolder.currentRequestAttributes().setAttribute(CONFERIDO, true, RequestAttributes.SCOPE_REQUEST);
    }
}

package br.gov.sp.defensoria.grp.comum;

import br.gov.sp.defensoria.grp.comum.acesso.AcessoUsuario;
import br.gov.sp.defensoria.grp.comum.acesso.Area;
import br.gov.sp.defensoria.grp.comum.auditoria.RegistroAuditoria;
import br.gov.sp.defensoria.grp.comum.auditoria.TipoEvento;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.support.RequestContextUtils;

/**
 * Travas que só o Administrador Geral passa por cima. No lugar de recusar direto, a regra chama
 * {@link #exigir(Trava, String)}:
 * <ul>
 *   <li>quem não é Administrador Geral recebe a recusa de sempre;</li>
 *   <li>o Administrador Geral recebe {@link LiberacaoNecessariaException}: a tela mostra a mensagem, pede a
 *       justificativa e repete o pedido com as travas liberadas ({@link #CABECALHO}) e a justificativa;</li>
 *   <li>liberada, a operação segue e a liberação fica na trilha de auditoria, na mesma transação.</li>
 * </ul>
 * Quais travas ele pode liberar e o tamanho mínimo da justificativa se mudam em Tabelas, Regras do sistema
 * ({@link RegraSistema}), pela data de hoje.
 * Chamar sempre dentro da transação da gravação. As contas entre documentos (nota dentro do
 * empenho, pagamento dentro da programação...) não são trava: continuam valendo para todos.
 */
public final class Liberacao {

    /** Travas liberadas pela pessoa, separadas por vírgula. */
    public static final String CABECALHO = "X-GRP-Liberar";

    /** Justificativa, codificada como em endereço da web (cabeçalho não aceita acento). */
    public static final String CABECALHO_JUSTIFICATIVA = "X-GRP-Justificativa";

    public static final int JUSTIFICATIVA_MAXIMO = 500;

    private static final String REGISTRADAS = Liberacao.class.getName() + ".registradas";

    private Liberacao() {
    }

    /** Recusa a operação, a não ser que o Administrador Geral tenha liberado a trava. */
    public static void exigir(Trava trava, String mensagem) {
        exigir(trava, trava.area(), mensagem, mensagem);
    }

    /**
     * @param area módulo em que a liberação aparece na auditoria
     * @param recusa o que lê quem não é Administrador Geral
     * @param consequencia o que o Administrador Geral lê antes de justificar (fica também na auditoria)
     */
    public static void exigir(Trava trava, Area area, String recusa, String consequencia) {
        HttpServletRequest requisicao = requisicao();
        if (requisicao == null || !administradorGeral(requisicao)) {
            throw new RegraNegocioException(recusa);
        }
        RegrasDoSistema regras = RequestContextUtils.findWebApplicationContext(requisicao).getBean(RegrasDoSistema.class);
        LocalDate hoje = LocalDate.now();
        if (RegraSistema.NAO_PERMITE.equals(regras.valor(RegraSistema.daTrava(trava), hoje))) {
            throw new RegraNegocioException(recusa + " Hoje nem o Administrador Geral pode liberar esta regra (Tabelas, "
                    + "Regras do sistema: “" + trava.nome() + "”).");
        }
        int minimo = Integer.parseInt(regras.valor(RegraSistema.GERAL_JUSTIFICATIVA_MINIMA, hoje));
        String justificativa = justificativa(requisicao);
        if (justificativa == null || justificativa.length() < minimo || !liberadas(requisicao).contains(trava.name())) {
            throw new LiberacaoNecessariaException(trava, consequencia, minimo);
        }
        registrar(requisicao, trava, area, consequencia, justificativa);
    }

    /** Se quem faz o pedido é Administrador Geral. */
    public static boolean administradorGeral() {
        HttpServletRequest requisicao = requisicao();
        return requisicao != null && administradorGeral(requisicao);
    }

    /** Justificativa das liberações já usadas neste pedido, ou null. Entra como motivo dos demais eventos dele. */
    public static String justificativaUsada() {
        HttpServletRequest requisicao = requisicao();
        return requisicao == null || requisicao.getAttribute(REGISTRADAS) == null ? null : justificativa(requisicao);
    }

    private static void registrar(HttpServletRequest requisicao, Trava trava, Area area, String mensagem, String justificativa) {
        @SuppressWarnings("unchecked")
        Set<String> feitas = requisicao.getAttribute(REGISTRADAS) instanceof Set<?> s ? (Set<String>) s : new HashSet<>();
        if (!feitas.add(trava.name() + mensagem)) {
            return;
        }
        requisicao.setAttribute(REGISTRADAS, feitas);
        RequestContextUtils.findWebApplicationContext(requisicao).getBean(RegistroAuditoria.class)
                .registrar(area, TipoEvento.LIBERACAO, "Liberação do Administrador Geral", "regra do GRP", null,
                        trava.nome() + ": " + mensagem, justificativa, List.of());
    }

    private static boolean administradorGeral(HttpServletRequest requisicao) {
        return requisicao.getAttribute(AcessoUsuario.class.getName()) instanceof AcessoUsuario a && a.administradorGeral();
    }

    private static Set<String> liberadas(HttpServletRequest requisicao) {
        String texto = requisicao.getHeader(CABECALHO);
        return texto == null ? Set.of() : new HashSet<>(Arrays.asList(texto.split("\\s*,\\s*")));
    }

    private static String justificativa(HttpServletRequest requisicao) {
        String texto = requisicao.getHeader(CABECALHO_JUSTIFICATIVA);
        if (texto == null) {
            return null;
        }
        try {
            // "+" fica como está: a tela usa encodeURIComponent, em que espaço é %20
            String t = URLDecoder.decode(texto.replace("+", "%2B"), StandardCharsets.UTF_8).strip();
            return t.isEmpty() || t.length() > JUSTIFICATIVA_MAXIMO ? null : t;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static HttpServletRequest requisicao() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes r ? r.getRequest() : null;
    }
}

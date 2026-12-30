package br.gov.sp.defensoria.grp.comum.acesso;

import static br.gov.sp.defensoria.grp.comum.acesso.Area.ATAS;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.AUDITORIA;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.CONTRATOS;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.CONTROLE_INTERNO;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.DESPESAS;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.EQUIPAMENTOS;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.FROTA;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.IMOVEIS;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.LICITACOES;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.LICITACOES_PNCP;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.PCA;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.PCA_APROVACAO;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.PCA_DEMANDAS;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.PCA_REABERTURA;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.OBRAS;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.OBRAS_REABERTURA;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.ORCAMENTO;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.ORCAMENTO_IMPORTACAO;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.ORCAMENTO_PUBLICACAO;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.PERFIS;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.PORTAL;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.PORTAL_ACESSOS;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.PORTAL_DOCUMENTOS;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.RECEITA;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.RECEITA_EXCLUSAO;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.RECEITA_FECHAMENTO;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.TABELAS;
import static br.gov.sp.defensoria.grp.comum.acesso.Area.UNIDADES;
import static br.gov.sp.defensoria.grp.comum.acesso.Nivel.COMPLETO;
import static br.gov.sp.defensoria.grp.comum.acesso.Nivel.CONSULTA;
import static br.gov.sp.defensoria.grp.comum.acesso.Nivel.EDICAO;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.PathContainer;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * Quem pode chamar cada endereço da API, pelos perfis de acesso.
 * <p>
 * Regra geral dentro de um módulo: consultar (GET) exige "Apenas consulta"; incluir e alterar (POST/PUT)
 * exige "Consulta, inclusão e alteração"; excluir (DELETE) exige "Acesso completo". As exceções
 * (aprovar, receber, desativar, tarefas sensíveis) vêm antes, na lista abaixo. Vale a primeira regra
 * que casar com o endereço; endereço que não estiver na lista só o Administrador usa.
 */
@Component
public class RegrasDeAcesso implements AuthorizationManager<RequestAuthorizationContext> {

    /** Exigência de uma regra. */
    private sealed interface Requisito {
        boolean atendido(AcessoUsuario acesso, HttpMethod metodo);
    }

    /** Qualquer pessoa logada, mesmo sem perfil (para saber o que pode ver). */
    private record Logado() implements Requisito {
        public boolean atendido(AcessoUsuario acesso, HttpMethod metodo) {
            return acesso.login() != null;
        }
    }

    /** Listas usadas para escolher nas telas de vários módulos (UGs, naturezas, fontes...): quem tem algum acesso. */
    private record Catalogo() implements Requisito {
        public boolean atendido(AcessoUsuario acesso, HttpMethod metodo) {
            return acesso.temAlgumAcesso();
        }
    }

    /** Só quem tem acesso completo a tudo. */
    private record Administrador() implements Requisito {
        public boolean atendido(AcessoUsuario acesso, HttpMethod metodo) {
            return acesso.administrador();
        }
    }

    /** Nível fixo em uma das áreas. */
    private record Fixo(Nivel nivel, List<Area> areas) implements Requisito {
        public boolean atendido(AcessoUsuario acesso, HttpMethod metodo) {
            return acesso.podeEmAlguma(areas, nivel);
        }
    }

    /** Nível pela operação (consulta/edição/exclusão) em uma das áreas; a consulta também por leitores de outros módulos. */
    private record PelaOperacao(List<Area> areas, List<Area> leitores) implements Requisito {
        public boolean atendido(AcessoUsuario acesso, HttpMethod metodo) {
            Nivel exigido = nivelDaOperacao(metodo);
            return acesso.podeEmAlguma(areas, exigido) || exigido == CONSULTA && acesso.podeEmAlguma(leitores, CONSULTA);
        }
    }

    private record Regra(Set<HttpMethod> metodos, List<PathPattern> padroes, Requisito requisito) {
        boolean casa(HttpMethod metodo, PathContainer caminho) {
            return (metodos.isEmpty() || metodos.contains(metodo)) && padroes.stream().anyMatch(p -> p.matches(caminho));
        }
    }

    private static final Set<HttpMethod> GET = Set.of(HttpMethod.GET, HttpMethod.HEAD);
    private static final Set<HttpMethod> POST = Set.of(HttpMethod.POST);
    private static final Set<HttpMethod> PUT = Set.of(HttpMethod.PUT);
    private static final Set<HttpMethod> POST_PUT = Set.of(HttpMethod.POST, HttpMethod.PUT);
    private static final Set<HttpMethod> QUALQUER = Set.of();

    /** Módulos cujas telas usam dados do Orçamento (escolher dotação, exercício...). */
    private static final List<Area> USAM_ORCAMENTO = List.of(RECEITA, CONTRATOS, ATAS, DESPESAS, OBRAS);
    /** Módulos cujas telas usam fornecedores e contratos. */
    private static final List<Area> USAM_CONTRATOS = List.of(ATAS, DESPESAS, OBRAS, FROTA);

    private static final List<Regra> REGRAS = List.of(
            // Do próprio usuário
            regra(QUALQUER, new Logado(), "/api/v1/usuario-atual", "/api/v1/usuario-atual/**"),
            // Termos enviados para a própria pessoa assinar: quem recebe um equipamento pode não ter perfil no GRP
            regra(QUALQUER, new Logado(), "/api/v1/meus-termos", "/api/v1/meus-termos/**"),
            // Perfis de acesso e usuários
            regra(QUALQUER, modulo(PERFIS), "/api/v1/perfis/**", "/api/v1/usuarios/**", "/api/v1/acesso/**"),
            // Painel de Auditoria Unificada: só consulta (a trilha nunca é alterada pela API)
            regra(GET, fixo(CONSULTA, AUDITORIA), "/api/v1/auditoria/**"),
            // Listas para escolher nas telas: todos consultam; incluir/alterar é do módulo Tabelas
            regra(GET, new Catalogo(), "/api/v1/unidades-gestoras", "/api/v1/naturezas-receita", "/api/v1/fontes-recurso",
                    "/api/v1/classificacoes-despesa/**", "/api/v1/apoio-contratos/**", "/api/v1/unidades"),
            // Preenchimento por CNPJ e CEP: dados públicos, usados nos formulários de vários módulos
            regra(GET, new Catalogo(), "/api/v1/consultas/**"),
            // Leitura do XML da nota: nada fica gravado
            regra(POST, fixo(EDICAO, CONTRATOS, DESPESAS), "/api/v1/notas-fiscais/leitura"),
            // Tabelas do módulo de Imóveis (características, tipos de imóvel...): quem usa Imóveis consulta
            regra(QUALQUER, modulo(List.of(TABELAS), List.of(IMOVEIS)), "/api/v1/apoio-imoveis/**"),
            // Regras e listas do sistema, calendário e retenções: todos consultam; mudar é só do Administrador (nem o acesso completo a Tabelas basta)
            regra(GET, new Catalogo(), "/api/v1/regras-sistema", "/api/v1/dias-nao-uteis", "/api/v1/tributos-retencao",
                    "/api/v1/listas-sistema", "/api/v1/tipos-equipamento"),
            regra(QUALQUER, new Administrador(), "/api/v1/regras-sistema/**", "/api/v1/dias-nao-uteis/**",
                    "/api/v1/tributos-retencao/**", "/api/v1/listas-sistema/**", "/api/v1/tipos-equipamento/**"),
            // Cópia de segurança: contém todos os dados do GRP
            regra(QUALQUER, new Administrador(), "/api/v1/copias-seguranca/**"),
            regra(QUALQUER, modulo(TABELAS), "/api/v1/tabelas/**", "/api/v1/naturezas-receita/**", "/api/v1/fontes-recurso/**",
                    "/api/v1/classificacoes-despesa/**", "/api/v1/apoio-contratos/**"),

            // Receita
            regra(GET, fixo(CONSULTA, RECEITA_EXCLUSAO), "/api/v1/arrecadacoes/exclusoes"),
            regra(POST, fixo(COMPLETO, RECEITA_EXCLUSAO), "/api/v1/arrecadacoes/*/exclusao"),
            regra(GET, fixo(CONSULTA, RECEITA, RECEITA_FECHAMENTO, ORCAMENTO), "/api/v1/meses-receita/**"),
            regra(PUT, fixo(EDICAO, RECEITA_FECHAMENTO), "/api/v1/meses-receita/**"),
            regra(POST, fixo(COMPLETO, RECEITA), "/api/v1/previsoes-receita", "/api/v1/previsoes-receita/**"),
            regra(QUALQUER, modulo(RECEITA, ORCAMENTO), "/api/v1/arrecadacoes/**", "/api/v1/meses-receita/**",
                    "/api/v1/previsoes-receita/**"),

            // Orçamento
            regra(POST, fixo(EDICAO, ORCAMENTO_PUBLICACAO), "/api/v1/loas/*/publicacao",
                    "/api/v1/alteracoes-orcamentarias/*/efetivacao", "/api/v1/alteracoes-orcamentarias/*/reabertura"),
            regra(GET, modulo(ORCAMENTO), "/api/v1/importacao-propostas/modelo-planilha"),
            regra(QUALQUER, modulo(ORCAMENTO_IMPORTACAO), "/api/v1/importacao-loa/**", "/api/v1/importacao-propostas/**"),
            regra(QUALQUER, modulo(List.of(ORCAMENTO), USAM_ORCAMENTO), "/api/v1/loas/**", "/api/v1/dotacoes/**",
                    "/api/v1/alteracoes-orcamentarias/**", "/api/v1/propostas-orcamentarias/**",
                    "/api/v1/arquivos-loa/**", "/api/v1/arquivos-propostas/**"),

            // Plano de Contratações Anual: demandas (também pela tarefa), análise, aprovação e publicação no PNCP;
            // reabrir o PCA já publicado só com a tarefa própria (Administrador e Master)
            regra(POST, fixo(EDICAO, PCA_REABERTURA), "/api/v1/pca/planos/*/reabertura-publicado"),
            regra(POST, fixo(EDICAO, PCA_APROVACAO), "/api/v1/pca/demandas/*/analise", "/api/v1/pca/planos/*/aprovacao",
                    "/api/v1/pca/planos/*/reabertura", "/api/v1/pca/planos/*/pncp", "/api/v1/pca/catalogo",
                    "/api/v1/pca/catalogo/pdm",
                    "/api/v1/pca/planos/*/pncp/envios/*/conferencia"),
            regra(QUALQUER, modulo(List.of(PCA, PCA_DEMANDAS), List.of()), "/api/v1/pca/demandas", "/api/v1/pca/demandas/**",
                    "/api/v1/pca/catalogo", "/api/v1/pca/catalogo/**"),
            regra(QUALQUER, modulo(List.of(PCA), List.of(LICITACOES)), "/api/v1/pca/**"),

            // Licitações: processos e envio das contratações ao PNCP. O cadastro da UG no PNCP serve aos dois módulos.
            regra(GET, modulo(List.of(LICITACOES, LICITACOES_PNCP), List.of(PCA)), "/api/v1/licitacoes/pncp/**",
                    "/api/v1/licitacoes/processos/*/pncp/**", "/api/v1/licitacoes/dominios"),
            regra(PUT, fixo(EDICAO, LICITACOES_PNCP, PCA_APROVACAO), "/api/v1/licitacoes/pncp/unidades/*"),
            regra(QUALQUER, fixo(EDICAO, LICITACOES_PNCP), "/api/v1/licitacoes/pncp/**", "/api/v1/licitacoes/processos/*/pncp/**"),
            regra(QUALQUER, modulo(List.of(LICITACOES), List.of(CONTRATOS, ATAS)), "/api/v1/licitacoes/**"),

            // Contratos, Atas e Despesa sem contrato (anexos e execução financeira são dos três)
            regra(POST, fixo(COMPLETO, CONTRATOS, ATAS, DESPESAS), "/api/v1/anexos/*/desativacao"),
            regra(QUALQUER, modulo(CONTRATOS, ATAS, DESPESAS), "/api/v1/anexos/**"),
            regra(QUALQUER, modulo(CONTRATOS, DESPESAS), "/api/v1/empenhos/**", "/api/v1/notas-lancamento/**",
                    "/api/v1/programacoes-desembolso/**", "/api/v1/pagamentos/**"),
            regra(QUALQUER, modulo(List.of(CONTRATOS, ATAS, DESPESAS), List.of(OBRAS, FROTA, LICITACOES, PORTAL_ACESSOS)), "/api/v1/fornecedores/**"),
            // Fiscalização: reabrir fatura já atestada exige acesso completo
            regra(POST, fixo(COMPLETO, CONTRATOS), "/api/v1/atestes/*/reabertura"),
            regra(QUALQUER, modulo(CONTRATOS), "/api/v1/ocorrencias/**", "/api/v1/indicadores-imr/**",
                    "/api/v1/atestes/**", "/api/v1/processos-sancionatorios/**"),
            regra(QUALQUER, modulo(List.of(CONTRATOS), USAM_CONTRATOS), "/api/v1/contratos/**", "/api/v1/aditivos/**",
                    "/api/v1/responsaveis/**"),
            regra(QUALQUER, modulo(ATAS, CONTRATOS), "/api/v1/atas/**", "/api/v1/itens-ata/**", "/api/v1/pedidos-ata/**"),
            regra(POST, fixo(COMPLETO, DESPESAS), "/api/v1/despesas-sem-contrato/*/atestes/*/reabertura"),
            regra(QUALQUER, modulo(DESPESAS), "/api/v1/despesas-sem-contrato/**"),

            // Obras: receber, aprovar medição e reabrir medição aprovada são exceções
            regra(PUT, fixo(COMPLETO, OBRAS), "/api/v1/obras/*/recebimento/*"),
            regra(POST, fixo(EDICAO, OBRAS_REABERTURA), "/api/v1/obras/*/medicoes/*/reabertura"),
            regra(POST, fixo(COMPLETO, OBRAS), "/api/v1/obras/*/medicoes/*/aprovacao"),
            regra(QUALQUER, modulo(OBRAS, FROTA), "/api/v1/obras/**"),

            // Frota: cadastros do DIM (unidades, empresas, veículos) e devolver atestado exigem acesso completo
            regra(POST_PUT, fixo(COMPLETO, FROTA), "/api/v1/frota/unidades/**", "/api/v1/frota/empresas/**",
                    "/api/v1/frota/veiculos/**", "/api/v1/frota/atestados/*/devolucao"),
            regra(QUALQUER, modulo(FROTA), "/api/v1/frota/**"),

            // Imóveis (contratos e obras são lidos pelo próprio módulo)
            regra(QUALQUER, modulo(IMOVEIS), "/api/v1/imoveis/**"),

            // Unidades da Defensoria: a lista é de todos (acima); registrar mudança e encerrar são edição, como alterar
            regra(QUALQUER, modulo(UNIDADES), "/api/v1/unidades/**"),

            // Portal do fornecedor, lado da Defensoria. O que o fornecedor usa (/api/v1/portal/**) tem login e filtro
            // próprios, em portal/api/SegurancaPortal, e nunca chega aqui.
            regra(QUALQUER, modulo(PORTAL), "/api/v1/envios-fornecedores/**"),
            regra(QUALQUER, modulo(PORTAL_DOCUMENTOS), "/api/v1/documentos-contratos/**"),
            regra(QUALQUER, modulo(PORTAL_ACESSOS), "/api/v1/acessos-fornecedores/**"),

            // Controle Interno: apontamentos do TCE-SP, pedidos e prestação de contas anual
            regra(QUALQUER, modulo(CONTROLE_INTERNO), "/api/v1/controle-interno/**"),

            // Licenças de software e equipamentos. Os nomes dos usuários só servem para quem envia termos.
            regra(GET, fixo(EDICAO, EQUIPAMENTOS), "/api/v1/equipamentos/destinatarios"),
            regra(QUALQUER, modulo(EQUIPAMENTOS), "/api/v1/equipamentos/**"));

    private final ServicoAcesso servico;

    RegrasDeAcesso(ServicoAcesso servico) {
        this.servico = servico;
    }

    @Override
    public AuthorizationResult authorize(Supplier<? extends Authentication> autenticacao,
            RequestAuthorizationContext contexto) {
        HttpServletRequest requisicao = contexto.getRequest();
        String uri = requisicao.getRequestURI().substring(requisicao.getContextPath().length());
        if (!uri.startsWith("/api/")) {
            return new AuthorizationDecision(false);
        }
        AcessoUsuario acesso = servico.acessoDe(autenticacao.get(), requisicao);
        return new AuthorizationDecision(permite(acesso, HttpMethod.valueOf(requisicao.getMethod()), uri));
    }

    static boolean permite(AcessoUsuario acesso, HttpMethod metodo, String uri) {
        PathContainer caminho = PathContainer.parsePath(uri);
        for (Regra r : REGRAS) {
            if (r.casa(metodo, caminho)) {
                return r.requisito().atendido(acesso, metodo);
            }
        }
        // Endereço sem regra: só quem tem acesso completo a tudo (Administrador)
        return acesso.administrador();
    }

    static Nivel nivelDaOperacao(HttpMethod metodo) {
        if (HttpMethod.GET.equals(metodo) || HttpMethod.HEAD.equals(metodo) || HttpMethod.OPTIONS.equals(metodo)) {
            return CONSULTA;
        }
        return HttpMethod.DELETE.equals(metodo) ? COMPLETO : EDICAO;
    }

    private static Regra regra(Set<HttpMethod> metodos, Requisito requisito, String... padroes) {
        return new Regra(metodos, Arrays.stream(padroes).map(PathPatternParser.defaultInstance::parse).toList(), requisito);
    }

    private static Requisito fixo(Nivel nivel, Area... areas) {
        return new Fixo(nivel, List.of(areas));
    }

    /** Regra geral do módulo; os demais módulos passados só consultam. */
    private static Requisito modulo(Area area, Area... leitores) {
        return new PelaOperacao(List.of(area), List.of(leitores));
    }

    private static Requisito modulo(List<Area> areas, List<Area> leitores) {
        return new PelaOperacao(areas, leitores);
    }
}

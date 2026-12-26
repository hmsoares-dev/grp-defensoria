package br.gov.sp.defensoria.grp.orcamento.aplicacao;

import br.gov.sp.defensoria.grp.comum.ArquivoRecebido;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.UnidadeGestoraRepository;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.ImportacaoLoaService.ClassificacaoConfirmada;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.ImportacaoLoaService.ClassificacaoLida;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.ImportacaoLoaService.FonteConfirmada;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.ImportacaoLoaService.FonteLida;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.PropostaOrcamentariaService.Chave;
import br.gov.sp.defensoria.grp.orcamento.dominio.ArquivoProposta;
import br.gov.sp.defensoria.grp.orcamento.dominio.EtapaProposta;
import br.gov.sp.defensoria.grp.orcamento.dominio.PropostaOrcamentaria;
import br.gov.sp.defensoria.grp.orcamento.dominio.TipoClassificacaoDespesa;
import br.gov.sp.defensoria.grp.orcamento.infra.ArquivoPropostaRepository;
import br.gov.sp.defensoria.grp.orcamento.infra.PropostaOrcamentariaRepository;
import br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento;
import br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento.Fonte;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Arquivos da POS e da PLOA e importação dos valores: lê o PDF (mesmo leiaute do orçamento do Estado) ou,
 * na POS, a planilha Excel; mostra a prévia para conferir e corrigir; só então grava os valores da etapa.
 */
@Service
@Transactional
public class ImportacaoPropostaService {

    private final ArquivoPropostaRepository arquivos;
    private final PropostaOrcamentariaService propostas;
    private final PropostaOrcamentariaRepository repositorioPropostas;
    private final UnidadeGestoraRepository unidades;
    private final ReceitaParaOrcamento receita;
    private final ConfirmacaoImportacao confirmacao;
    private final RegrasDoSistema regras;

    public ImportacaoPropostaService(ArquivoPropostaRepository arquivos, PropostaOrcamentariaService propostas,
                                     PropostaOrcamentariaRepository repositorioPropostas,
                                     UnidadeGestoraRepository unidades, ReceitaParaOrcamento receita,
                                     ConfirmacaoImportacao confirmacao, RegrasDoSistema regras) {
        this.regras = regras;
        this.arquivos = arquivos;
        this.propostas = propostas;
        this.repositorioPropostas = repositorioPropostas;
        this.unidades = unidades;
        this.receita = receita;
        this.confirmacao = confirmacao;
    }

    // ---------- Arquivos ----------

    @Transactional(readOnly = true)
    public List<ArquivoProposta> arquivos(int exercicio, EtapaProposta etapa) {
        return arquivos.findAllByExercicioAndEtapaOrderByCriadoEmDesc((short) exercicio, etapa);
    }

    public ArquivoProposta guardarArquivo(int exercicio, EtapaProposta etapa, String titulo, String nome,
                                          byte[] conteudo) {
        regras.conferirTamanho(RegraSistema.ARQUIVO_ORCAMENTO, conteudo);
        ArquivoRecebido a = ArquivoRecebido.conferir(nome, conteudo);
        return arquivos.save(new ArquivoProposta(exercicio, etapa, titulo, a.nome(), a.tipoConteudo(), a.conteudo()));
    }

    @Transactional(readOnly = true)
    public ArquivoProposta arquivo(Long id) {
        return arquivos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Arquivo não encontrado."));
    }

    public void excluirArquivo(Long id) {
        arquivos.delete(arquivo(id));
    }

    // ---------- Leitura (prévia) ----------

    public enum Origem { PDF, PLANILHA }

    /** unidadeGestoraId nulo: a linha usa a UG escolhida na conferência. */
    public record LinhaLida(Integer linhaPlanilha, String ugCodigo, Long unidadeGestoraId, String funcao,
                            String subfuncao, String programa, String acao, String natureza, String fonteCodigo,
                            BigDecimal valor) {
    }

    public record Previa(EtapaProposta etapa, Origem origem, Integer exercicio, String unidadeCodigo,
                         String unidadeNome, BigDecimal totalUnidade, BigDecimal totalLido,
                         Long unidadeGestoraSugeridaId, List<ClassificacaoLida> classificacoes, List<FonteLida> fontes,
                         List<LinhaLida> linhas, List<String> avisos) {
    }

    @Transactional(readOnly = true)
    public Previa ler(EtapaProposta etapa, byte[] conteudo, String nomeArquivo, String unidadeOrcamentaria) {
        regras.conferirTamanho(RegraSistema.ARQUIVO_ORCAMENTO, conteudo);
        if (conteudo == null || conteudo.length == 0) {
            throw new RegraNegocioException("Escolha o arquivo.");
        }
        boolean pdf = conteudo.length > 4 && conteudo[0] == '%' && conteudo[1] == 'P' && conteudo[2] == 'D'
                && conteudo[3] == 'F';
        if (pdf) return lerPdf(etapa, conteudo, unidadeOrcamentaria);
        if (etapa == EtapaProposta.PLOA) {
            throw new RegraNegocioException("Para a PLOA, envie o arquivo PDF.");
        }
        return lerPlanilha(conteudo);
    }

    private Previa lerPdf(EtapaProposta etapa, byte[] pdf, String unidadeOrcamentaria) {
        String uo = unidadeOrcamentaria == null || unidadeOrcamentaria.isBlank() ? "42001" : unidadeOrcamentaria.trim();
        if (!uo.matches("\\d{5}")) {
            throw new RegraNegocioException("Código da unidade orçamentária inválido. Use 5 números (ex.: 42001).");
        }
        LeitorLoaPdf.Resultado r;
        try {
            r = LeitorLoaPdf.ler(pdf, uo);
        } catch (RegraNegocioException e) {
            throw new RegraNegocioException("Não achei neste PDF a programação da unidade orçamentária " + uo
                    + " (quadro \"Programação da Unidade Orçamentária\", como na LOA)."
                    + (etapa == EtapaProposta.POS ? " Use a planilha Excel ou cadastre pela tela." : ""));
        }
        List<ClassificacaoLida> lidas = new ArrayList<>();
        confirmacao.adicionarLidas(lidas, TipoClassificacaoDespesa.FUNCAO,
                codigos(r.linhas(), LeitorLoaPdf.Linha::funcao, r.funcoes()));
        confirmacao.adicionarLidas(lidas, TipoClassificacaoDespesa.SUBFUNCAO,
                codigos(r.linhas(), LeitorLoaPdf.Linha::subfuncao, r.subfuncoes()));
        confirmacao.adicionarLidas(lidas, TipoClassificacaoDespesa.PROGRAMA,
                codigos(r.linhas(), LeitorLoaPdf.Linha::programa, r.programas()));
        confirmacao.adicionarLidas(lidas, TipoClassificacaoDespesa.ACAO,
                codigos(r.linhas(), LeitorLoaPdf.Linha::acao, r.acoes()));
        Map<String, String> naturezas = new LinkedHashMap<>();
        r.linhas().forEach(l -> naturezas.putIfAbsent(l.grupo().natureza, ImportacaoLoaService.descricaoGrupo(l.grupo())));
        confirmacao.adicionarLidas(lidas, TipoClassificacaoDespesa.NATUREZA, naturezas);

        List<Fonte> todas = receita.todasFontes();
        Map<String, FonteLida> fontes = new LinkedHashMap<>();
        r.linhas().forEach(l -> fontes.computeIfAbsent(l.fonteCodigo(),
                c -> new FonteLida(c, l.fonteDescricao(), ImportacaoLoaService.sugerirFonte(c, todas))));
        List<LinhaLida> linhas = r.linhas().stream()
                .map(l -> new LinhaLida(null, null, null, l.funcao(), l.subfuncao(), l.programa(), l.acao(),
                        l.grupo().natureza, l.fonteCodigo(), l.valor()))
                .toList();
        return new Previa(etapa, Origem.PDF, r.exercicio(), r.unidadeCodigo(), r.unidadeNome(), r.totalUnidade(),
                total(linhas), ugPadrao(), lidas, List.copyOf(fontes.values()), linhas, r.avisos());
    }

    private Previa lerPlanilha(byte[] planilha) {
        LeitorPlanilhaProposta.Resultado r = LeitorPlanilhaProposta.ler(planilha);
        List<String> avisos = new ArrayList<>(r.avisos());
        Map<String, UnidadeGestora> ugs = unidades.findAllByOrderByCodigoAsc().stream()
                .collect(Collectors.toMap(UnidadeGestora::getCodigo, Function.identity()));
        Set<String> ugsDesconhecidas = new HashSet<>();
        List<LinhaLida> linhas = new ArrayList<>();
        for (var l : r.linhas()) {
            Long ugId = null;
            if (l.ugCodigo() != null) {
                UnidadeGestora ug = ugs.get(l.ugCodigo());
                if (ug != null && ug.disponivelEm(UnidadeGestora.UsoModulo.ORCAMENTO)) {
                    ugId = ug.getId();
                } else if (ugsDesconhecidas.add(l.ugCodigo())) {
                    avisos.add("UG " + l.ugCodigo() + " não está cadastrada (ou não está liberada para o Orçamento): "
                            + "as linhas dela vão para a UG escolhida abaixo.");
                }
            }
            linhas.add(new LinhaLida(l.numero(), l.ugCodigo(), ugId, l.funcao(), l.subfuncao(), l.programa(),
                    l.acao(), l.natureza(), l.fonteCodigo(), l.valor()));
        }
        List<ClassificacaoLida> lidas = new ArrayList<>();
        confirmacao.adicionarLidas(lidas, TipoClassificacaoDespesa.FUNCAO, codigos(linhas, LinhaLida::funcao, Map.of()));
        confirmacao.adicionarLidas(lidas, TipoClassificacaoDespesa.SUBFUNCAO,
                codigos(linhas, LinhaLida::subfuncao, Map.of()));
        confirmacao.adicionarLidas(lidas, TipoClassificacaoDespesa.PROGRAMA,
                codigos(linhas, LinhaLida::programa, r.programas()));
        confirmacao.adicionarLidas(lidas, TipoClassificacaoDespesa.ACAO, codigos(linhas, LinhaLida::acao, r.acoes()));
        confirmacao.adicionarLidas(lidas, TipoClassificacaoDespesa.NATUREZA,
                codigos(linhas, LinhaLida::natureza, r.naturezas()));

        List<Fonte> todas = receita.todasFontes();
        Map<String, FonteLida> fontes = new LinkedHashMap<>();
        linhas.forEach(l -> fontes.computeIfAbsent(l.fonteCodigo(), c -> new FonteLida(c,
                r.fontes().getOrDefault(c, ""), ImportacaoLoaService.sugerirFonte(c, todas))));
        return new Previa(EtapaProposta.POS, Origem.PLANILHA, null, null, null, null, total(linhas), ugPadrao(), lidas,
                List.copyOf(fontes.values()), linhas, avisos);
    }

    private static <T> Map<String, String> codigos(List<T> linhas, Function<T, String> campo,
                                                    Map<String, String> descricoes) {
        Map<String, String> m = new LinkedHashMap<>();
        linhas.forEach(l -> m.putIfAbsent(campo.apply(l), descricoes.getOrDefault(campo.apply(l), "")));
        return m;
    }

    private static BigDecimal total(List<LinhaLida> linhas) {
        return linhas.stream().map(LinhaLida::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Long ugPadrao() {
        return unidades.findAllByOrderByCodigoAsc().stream()
                .filter(u -> ImportacaoLoaService.UG_PADRAO.equals(u.getCodigo())
                        && u.disponivelEm(UnidadeGestora.UsoModulo.ORCAMENTO))
                .map(UnidadeGestora::getId).findFirst().orElse(null);
    }

    // ---------- Gravação ----------

    /** unidadeGestoraId nulo: usa a UG padrão da importação. */
    public record LinhaConfirmada(Long unidadeGestoraId, String funcao, String subfuncao, String programa,
                                  String acao, String natureza, String fonteCodigo, BigDecimal valor) {
    }

    /** substituir: apaga o valor desta etapa nas dotações do exercício que não vieram no arquivo. */
    public record Importacao(int exercicio, Long unidadeGestoraId, boolean substituir,
                             List<ClassificacaoConfirmada> classificacoes, List<FonteConfirmada> fontes,
                             List<LinhaConfirmada> linhas) {
    }

    public record Resultado(int exercicio, EtapaProposta etapa, int dotacoesGravadas, int valoresApagados,
                            int classificacoesCriadas, int classificacoesAtualizadas, int fontesCriadas,
                            BigDecimal total) {
    }

    public Resultado gravar(EtapaProposta etapa, Importacao imp) {
        if (imp.exercicio() < 2000 || imp.exercicio() > 2100) {
            throw new RegraNegocioException("Informe o exercício.");
        }
        if (imp.linhas() == null || imp.linhas().isEmpty()) {
            throw new RegraNegocioException("Não há dotações para gravar.");
        }
        var cls = confirmacao.confirmarClassificacoes(imp.classificacoes());
        var fontes = confirmacao.confirmarFontes(imp.fontes());

        // soma linhas repetidas (o PDF e a planilha podem repetir a mesma dotação)
        Map<Chave, BigDecimal> somadas = new LinkedHashMap<>();
        for (LinhaConfirmada l : imp.linhas()) {
            String dotacao = l.funcao() + "." + l.subfuncao() + "." + l.programa() + "." + l.acao() + " " + l.natureza();
            if (l.valor() == null || l.valor().signum() < 0) {
                throw new RegraNegocioException("O valor da dotação " + dotacao + " não pode ser vazio nem negativo.");
            }
            Long ug = l.unidadeGestoraId() != null ? l.unidadeGestoraId() : imp.unidadeGestoraId();
            if (ug == null) {
                throw new RegraNegocioException("Escolha a Unidade Gestora da dotação " + dotacao + ".");
            }
            Long fonteId = fontes.porCodigo().get(l.fonteCodigo());
            if (fonteId == null) {
                throw new RegraNegocioException("Escolha a fonte do GRP para a fonte " + l.fonteCodigo() + ".");
            }
            Chave chave = new Chave(ug,
                    cls.item(TipoClassificacaoDespesa.FUNCAO, l.funcao()).getId(),
                    cls.item(TipoClassificacaoDespesa.SUBFUNCAO, l.subfuncao()).getId(),
                    cls.item(TipoClassificacaoDespesa.PROGRAMA, l.programa()).getId(),
                    cls.item(TipoClassificacaoDespesa.ACAO, l.acao()).getId(),
                    cls.item(TipoClassificacaoDespesa.NATUREZA, l.natureza()).getId(),
                    fonteId);
            somadas.merge(chave, l.valor(), BigDecimal::add);
        }
        somadas.forEach((chave, valor) -> propostas.salvarEtapa(imp.exercicio(), chave, etapa, valor));

        int apagados = 0;
        if (imp.substituir()) {
            for (PropostaOrcamentaria p : repositorioPropostas.findAllByExercicio((short) imp.exercicio())) {
                BigDecimal atual = etapa == EtapaProposta.POS ? p.getValorPos() : p.getValorPloa();
                Chave chave = Chave.de(p);
                if (atual != null && !somadas.containsKey(chave)) {
                    propostas.salvarEtapa(imp.exercicio(), chave, etapa, null);
                    apagados++;
                }
            }
        }
        return new Resultado(imp.exercicio(), etapa, somadas.size(), apagados, cls.criadas(), cls.atualizadas(),
                fontes.criadas(), somadas.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add));
    }
}

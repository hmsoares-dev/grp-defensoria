package br.gov.sp.defensoria.grp.orcamento.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.UnidadeGestoraRepository;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.LeitorLoaPdf.GrupoDespesa;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.LeitorLoaPdf.Linha;
import br.gov.sp.defensoria.grp.orcamento.dominio.ArquivoLoa;
import br.gov.sp.defensoria.grp.orcamento.dominio.ClassificacaoDespesa;
import br.gov.sp.defensoria.grp.orcamento.dominio.DotacaoInicial;
import br.gov.sp.defensoria.grp.orcamento.dominio.Loa;
import br.gov.sp.defensoria.grp.orcamento.dominio.TipoClassificacaoDespesa;
import br.gov.sp.defensoria.grp.orcamento.infra.ArquivoLoaRepository;
import br.gov.sp.defensoria.grp.orcamento.infra.ClassificacaoDespesaRepository;
import br.gov.sp.defensoria.grp.orcamento.infra.DotacaoInicialRepository;
import br.gov.sp.defensoria.grp.orcamento.infra.LoaRepository;
import br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento;
import br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento.Fonte;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Arquivos guardados com a LOA e importação da despesa fixada a partir do PDF da lei:
 * primeiro o sistema lê e mostra uma prévia (nada é gravado), a pessoa corrige valores e descrições,
 * e só então grava na LOA do exercício.
 */
@Service
@Transactional
public class ImportacaoLoaService {

    /** UG sugerida para receber a despesa da unidade orçamentária (Defensoria Geral). */
    static final String UG_PADRAO = "420101";

    private final LoaRepository loas;
    private final ArquivoLoaRepository arquivos;
    private final ClassificacaoDespesaRepository classificacoes;
    private final DotacaoInicialRepository dotacoes;
    private final UnidadeGestoraRepository unidades;
    private final ReceitaParaOrcamento receita;

    public ImportacaoLoaService(LoaRepository loas, ArquivoLoaRepository arquivos,
                                ClassificacaoDespesaRepository classificacoes, DotacaoInicialRepository dotacoes,
                                UnidadeGestoraRepository unidades, ReceitaParaOrcamento receita) {
        this.loas = loas;
        this.arquivos = arquivos;
        this.classificacoes = classificacoes;
        this.dotacoes = dotacoes;
        this.unidades = unidades;
        this.receita = receita;
    }

    // ---------- Arquivos da LOA ----------

    @Transactional(readOnly = true)
    public List<ArquivoLoa> arquivos(int exercicio) {
        return arquivos.findAllByLoaIdOrderByCriadoEmDesc(loa(exercicio).getId());
    }

    public ArquivoLoa guardarArquivo(int exercicio, String titulo, String nome, String tipo, byte[] conteudo) {
        return arquivos.save(new ArquivoLoa(loa(exercicio), titulo, nome, tipo, conteudo));
    }

    @Transactional(readOnly = true)
    public ArquivoLoa arquivo(Long id) {
        return arquivos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Arquivo não encontrado."));
    }

    /** Exclui o arquivo. Depois de publicada a LOA, os arquivos ficam guardados para sempre. */
    public void excluirArquivo(Long id) {
        ArquivoLoa a = arquivo(id);
        a.getLoa().exigirEmElaboracao();
        arquivos.delete(a);
    }

    private Loa loa(int exercicio) {
        return loas.findByExercicio((short) exercicio)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Não há LOA cadastrada para " + exercicio + "."));
    }

    // ---------- Leitura (prévia) ----------

    public record ClassificacaoLida(TipoClassificacaoDespesa tipo, String codigo, String descricaoLei,
                                    boolean existente, String descricaoAtual) {
    }

    public record FonteLida(String codigoLoa, String descricaoLoa, Long fonteSugeridaId) {
    }

    public record LinhaLida(String funcao, String subfuncao, String programa, String acao, String natureza,
                            String grupo, String fonteCodigoLoa, BigDecimal valor) {
    }

    public record LoaExistente(String situacao, long quantidadeDotacoes) {
    }

    public record Previa(Integer exercicio, String numeroLei, LocalDate dataLei, String unidadeCodigo,
                         String unidadeNome, BigDecimal totalUnidade, BigDecimal totalLido, Long unidadeGestoraSugeridaId,
                         LoaExistente loaExistente, List<ClassificacaoLida> classificacoes, List<FonteLida> fontes,
                         List<LinhaLida> linhas, List<String> avisos) {
    }

    @Transactional(readOnly = true)
    public Previa ler(byte[] pdf, String unidadeOrcamentaria) {
        String uo = unidadeOrcamentaria == null || unidadeOrcamentaria.isBlank() ? "42001" : unidadeOrcamentaria.trim();
        if (!uo.matches("\\d{5}")) {
            throw new RegraNegocioException("Código da unidade orçamentária inválido. Use 5 números (ex.: 42001).");
        }
        LeitorLoaPdf.Resultado r = LeitorLoaPdf.ler(pdf, uo);

        var lidas = new ArrayList<ClassificacaoLida>();
        Map<String, String> funcoes = codigosDe(r.linhas(), Linha::funcao, r.funcoes());
        Map<String, String> subfuncoes = codigosDe(r.linhas(), Linha::subfuncao, r.subfuncoes());
        Map<String, String> programas = codigosDe(r.linhas(), Linha::programa, r.programas());
        Map<String, String> acoes = codigosDe(r.linhas(), Linha::acao, r.acoes());
        Map<String, String> naturezas = new LinkedHashMap<>();
        r.linhas().forEach(l -> naturezas.putIfAbsent(l.grupo().natureza, descricaoGrupo(l.grupo())));
        adicionar(lidas, TipoClassificacaoDespesa.FUNCAO, funcoes);
        adicionar(lidas, TipoClassificacaoDespesa.SUBFUNCAO, subfuncoes);
        adicionar(lidas, TipoClassificacaoDespesa.PROGRAMA, programas);
        adicionar(lidas, TipoClassificacaoDespesa.ACAO, acoes);
        adicionar(lidas, TipoClassificacaoDespesa.NATUREZA, naturezas);

        List<Fonte> todas = receita.todasFontes();
        Map<String, FonteLida> fontes = new LinkedHashMap<>();
        for (Linha l : r.linhas()) {
            fontes.computeIfAbsent(l.fonteCodigo(), c -> new FonteLida(c, l.fonteDescricao(), sugerirFonte(c, todas)));
        }

        List<LinhaLida> linhas = r.linhas().stream()
                .map(l -> new LinhaLida(l.funcao(), l.subfuncao(), l.programa(), l.acao(), l.grupo().natureza,
                        descricaoGrupo(l.grupo()), l.fonteCodigo(), l.valor()))
                .toList();
        BigDecimal total = linhas.stream().map(LinhaLida::valor).reduce(BigDecimal.ZERO, BigDecimal::add);

        LoaExistente existente = r.exercicio() == null ? null : loas.findByExercicio(r.exercicio().shortValue())
                .map(l -> new LoaExistente(l.getSituacao().name(), dotacoes.countByLoaIdAndAlteracaoIsNull(l.getId())))
                .orElse(null);
        Long ugSugerida = unidades.findAllByOrderByCodigoAsc().stream()
                .filter(u -> UG_PADRAO.equals(u.getCodigo()) && u.disponivelEm(UnidadeGestora.UsoModulo.ORCAMENTO))
                .map(UnidadeGestora::getId).findFirst().orElse(null);

        return new Previa(r.exercicio(), r.numeroLei(), r.dataLei(), r.unidadeCodigo(), r.unidadeNome(),
                r.totalUnidade(), total, ugSugerida, existente, lidas, List.copyOf(fontes.values()), linhas, r.avisos());
    }

    private static Map<String, String> codigosDe(List<Linha> linhas, Function<Linha, String> campo,
                                                 Map<String, String> descricoes) {
        Map<String, String> m = new LinkedHashMap<>();
        linhas.forEach(l -> m.putIfAbsent(campo.apply(l), descricoes.getOrDefault(campo.apply(l), "")));
        return m;
    }

    private void adicionar(List<ClassificacaoLida> lidas, TipoClassificacaoDespesa tipo, Map<String, String> itens) {
        itens.forEach((codigo, descricao) -> {
            var atual = classificacoes.findByTipoAndCodigo(tipo, codigo);
            lidas.add(new ClassificacaoLida(tipo, codigo, descricao, atual.isPresent(),
                    atual.map(ClassificacaoDespesa::getDescricao).orElse(null)));
        });
    }

    private static String descricaoGrupo(GrupoDespesa g) {
        return switch (g) {
            case PESSOAL -> "PESSOAL E ENCARGOS SOCIAIS";
            case JUROS -> "JUROS E ENCARGOS DA DÍVIDA";
            case OUTRAS_CORRENTES -> "OUTRAS DESPESAS CORRENTES";
            case INVESTIMENTOS -> "INVESTIMENTOS";
            case INVERSOES -> "INVERSÕES FINANCEIRAS";
            case AMORTIZACAO -> "AMORTIZAÇÃO DA DÍVIDA";
            case RESERVA -> "RESERVA DE CONTINGÊNCIA";
        };
    }

    /**
     * A LOA usa o código novo da fonte (ex.: 1.760.20); o GRP tem o código do sistema atual (ex.: 176.020.002).
     * Os números iniciais batem, então a fonte é sugerida quando só uma do GRP começa com eles.
     */
    static Long sugerirFonte(String codigoLoa, List<Fonte> todas) {
        String digitos = codigoLoa.replaceAll("\\D", "");
        List<Fonte> iguais = todas.stream().filter(f -> f.codigo().equals(codigoLoa)).toList();
        if (iguais.size() == 1) return iguais.getFirst().id();
        List<Fonte> candidatas = todas.stream().filter(f -> f.codigo().replaceAll("\\D", "").startsWith(digitos)).toList();
        return candidatas.size() == 1 ? candidatas.getFirst().id() : null;
    }

    // ---------- Gravação ----------

    public record ClassificacaoConfirmada(TipoClassificacaoDespesa tipo, String codigo, String descricao) {
    }

    /** fonteId nulo: cria uma fonte nova com o código da LOA e a descrição informada. */
    public record FonteConfirmada(String codigoLoa, Long fonteId, String descricao) {
    }

    public record LinhaConfirmada(String funcao, String subfuncao, String programa, String acao, String natureza,
                                  String fonteCodigoLoa, BigDecimal valor) {
    }

    public record Importacao(int exercicio, String numeroLei, LocalDate dataLei, Long unidadeGestoraId,
                             List<ClassificacaoConfirmada> classificacoes, List<FonteConfirmada> fontes,
                             List<LinhaConfirmada> linhas) {
    }

    public record ResultadoImportacao(int exercicio, boolean loaCriada, int dotacoesCriadas, int dotacoesAtualizadas,
                                      int classificacoesCriadas, int classificacoesAtualizadas, int fontesCriadas,
                                      BigDecimal total) {
    }

    public ResultadoImportacao gravar(Importacao imp) {
        if (imp.linhas() == null || imp.linhas().isEmpty()) {
            throw new RegraNegocioException("Não há dotações para gravar.");
        }
        UnidadeGestora ug = unidades.findById(imp.unidadeGestoraId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade Gestora não encontrada."));
        if (!ug.disponivelEm(UnidadeGestora.UsoModulo.ORCAMENTO)) {
            throw new RegraNegocioException("Unidade Gestora inativa ou não liberada para o módulo Orçamento.");
        }

        // LOA do exercício: usa a que existe (em elaboração) ou cria
        Loa loa = loas.findByExercicio((short) imp.exercicio()).orElse(null);
        boolean loaCriada = loa == null;
        if (loaCriada) {
            loa = loas.save(new Loa(imp.exercicio(), imp.numeroLei(), imp.dataLei(), null, null));
        } else {
            loa.exigirEmElaboracao();
            loa.alterarDados(vazio(imp.numeroLei()) ? loa.getNumeroLei() : imp.numeroLei(),
                    imp.dataLei() == null ? loa.getDataLei() : imp.dataLei(), loa.getDataPublicacao(), loa.getObservacao());
        }

        // Classificações: cria as que faltam e corrige descrições
        int criadas = 0;
        int atualizadas = 0;
        Map<String, ClassificacaoDespesa> porChave = new HashMap<>();
        for (ClassificacaoConfirmada c : imp.classificacoes()) {
            String codigo = c.codigo().trim();
            if (!c.tipo().codigoValido(codigo)) {
                throw new RegraNegocioException("Código de " + c.tipo().nome() + " inválido: " + codigo + ".");
            }
            if (vazio(c.descricao())) {
                throw new RegraNegocioException("Informe a descrição de " + c.tipo().nome() + " " + codigo + ".");
            }
            var existente = classificacoes.findByTipoAndCodigo(c.tipo(), codigo);
            ClassificacaoDespesa item;
            if (existente.isPresent()) {
                item = existente.get();
                if (!item.getDescricao().equals(c.descricao().trim())) {
                    item.alterarDescricao(c.descricao());
                    atualizadas++;
                }
            } else {
                item = classificacoes.save(new ClassificacaoDespesa(c.tipo(), codigo, c.descricao().trim()));
                criadas++;
            }
            porChave.put(c.tipo() + ":" + codigo, item);
        }

        // Fontes: a escolhida, ou cria com o código da LOA
        int fontesCriadas = 0;
        Map<String, Long> fontes = new HashMap<>();
        for (FonteConfirmada f : imp.fontes()) {
            if (f.fonteId() != null) {
                receita.fonte(f.fonteId())
                        .orElseThrow(() -> new RecursoNaoEncontradoException("Fonte de recurso não encontrada."));
                fontes.put(f.codigoLoa(), f.fonteId());
            } else {
                if (vazio(f.descricao())) {
                    throw new RegraNegocioException("Informe a descrição da fonte " + f.codigoLoa() + ".");
                }
                fontes.put(f.codigoLoa(), receita.criarFonte(f.codigoLoa(), f.descricao()).id());
                fontesCriadas++;
            }
        }

        // Dotações: soma linhas repetidas, atualiza a que já existe ou cria
        Map<List<Object>, BigDecimal> somadas = new LinkedHashMap<>();
        for (LinhaConfirmada l : imp.linhas()) {
            if (l.valor() == null || l.valor().signum() <= 0) {
                throw new RegraNegocioException("O valor da dotação " + l.funcao() + "." + l.subfuncao() + "."
                        + l.programa() + "." + l.acao() + " deve ser maior que zero.");
            }
            Long fonteId = fontes.get(l.fonteCodigoLoa());
            if (fonteId == null) {
                throw new RegraNegocioException("Escolha a fonte do GRP para a fonte " + l.fonteCodigoLoa() + " da LOA.");
            }
            List<Object> chave = List.of(
                    item(porChave, TipoClassificacaoDespesa.FUNCAO, l.funcao()),
                    item(porChave, TipoClassificacaoDespesa.SUBFUNCAO, l.subfuncao()),
                    item(porChave, TipoClassificacaoDespesa.PROGRAMA, l.programa()),
                    item(porChave, TipoClassificacaoDespesa.ACAO, l.acao()),
                    item(porChave, TipoClassificacaoDespesa.NATUREZA, l.natureza()),
                    fonteId);
            somadas.merge(chave, l.valor(), BigDecimal::add);
        }
        int dotCriadas = 0;
        int dotAtualizadas = 0;
        for (var e : somadas.entrySet()) {
            var k = e.getKey();
            var f = (ClassificacaoDespesa) k.get(0);
            var s = (ClassificacaoDespesa) k.get(1);
            var p = (ClassificacaoDespesa) k.get(2);
            var a = (ClassificacaoDespesa) k.get(3);
            var n = (ClassificacaoDespesa) k.get(4);
            Long fonteId = (Long) k.get(5);
            var existente = dotacoes
                    .findFirstByLoaIdAndUnidadeGestoraIdAndFuncaoIdAndSubfuncaoIdAndProgramaIdAndAcaoIdAndNaturezaIdAndFonteIdAndAlteracaoIsNull(
                            loa.getId(), ug.getId(), f.getId(), s.getId(), p.getId(), a.getId(), n.getId(), fonteId);
            if (existente.isPresent()) {
                if (existente.get().getValor().compareTo(e.getValue()) != 0) {
                    existente.get().alterarValor(e.getValue());
                    dotAtualizadas++;
                }
            } else {
                dotacoes.save(new DotacaoInicial(loa, ug, f, s, p, a, n, fonteId, e.getValue()));
                dotCriadas++;
            }
        }
        BigDecimal total = somadas.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ResultadoImportacao(imp.exercicio(), loaCriada, dotCriadas, dotAtualizadas, criadas, atualizadas,
                fontesCriadas, total);
    }

    private static ClassificacaoDespesa item(Map<String, ClassificacaoDespesa> porChave, TipoClassificacaoDespesa tipo,
                                             String codigo) {
        ClassificacaoDespesa c = porChave.get(tipo + ":" + codigo);
        if (c == null) {
            throw new RegraNegocioException("Falta confirmar " + tipo.nome() + " " + codigo + ".");
        }
        return c;
    }

    private static boolean vazio(String s) {
        return s == null || s.isBlank();
    }
}

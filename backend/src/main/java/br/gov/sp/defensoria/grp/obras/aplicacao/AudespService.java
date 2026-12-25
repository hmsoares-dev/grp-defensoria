package br.gov.sp.defensoria.grp.obras.aplicacao;

import br.gov.sp.defensoria.grp.comum.EdicaoSimultanea;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Aditivo;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Contrato;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Empenho;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Pessoa;
import br.gov.sp.defensoria.grp.obras.dominio.DocumentoAudesp;
import br.gov.sp.defensoria.grp.obras.dominio.DominiosAudesp;
import br.gov.sp.defensoria.grp.obras.dominio.EnderecoObra;
import br.gov.sp.defensoria.grp.obras.dominio.EnvioAudesp;
import br.gov.sp.defensoria.grp.obras.dominio.Obra;
import br.gov.sp.defensoria.grp.obras.dominio.SituacaoObra;
import br.gov.sp.defensoria.grp.obras.dominio.TermoAditivoAudesp;
import br.gov.sp.defensoria.grp.obras.infra.EnvioAudespRepository;
import br.gov.sp.defensoria.grp.obras.infra.SituacaoObraRepository;
import br.gov.sp.defensoria.grp.obras.infra.TermoAditivoAudespRepository;
import br.gov.sp.defensoria.grp.orcamento.OrcamentoParaContratos;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.util.Locale;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Arquivos da Nova Fase IV do Audesp (TCE-SP), em JSON, para cada obra: Ajuste (contrato), Dados Adicionais
 * de Obras, Atualização Semestral de Obras e Empenho de Contrato. Antes de gerar, confere o que falta
 * ("pendências") para o arquivo ser aceito pelo TCE-SP.
 *
 * <p>Ajuste e Empenho seguem os schemas JSON publicados pelo TCE-SP (ajuste-20261015, empenho-20261015).
 * Os dois documentos de obra seguem a planilha "Novo Modelo da Fase IV" 2026_v05: o TCE-SP ainda não publicou
 * o schema deles, então os nomes dos campos devem ser conferidos quando sair (só os métodos
 * {@link #dadosAdicionais} e {@link #semestral} mudam).
 */
@Service
@Transactional
public class AudespService {

    private static final LocalDate MINIMO_ASSINATURA = LocalDate.of(2025, 1, 1);
    private static final Set<Integer> FONTES_AJUSTE = Set.of(1, 2, 3, 4, 5, 6, 7, 8, 91, 92, 93, 94, 95, 96, 97, 98);
    private static final Pattern EMPENHO_SIAFEM = Pattern.compile("^\\d{4}NE(\\d{5})$");
    private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Estado de um documento da obra: o que falta para gerar e o último envio registrado. */
    public record SituacaoDocumento(DocumentoAudesp documento, String referencia, String titulo,
                                    List<String> pendencias, List<String> avisos, EnvioAudesp ultimoEnvio) {
    }

    /** Termo aditivo do contrato com os dados do Audesp guardados na obra (null se ainda não preenchidos). */
    public record Termo(Aditivo aditivo, int sequencia, TermoAditivoAudesp dados) {
    }

    /** Obra na atualização semestral: situação que vai no arquivo, pendências e se já foi enviada. */
    public record LinhaSemestral(ObrasService.ObraComContrato obra, SituacaoObra situacao, LocalDate dataSituacao,
                                 List<String> pendencias, EnvioAudesp envio) {
    }

    /** Arquivo para baixar. tipo: o "Content-Type" (JSON, .zip ou planilha do Excel). */
    public record Arquivo(String nome, byte[] conteudo, String tipo) {

        public static final String JSON = "application/json";
        public static final String ZIP = "application/zip";
        public static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    }

    private final SituacaoObraRepository situacoes;
    private final EnvioAudespRepository envios;
    private final ContratosParaObras contratos;
    private final OrcamentoParaContratos orcamento;
    private final ObrasService obrasService;
    private final JsonMapper json;
    private final PlanilhaService planilhas;
    private final TermoAditivoAudespRepository termos;
    private final RegrasDoSistema regras;

    AudespService(SituacaoObraRepository situacoes, EnvioAudespRepository envios,
                  ContratosParaObras contratos, OrcamentoParaContratos orcamento, ObrasService obrasService,
                  JsonMapper json, PlanilhaService planilhas, TermoAditivoAudespRepository termos,
                  RegrasDoSistema regras) {
        this.regras = regras;
        this.planilhas = planilhas;
        this.termos = termos;
        this.situacoes = situacoes;
        this.envios = envios;
        this.contratos = contratos;
        this.orcamento = orcamento;
        this.obrasService = obrasService;
        this.json = json;
    }

    private static String moeda(BigDecimal v) {
        return NumberFormat.getCurrencyInstance(Locale.of("pt", "BR")).format(v).replace('\u00a0', ' ');
    }

    // ---------- Semestres ----------

    /** Referência do semestre: "2026-06" (janeiro a junho) ou "2026-12" (julho a dezembro). */
    public static String referenciaSemestre(int ano, int mes) {
        if (mes != 6 && mes != 12) {
            throw new RegraNegocioException("O semestre é informado pelo mês 6 (1º semestre) ou 12 (2º semestre).");
        }
        if (ano < 2025 || ano > 2100) {
            throw new RegraNegocioException("Ano do semestre inválido.");
        }
        return "%d-%02d".formatted(ano, mes);
    }

    private static int anoDe(String referencia) {
        return Integer.parseInt(referencia.substring(0, 4));
    }

    private static int mesDe(String referencia) {
        return Integer.parseInt(referencia.substring(5));
    }

    private static LocalDate inicioSemestre(String referencia) {
        return LocalDate.of(anoDe(referencia), mesDe(referencia) == 6 ? 1 : 7, 1);
    }

    private static LocalDate fimSemestre(String referencia) {
        return mesDe(referencia) == 6 ? LocalDate.of(anoDe(referencia), 6, 30) : LocalDate.of(anoDe(referencia), 12, 31);
    }

    private static String validarReferenciaSemestre(String referencia) {
        if (referencia == null || !referencia.matches("\\d{4}-(06|12)")) {
            throw new RegraNegocioException("Informe o semestre no formato AAAA-06 ou AAAA-12.");
        }
        return referencia;
    }

    // ---------- Conferência por obra ----------

    @Transactional(readOnly = true)
    public List<SituacaoDocumento> conferencia(Long obraId) {
        Obra o = obrasService.obra(obraId);
        Contrato c = obrasService.contrato(o);
        List<EnvioAudesp> enviados = envios.daObra(obraId);
        List<SituacaoDocumento> lista = new ArrayList<>();
        lista.add(new SituacaoDocumento(DocumentoAudesp.AJUSTE, "", "Contrato (Ajuste)", pendenciasAjuste(o, c),
                List.of(), ultimo(enviados, DocumentoAudesp.AJUSTE, "")));
        lista.add(new SituacaoDocumento(DocumentoAudesp.DADOS_ADICIONAIS, "", "Dados Adicionais de Obras",
                pendenciasDadosAdicionais(o, c), List.of(), ultimo(enviados, DocumentoAudesp.DADOS_ADICIONAIS, "")));
        if (planilhas.exigeFaro(c) || !planilhas.linhas(obraId).isEmpty()) {
            PlanilhaService.Resumo r = planilhas.resumo(obraId);
            EnvioAudesp ultimoFaro = ultimo(enviados, DocumentoAudesp.FARO, "");
            List<String> avisos = new ArrayList<>(r.avisos());
            EnvioAudesp ajuste = ultimo(enviados, DocumentoAudesp.AJUSTE, "");
            if (ajuste != null && ultimoFaro == null) {
                int dias = regras.inteiro(RegraSistema.OBRA_FARO_PRAZO, ajuste.getDataEnvio());
                LocalDate prazo = ajuste.getDataEnvio().plusDays(dias);
                avisos.addFirst("Prazo do FARO: até " + prazo.format(BR) + " (" + dias + " dias corridos depois do envio do "
                        + "Ajuste em " + ajuste.getDataEnvio().format(BR) + ").");
            }
            if (!planilhas.exigeFaro(c)) {
                avisos.addFirst("Contrato de até " + moeda(planilhas.limiteFaro(c)) + ": o FARO não é obrigatório.");
            }
            lista.add(new SituacaoDocumento(DocumentoAudesp.FARO, "", "Planilha orçamentária (FARO)",
                    pendenciasFaro(c, r, ajuste), avisos, ultimoFaro));
        }
        for (Empenho e : contratos.empenhos(c.id())) {
            String ref = String.valueOf(e.id());
            lista.add(new SituacaoDocumento(DocumentoAudesp.EMPENHO, ref, "Empenho " + e.numero() + "/" + e.ano(),
                    pendenciasEmpenho(o, c, e), List.of(), ultimo(enviados, DocumentoAudesp.EMPENHO, ref)));
        }
        for (Termo t : termos(o, c)) {
            String ref = String.valueOf(t.aditivo().id());
            lista.add(new SituacaoDocumento(DocumentoAudesp.TERMO_ADITIVO, ref, "Termo aditivo " + numeroTermo(t)
                    + " (" + t.aditivo().nome() + ")", pendenciasTermo(o, c, t), avisosTermo(t),
                    ultimo(enviados, DocumentoAudesp.TERMO_ADITIVO, ref)));
        }
        for (String ref : semestresDaObra(o, c)) {
            LinhaSemestral l = linhaSemestral(new ObrasService.ObraComContrato(o, c, null), ref);
            if (l != null) {
                lista.add(new SituacaoDocumento(DocumentoAudesp.ATUALIZACAO_SEMESTRAL, ref,
                        "Atualização semestral " + (mesDe(ref) == 6 ? "1º" : "2º") + " semestre/" + anoDe(ref),
                        l.pendencias(), List.of(), l.envio()));
            }
        }
        return lista;
    }

    /** Semestres desde a assinatura do contrato até o semestre atual (o mais recente primeiro). */
    private static List<String> semestresDaObra(Obra o, Contrato c) {
        LocalDate inicio = c.dataAssinatura() != null ? c.dataAssinatura()
                : (o.getDataInicioObra() != null ? o.getDataInicioObra() : LocalDate.now());
        LocalDate hoje = LocalDate.now();
        List<String> refs = new ArrayList<>();
        int ano = Math.max(inicio.getYear(), 2025);
        int mes = inicio.getYear() < 2025 || inicio.getMonthValue() <= 6 ? 6 : 12;
        while (LocalDate.of(ano, mes == 6 ? 1 : 7, 1).isBefore(hoje) || LocalDate.of(ano, mes == 6 ? 1 : 7, 1).isEqual(hoje)) {
            refs.addFirst("%d-%02d".formatted(ano, mes));
            if (mes == 6) {
                mes = 12;
            } else {
                mes = 6;
                ano++;
            }
        }
        return refs;
    }

    private static EnvioAudesp ultimo(List<EnvioAudesp> enviados, DocumentoAudesp doc, String ref) {
        return enviados.stream().filter(e -> e.getDocumento() == doc && e.getReferencia().equals(ref))
                .findFirst().orElse(null);
    }

    private static List<String> pendenciasCabecalho(Obra o, Contrato c) {
        List<String> p = new ArrayList<>();
        if (c.audespMunicipio() == null || c.audespEntidade() == null) {
            p.add("Cadastre os códigos do Audesp (município e entidade) da UG " + c.unidadeGestoraCodigo()
                    + " em Tabelas > Unidades Gestoras.");
        }
        if (o.getCodigoContratoAudesp() == null) {
            p.add("Informe o código do contrato no Audesp/PNCP (aba Dados da obra, quadro Dados do contrato para o TCE-SP).");
        }
        return p;
    }

    private static List<String> pendenciasAjuste(Obra o, Contrato c) {
        List<String> p = pendenciasCabecalho(o, c);
        if (o.getCodigoEditalAudesp() == null) {
            p.add("Informe o código do edital (ou do ato da contratação direta) no Audesp/PNCP.");
        }
        if (o.itens().isEmpty()) {
            p.add("Informe os números dos itens da licitação atendidos pelo contrato.");
        }
        if (c.fornecedores().isEmpty()) {
            p.add("O contrato não tem fornecedor (cadastre no módulo Contratos).");
        }
        if (c.dataAssinatura() == null) {
            p.add("Informe a data de assinatura do contrato (módulo Contratos).");
        } else if (!c.dataAssinatura().isAfter(MINIMO_ASSINATURA)) {
            p.add("Contrato assinado até 01/01/2025: o TCE-SP não aceita na Nova Fase IV (continua no sistema antigo).");
        }
        if (c.naturezaDespesaId() == null) {
            p.add("Informe a natureza da despesa no contrato (módulo Contratos).");
        }
        return p;
    }

    private static List<String> pendenciasDadosAdicionais(Obra o, Contrato c) {
        List<String> p = pendenciasCabecalho(o, c);
        if (o.getEnderecos().isEmpty()) {
            p.add("Informe ao menos um local da obra, com latitude e longitude.");
        }
        return p;
    }

    private List<String> pendenciasEmpenho(Obra o, Contrato c, Empenho e) {
        List<String> p = pendenciasCabecalho(o, c);
        if (numeroEmpenhoAudesp(e.numero()) == null) {
            p.add("Número do empenho " + e.numero() + " não pode ser convertido para o Audesp (só números).");
        }
        if (naturezaDoEmpenho(e).isEmpty()) {
            p.add("A dotação do empenho não tem natureza da despesa.");
        }
        return p;
    }

    private static List<String> pendenciasFaro(Contrato c, PlanilhaService.Resumo r, EnvioAudesp ajuste) {
        List<String> p = new ArrayList<>();
        if (r.itens().isEmpty()) {
            p.add("Importe a planilha orçamentária contratada (aba Planilha orçamentária).");
        }
        if (ajuste == null) {
            p.add("O FARO só recebe a planilha depois que o Ajuste (contrato) foi informado ao Audesp: registre antes "
                    + "o envio do Ajuste.");
        }
        return p;
    }

    // ---------- Termos aditivos ----------

    /** Termos aditivos do contrato da obra, com os dados do Audesp já preenchidos (se houver). */
    @Transactional(readOnly = true)
    public List<Termo> termos(Long obraId) {
        Obra o = obrasService.obra(obraId);
        return termos(o, obrasService.contrato(o));
    }

    private List<Termo> termos(Obra o, Contrato c) {
        Map<Long, TermoAditivoAudesp> dados = new LinkedHashMap<>();
        termos.findByObraId(o.getId()).forEach(t -> dados.put(t.getAditivoId(), t));
        List<Termo> lista = new ArrayList<>();
        int seq = 1;
        for (Aditivo a : contratos.aditivos(c.id())) {
            lista.add(new Termo(a, seq++, dados.get(a.id())));
        }
        return lista;
    }

    public TermoAditivoAudesp alterarTermo(Long obraId, Long aditivoId, String codigoTermo, String numeroTermo,
                                           boolean alteraFornecedor, boolean alteraValorUnitario,
                                           String fundamentoLegal) {
        Obra o = obrasService.obra(obraId);
        Contrato c = obrasService.contrato(o);
        boolean doContrato = contratos.aditivos(c.id()).stream().anyMatch(a -> a.id().equals(aditivoId));
        if (!doContrato) {
            throw new RecursoNaoEncontradoException("Termo aditivo não encontrado no contrato desta obra.");
        }
        Optional<TermoAditivoAudesp> atual = termos.findByAditivoId(aditivoId);
        EdicaoSimultanea.conferirExistencia(atual.orElse(null));
        TermoAditivoAudesp t = atual.orElseGet(() -> new TermoAditivoAudesp(obraId, aditivoId));
        t.alterar(codigoTermo, numeroTermo, alteraFornecedor, alteraValorUnitario, fundamentoLegal);
        return termos.save(t);
    }

    private static String numeroTermo(Termo t) {
        return t.dados() != null && t.dados().getNumeroTermo() != null ? t.dados().getNumeroTermo()
                : String.valueOf(t.sequencia());
    }

    private List<String> pendenciasTermo(Obra o, Contrato c, Termo t) {
        List<String> p = pendenciasCabecalho(o, c);
        if (t.dados() == null || t.dados().getCodigoTermoAudesp() == null) {
            p.add("Informe o código do termo aditivo no Audesp/PNCP (botão Dados do termo).");
        }
        if (t.aditivo().dataAssinatura() == null) {
            p.add("Informe a data de assinatura do aditivo (módulo Contratos).");
        } else if (!t.aditivo().dataAssinatura().isBefore(LocalDate.now().plusDays(1))) {
            p.add("A data de assinatura do aditivo não pode ser futura.");
        }
        if (c.fornecedores().isEmpty()) {
            p.add("O contrato não tem fornecedor (cadastre no módulo Contratos).");
        }
        if (c.dataInicioVigencia() == null) {
            p.add("Informe o início da vigência do contrato (módulo Contratos).");
        }
        if (fimVigenciaAposTermo(c, t) == null) {
            p.add("Informe a data final da vigência do contrato ou do aditivo (módulo Contratos).");
        }
        if (valorGlobalAposTermo(c, t).signum() <= 0) {
            p.add("O valor global do contrato depois do termo precisa ser maior que zero.");
        }
        return p;
    }

    private static List<String> avisosTermo(Termo t) {
        if (t.aditivo().dataFinal() == null) {
            return List.of("O aditivo não prorroga a vigência: o campo \"prazo aditado\" vai sem valor. O TCE-SP "
                    + "pede esse campo; se o Audesp recusar, consulte o TCE-SP sobre como informar.");
        }
        return List.of();
    }

    /** Data final da vigência depois do termo: a do próprio termo ou a última antes dele. */
    private LocalDate fimVigenciaAposTermo(Contrato c, Termo t) {
        LocalDate fim = c.dataFinal();
        for (Aditivo a : contratos.aditivos(c.id())) {
            if (a.dataFinal() != null) {
                fim = a.dataFinal();
            }
            if (a.id().equals(t.aditivo().id())) {
                break;
            }
        }
        return fim;
    }

    /** Data final antes deste termo (para calcular os dias aditados). */
    private LocalDate fimVigenciaAntesDoTermo(Contrato c, Termo t) {
        LocalDate fim = c.dataFinal();
        for (Aditivo a : contratos.aditivos(c.id())) {
            if (a.id().equals(t.aditivo().id())) {
                break;
            }
            if (a.dataFinal() != null) {
                fim = a.dataFinal();
            }
        }
        return fim;
    }

    /** Valor global do contrato depois do termo: valor inicial + aditivos até este (inclusive). */
    private BigDecimal valorGlobalAposTermo(Contrato c, Termo t) {
        BigDecimal v = c.valorOriginal() == null ? BigDecimal.ZERO : c.valorOriginal();
        for (Aditivo a : contratos.aditivos(c.id())) {
            v = v.add(a.valor() == null ? BigDecimal.ZERO : a.valor());
            if (a.id().equals(t.aditivo().id())) {
                break;
            }
        }
        return v;
    }

    // ---------- Atualização semestral ----------

    @Transactional(readOnly = true)
    public List<LinhaSemestral> semestral(String referencia, Long unidadeGestoraId) {
        validarReferenciaSemestre(referencia);
        List<ObrasService.ObraComContrato> todas = obrasService.pesquisar(null, null, unidadeGestoraId);
        List<LinhaSemestral> linhas = new ArrayList<>();
        for (ObrasService.ObraComContrato x : todas) {
            LinhaSemestral l = linhaSemestral(x, referencia);
            if (l != null) {
                linhas.add(l);
            }
        }
        return linhas;
    }

    /** null se a obra não entra no semestre (contrato assinado depois, ou obra encerrada antes). */
    private LinhaSemestral linhaSemestral(ObrasService.ObraComContrato x, String referencia) {
        Obra o = x.obra();
        Contrato c = x.contrato();
        LocalDate inicio = inicioSemestre(referencia);
        LocalDate fim = fimSemestre(referencia);
        if (c.dataAssinatura() != null && c.dataAssinatura().isAfter(fim)) {
            return null;
        }
        List<SituacaoObra> hist = situacoes.historico(o.getId());
        SituacaoObra noFim = hist.stream().filter(s -> !s.getDataSituacao().isAfter(fim)).findFirst().orElse(null);
        if (noFim != null && DominiosAudesp.encerrada(noFim.getCodigo()) && noFim.getDataSituacao().isBefore(inicio)) {
            return null;
        }
        List<String> pend = pendenciasCabecalho(o, c);
        LocalDate data = null;
        if (noFim == null) {
            pend.add("A obra não tem situação cadastrada até " + fim.format(BR) + ".");
        } else {
            data = dataSituacaoNoSemestre(noFim, inicio, fim);
        }
        EnvioAudesp envio = envios.enviados(List.of(o.getId()), DocumentoAudesp.ATUALIZACAO_SEMESTRAL, referencia)
                .stream().max((a, b) -> a.getId().compareTo(b.getId())).orElse(null);
        return new LinhaSemestral(x, noFim, data, pend, envio);
    }

    /**
     * O Audesp exige a data da situação dentro do semestre. Se a situação é de antes do semestre e continua a
     * mesma, vai o último dia do semestre (ou hoje, se o semestre ainda não acabou).
     */
    private static LocalDate dataSituacaoNoSemestre(SituacaoObra s, LocalDate inicio, LocalDate fim) {
        if (!s.getDataSituacao().isBefore(inicio)) {
            return s.getDataSituacao();
        }
        LocalDate hoje = LocalDate.now();
        return hoje.isBefore(fim) ? hoje : fim;
    }

    /** Arquivo .zip com o JSON de cada obra do semestre que não tem pendência. */
    @Transactional(readOnly = true)
    public Arquivo zipSemestral(String referencia, Long unidadeGestoraId) {
        List<LinhaSemestral> prontas = semestral(referencia, unidadeGestoraId).stream()
                .filter(l -> l.pendencias().isEmpty()).toList();
        if (prontas.isEmpty()) {
            throw new RegraNegocioException("Nenhuma obra do semestre está pronta para gerar o arquivo.");
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            for (LinhaSemestral l : prontas) {
                Arquivo a = gerar(l.obra().obra().getId(), DocumentoAudesp.ATUALIZACAO_SEMESTRAL, referencia);
                zip.putNextEntry(new ZipEntry(a.nome()));
                zip.write(a.conteudo());
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return new Arquivo("audesp-atualizacao-semestral-" + referencia + ".zip", bytes.toByteArray(), Arquivo.ZIP);
    }

    // ---------- Gerar e registrar envio ----------

    @Transactional(readOnly = true)
    public Arquivo gerar(Long obraId, DocumentoAudesp documento, String referencia) {
        Obra o = obrasService.obra(obraId);
        Contrato c = obrasService.contrato(o);
        String ref = referencia == null ? "" : referencia.trim();
        boolean retificacao = envios.existsByObraIdAndDocumentoAndReferencia(obraId, documento, ref);
        if (documento == DocumentoAudesp.FARO) {
            PlanilhaService.Resumo r = planilhas.resumo(obraId);
            exigirSemPendencias(pendenciasFaro(c, r, ultimo(envios.daObra(obraId), DocumentoAudesp.AJUSTE, "")));
            return new Arquivo("faro-orcamento-contratado-contrato-" + c.numero() + "-" + c.ano()
                    + (retificacao ? "-retificacao" : "") + ".xlsx", planilhas.arquivoFaro(obraId), Arquivo.XLSX);
        }
        Map<String, Object> conteudo = switch (documento) {
            case AJUSTE -> {
                exigirSemPendencias(pendenciasAjuste(o, c));
                yield ajuste(o, c, retificacao);
            }
            case DADOS_ADICIONAIS -> {
                exigirSemPendencias(pendenciasDadosAdicionais(o, c));
                yield dadosAdicionais(o, c, retificacao);
            }
            case EMPENHO -> {
                Empenho e = empenho(c, ref);
                exigirSemPendencias(pendenciasEmpenho(o, c, e));
                yield empenho(o, c, e, retificacao);
            }
            case ATUALIZACAO_SEMESTRAL -> {
                validarReferenciaSemestre(ref);
                LinhaSemestral l = linhaSemestral(new ObrasService.ObraComContrato(o, c, null), ref);
                if (l == null) {
                    throw new RegraNegocioException("A obra não entra na atualização deste semestre.");
                }
                exigirSemPendencias(l.pendencias());
                yield semestral(o, c, l, ref, retificacao);
            }
            case TERMO_ADITIVO -> {
                Termo t = termos(o, c).stream().filter(x -> String.valueOf(x.aditivo().id()).equals(ref)).findFirst()
                        .orElseThrow(() -> new RecursoNaoEncontradoException("Termo aditivo não encontrado neste contrato."));
                exigirSemPendencias(pendenciasTermo(o, c, t));
                yield termoAditivo(o, c, t, retificacao);
            }
            case FARO -> throw new IllegalStateException("FARO é gerado acima");
        };
        String nome = "audesp-" + documento.arquivo() + "-contrato-" + c.numero() + "-" + c.ano()
                + (ref.isEmpty() ? "" : "-" + switch (documento) {
                    case EMPENHO -> "empenho-" + numeroArquivo(c, ref);
                    case TERMO_ADITIVO -> "aditivo-" + ref;
                    default -> ref;
                })
                + (retificacao ? "-retificacao" : "") + ".json";
        byte[] bytes = json.writerWithDefaultPrettyPrinter().writeValueAsString(conteudo).getBytes(StandardCharsets.UTF_8);
        return new Arquivo(nome, bytes, Arquivo.JSON);
    }

    private String numeroArquivo(Contrato c, String ref) {
        Empenho e = empenho(c, ref);
        return e.numero() + "-" + e.ano();
    }

    private static void exigirSemPendencias(List<String> pendencias) {
        if (!pendencias.isEmpty()) {
            throw new RegraNegocioException("Falta resolver antes de gerar o arquivo: " + String.join(" ", pendencias));
        }
    }

    private Empenho empenho(Contrato c, String ref) {
        return contratos.empenhos(c.id()).stream().filter(e -> String.valueOf(e.id()).equals(ref)).findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Empenho não encontrado neste contrato."));
    }

    /** Guarda o arquivo como enviado (o mesmo conteúdo que "gerar" devolve agora) e o protocolo do TCE-SP. */
    public EnvioAudesp registrarEnvio(Long obraId, DocumentoAudesp documento, String referencia, String protocolo,
                                      LocalDate dataEnvio) {
        if (documento == null) {
            throw new RegraNegocioException("Informe o documento enviado.");
        }
        LocalDate data = dataEnvio == null ? LocalDate.now() : dataEnvio;
        if (data.isAfter(LocalDate.now())) {
            throw new RegraNegocioException("A data do envio não pode ser futura.");
        }
        if (protocolo != null && protocolo.trim().length() > 60) {
            throw new RegraNegocioException("O protocolo tem no máximo 60 caracteres.");
        }
        String ref = referencia == null ? "" : referencia.trim();
        boolean retificacao = envios.existsByObraIdAndDocumentoAndReferencia(obraId, documento, ref);
        Arquivo a = gerar(obraId, documento, ref);
        // A planilha do FARO é binária (Excel): guarda em Base64 no mesmo campo de texto.
        String conteudo = documento == DocumentoAudesp.FARO ? Base64.getEncoder().encodeToString(a.conteudo())
                : new String(a.conteudo(), StandardCharsets.UTF_8);
        return envios.save(new EnvioAudesp(obrasService.obra(obraId), documento, ref, retificacao, conteudo,
                protocolo, data));
    }

    /** Cópia do arquivo guardado no registro do envio, como foi enviado. */
    @Transactional(readOnly = true)
    public Arquivo arquivoEnviado(Long obraId, Long envioId) {
        EnvioAudesp e = envio(obraId, envioId);
        String base = (e.getDocumento() == DocumentoAudesp.FARO ? "faro" : "audesp-" + e.getDocumento().arquivo())
                + "-enviado-" + e.getDataEnvio();
        if (e.getDocumento() == DocumentoAudesp.FARO) {
            return new Arquivo(base + ".xlsx", Base64.getDecoder().decode(e.getConteudo()), Arquivo.XLSX);
        }
        return new Arquivo(base + ".json", e.getConteudo().getBytes(StandardCharsets.UTF_8), Arquivo.JSON);
    }

    @Transactional(readOnly = true)
    public List<EnvioAudesp> envios(Long obraId) {
        obrasService.obra(obraId);
        return envios.daObra(obraId);
    }

    @Transactional(readOnly = true)
    public EnvioAudesp envio(Long obraId, Long envioId) {
        return envios.findById(envioId).filter(e -> e.getObra().getId().equals(obraId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Envio não encontrado."));
    }

    public void excluirEnvio(Long obraId, Long envioId) {
        envios.delete(envio(obraId, envioId));
    }

    // ---------- Conteúdo dos arquivos ----------

    private static Map<String, Object> descritor(Contrato c) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("municipio", c.audespMunicipio());
        d.put("entidade", c.audespEntidade());
        return d;
    }

    private static BigDecimal valor(BigDecimal v) {
        return v.setScale(4, RoundingMode.HALF_UP);
    }

    private static String tipoPessoa(Pessoa p) {
        return "FISICA".equals(p.tipoPessoa()) ? "PF" : "PJ";
    }

    private static String limitar(String texto, int max) {
        return texto.length() <= max ? texto : texto.substring(0, max);
    }

    /** Natureza da despesa com 8 dígitos, até o elemento: 4.4.90.51 vira 44905100. */
    static String naturezaAudesp(String codigo) {
        String digitos = codigo == null ? "" : codigo.replaceAll("\\D", "");
        if (digitos.length() < 6) {
            return null;
        }
        return digitos.length() >= 8 ? digitos.substring(0, 8) : (digitos + "00000000").substring(0, 8);
    }

    /**
     * Número do empenho para o Audesp: no padrão do SIAFEM (AAAANEXXXXX) vão só os 5 últimos dígitos; o schema
     * não aceita zero à esquerda, então 2026NE00123 vira 123.
     */
    static String numeroEmpenhoAudesp(String numero) {
        if (numero == null) {
            return null;
        }
        String n = numero.trim().toUpperCase();
        Matcher m = EMPENHO_SIAFEM.matcher(n);
        String digitos = m.matches() ? m.group(1) : n.replaceAll("\\D", "");
        digitos = digitos.replaceFirst("^0+", "");
        return digitos.isEmpty() || digitos.length() > 35 ? null : digitos;
    }

    private Optional<String> naturezaDoEmpenho(Empenho e) {
        return orcamento.dotacoesPorId(List.of(e.dotacaoId())).stream().findFirst()
                .map(OrcamentoParaContratos.Dotacao::naturezaCodigo).map(AudespService::naturezaAudesp);
    }

    Map<String, Object> ajuste(Obra o, Contrato c, boolean retificacao) {
        Map<String, Object> d = descritor(c);
        d.put("adesaoParticipacao", false);
        d.put("codigoEdital", o.getCodigoEditalAudesp());
        d.put("codigoContrato", o.getCodigoContratoAudesp());
        d.put("retificacao", retificacao);

        Map<String, Object> j = new LinkedHashMap<>();
        j.put("descritor", d);
        if (o.getFonteRecursoAudesp() != null && FONTES_AJUSTE.contains(o.getFonteRecursoAudesp())) {
            j.put("fonteRecursosContratacao", List.of(o.getFonteRecursoAudesp()));
        }
        j.put("itens", o.itens());
        j.put("tipoContratoId", o.getTipoContrato());
        j.put("numeroContratoEmpenho", String.valueOf(c.numero()));
        j.put("anoContrato", c.ano());
        j.put("processo", c.processo());
        j.put("categoriaProcessoId", o.getCategoria());
        j.put("receita", false);
        orcamento.naturezaDespesa(c.naturezaDespesaId()).map(n -> naturezaAudesp(n.codigo()))
                .ifPresent(n -> j.put("despesas", List.of(n)));
        Pessoa f = c.fornecedores().getFirst();
        j.put("niFornecedor", f.documento());
        j.put("tipoPessoaFornecedor", tipoPessoa(f));
        j.put("nomeRazaoSocialFornecedor", limitar(f.nome(), 100));
        if (o.getSubcontratadaNome() != null) {
            j.put("niFornecedorSubContratado", o.getSubcontratadaDocumento());
            j.put("tipoPessoaFornecedorSubContratado", o.getSubcontratadaTipoPessoa());
            j.put("nomeRazaoSocialFornecedorSubContratado", o.getSubcontratadaNome());
        }
        j.put("objetoContrato", limitar(c.objeto(), 5120));
        j.put("valorInicial", valor(c.valorOriginal()));
        if (o.getNumeroParcelas() != null) {
            j.put("numeroParcelas", o.getNumeroParcelas());
        }
        if (o.getValorParcela() != null) {
            j.put("valorParcela", valor(o.getValorParcela()));
        }
        j.put("valorGlobal", valor(c.valorOriginal()));
        j.put("valorAcumulado", valor(c.valorAtual()));
        j.put("dataAssinatura", c.dataAssinatura().toString());
        j.put("dataVigenciaInicio", c.dataInicioVigencia().toString());
        j.put("dataVigenciaFim", c.dataFinal().toString());
        j.put("tipoObjetoContrato", o.getTipoObjeto());
        return j;
    }

    Map<String, Object> dadosAdicionais(Obra o, Contrato c, boolean retificacao) {
        Map<String, Object> d = descritor(c);
        d.put("codigoContrato", o.getCodigoContratoAudesp());
        d.put("retificacao", retificacao);

        Map<String, Object> j = new LinkedHashMap<>();
        j.put("descritor", d);
        if (o.getAreaAtuacao() != null) {
            j.put("areaAtuacao", o.getAreaAtuacao());
        }
        j.put("tipoObraServicoEngenharia", o.getTipoObraServico());
        j.put("regimeExecucao", o.getRegimeExecucao());
        j.put("remanescenteObra", o.isRemanescente() ? 1 : 2);
        if (o.isRemanescente()) {
            j.put("codigoEditalRemanescente", o.getCodigoEditalRemanescente());
        }
        j.put("existeLicencaAmbiental", o.isLicencaAmbiental() ? 1 : 2);
        j.put("obraAbrangeMaisDeUmaLocalizacao", o.getEnderecos().size() > 1 ? 1 : 2);
        List<Map<String, Object>> locais = new ArrayList<>();
        for (EnderecoObra e : o.getEnderecos()) {
            Map<String, Object> l = new LinkedHashMap<>();
            l.put("municipio", e.getMunicipioAudesp());
            l.put("descricao", e.getDescricao());
            l.put("latitudeObra", e.getLatitude());
            l.put("longitudeObra", e.getLongitude());
            locais.add(l);
        }
        j.put("enderecoObra", locais);
        return j;
    }

    Map<String, Object> semestral(Obra o, Contrato c, LinhaSemestral l, String referencia, boolean retificacao) {
        Map<String, Object> d = descritor(c);
        d.put("codigoContrato", o.getCodigoContratoAudesp());
        d.put("mesReferencia", mesDe(referencia));
        d.put("anoReferencia", anoDe(referencia));
        d.put("retificacao", retificacao);

        Map<String, Object> j = new LinkedHashMap<>();
        j.put("descritor", d);
        SituacaoObra s = l.situacao();
        j.put("situacaoObra", s.getCodigo());
        if (s.getCodigo() == 49) {
            j.put("motivoParalisacao", s.getMotivo());
        }
        j.put("dataSituacaoObra", l.dataSituacao().toString());
        if (s.getDataParalisacao() != null) {
            j.put("dataParalisacao", s.getDataParalisacao().toString());
        }
        return j;
    }

    Map<String, Object> empenho(Obra o, Contrato c, Empenho e, boolean retificacao) {
        Map<String, Object> d = descritor(c);
        d.put("numeroEmpenho", numeroEmpenhoAudesp(e.numero()));
        d.put("anoEmpenho", e.ano());
        d.put("retificacao", retificacao);

        Map<String, Object> j = new LinkedHashMap<>();
        j.put("descritor", d);
        j.put("codigoContrato", o.getCodigoContratoAudesp());
        j.put("dataEmissaoEmpenho", e.dataEmissao().toString());
        j.put("valorTotal", valor(e.valor()));
        j.put("tipoPessoa", tipoPessoa(e.credor()));
        j.put("niCredorFornecedor", e.credor().documento());
        j.put("nomeCredorFornecedor", limitar(e.credor().nome(), 100));
        naturezaDoEmpenho(e).ifPresent(n -> j.put("codigoNaturezaDespesa", n));
        if (o.getFonteRecursoAudesp() != null) {
            j.put("fonteRecurso", o.getFonteRecursoAudesp());
        }
        return j;
    }

    /**
     * Termo de Contrato (só termo aditivo, tipoTermoContratoId 2). O TCE-SP ainda não publicou o schema JSON:
     * campos e "descritor" seguem a planilha "Novo Modelo da Fase IV" 2026_v05 e o padrão do Ajuste.
     */
    Map<String, Object> termoAditivo(Obra o, Contrato c, Termo t, boolean retificacao) {
        Aditivo a = t.aditivo();
        TermoAditivoAudesp dados = t.dados();
        Map<String, Object> d = descritor(c);
        d.put("codigoContrato", o.getCodigoContratoAudesp());
        d.put("codigoTermoContrato", dados.getCodigoTermoAudesp());
        d.put("retificacao", retificacao);

        BigDecimal acrescimo = a.valor() == null ? BigDecimal.ZERO : a.valor();
        String obs = a.observacao() == null || a.observacao().isBlank() ? null : a.observacao().trim();
        Map<String, Object> j = new LinkedHashMap<>();
        j.put("descritor", d);
        j.put("tipoTermoContratoId", 2);
        j.put("numeroTermoContrato", numeroTermo(t));
        String objeto = a.nome() + (a.tipo() != null ? " - " + a.tipo() : "");
        j.put("objetoTermoContrato", limitar(objeto, 5120));
        j.put("dataAssinatura", a.dataAssinatura().toString());
        j.put("qualificacaoAcrescimoSupressao", acrescimo.signum() != 0);
        j.put("qualificacaoVigencia", a.dataFinal() != null);
        j.put("qualificacaoFornecedor", dados.isAlteraFornecedor());
        j.put("qualificacaoReajuste", dados.isAlteraValorUnitario());
        j.put("qualificacaoInformativo", obs != null);
        Pessoa f = c.fornecedores().getFirst();
        j.put("niFornecedor", f.documento());
        j.put("tipoPessoaFornecedor", tipoPessoa(f));
        j.put("nomeRazaoSocialFornecedor", limitar(f.nome(), 100));
        if (o.getSubcontratadaNome() != null) {
            j.put("niFornecedorSubContratado", o.getSubcontratadaDocumento());
            j.put("tipoPessoaFornecedorSubContratado", o.getSubcontratadaTipoPessoa());
            j.put("nomeRazaoSocialFornecedorSubContratado", o.getSubcontratadaNome());
        }
        if (obs != null) {
            j.put("informativoObservacao", limitar(obs, 5120));
        }
        if (dados.getFundamentoLegal() != null) {
            j.put("fundamentoLegal", dados.getFundamentoLegal());
        }
        if (acrescimo.signum() != 0) {
            j.put("valorAcrescido", valor(acrescimo));
        }
        j.put("valorGlobal", valor(valorGlobalAposTermo(c, t)));
        LocalDate antes = fimVigenciaAntesDoTermo(c, t);
        if (a.dataFinal() != null && antes != null) {
            j.put("prazoAditadoDias", ChronoUnit.DAYS.between(antes, a.dataFinal()));
        }
        j.put("dataVigenciaInicio", c.dataInicioVigencia().toString());
        j.put("dataVigenciaFim", fimVigenciaAposTermo(c, t).toString());
        return j;
    }
}

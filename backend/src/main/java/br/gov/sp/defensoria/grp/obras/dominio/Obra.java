package br.gov.sp.defensoria.grp.obras.dominio;

import br.gov.sp.defensoria.grp.comum.Documento;
import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Obra ou serviço de engenharia, sempre ligado a um contrato do módulo Contratos.
 * Guarda o que o contrato não tem: os dados que o TCE-SP pede no Audesp (Ajuste e Dados Adicionais de Obras)
 * e alguns dados internos (início, prazo, responsável técnico).
 */
@Entity
@Table(schema = "obras", name = "obra")
public class Obra extends EntidadeAuditavel {

    @Column(name = "contrato_id", nullable = false, unique = true, updatable = false)
    private Long contratoId;

    @Column(nullable = false, length = 200)
    private String nome;

    // ---- Ajuste (contrato) no Audesp ----

    @Column(nullable = false)
    private short categoria;

    @Column(name = "tipo_objeto", nullable = false)
    private short tipoObjeto;

    @Column(name = "tipo_contrato", nullable = false)
    private short tipoContrato;

    @Column(name = "codigo_contrato_audesp", length = 25)
    private String codigoContratoAudesp;

    @Column(name = "codigo_edital_audesp", length = 25)
    private String codigoEditalAudesp;

    @Column(name = "itens_licitacao", length = 500)
    private String itensLicitacao;

    @Column(name = "numero_parcelas")
    private Integer numeroParcelas;

    @Column(name = "valor_parcela", precision = 19, scale = 4)
    private BigDecimal valorParcela;

    @Column(name = "subcontratada_tipo_pessoa", length = 2)
    private String subcontratadaTipoPessoa;

    @Column(name = "subcontratada_documento", length = 50)
    private String subcontratadaDocumento;

    @Column(name = "subcontratada_nome", length = 100)
    private String subcontratadaNome;

    @Column(name = "fonte_recurso_audesp")
    private Short fonteRecursoAudesp;

    // ---- Dados Adicionais de Obras e Serviços de Engenharia ----

    @Column(name = "area_atuacao")
    private Short areaAtuacao;

    @Column(name = "tipo_obra_servico", nullable = false)
    private short tipoObraServico;

    @Column(name = "regime_execucao", nullable = false)
    private short regimeExecucao;

    @Column(nullable = false)
    private boolean remanescente;

    @Column(name = "codigo_edital_remanescente", length = 25)
    private String codigoEditalRemanescente;

    @Column(name = "licenca_ambiental", nullable = false)
    private boolean licencaAmbiental;

    // ---- Controle interno ----

    @Column(name = "data_inicio_obra")
    private LocalDate dataInicioObra;

    @Column(name = "prazo_execucao_dias")
    private Integer prazoExecucaoDias;

    @Column(name = "responsavel_tecnico", length = 200)
    private String responsavelTecnico;

    @Column(name = "art_rrt", length = 50)
    private String artRrt;

    @Column(length = 2000)
    private String observacao;

    // ---- Planilha orçamentária contratada (FARO) ----

    @Column(name = "planilha_arquivo", length = 255)
    private String planilhaArquivo;

    @Column(name = "planilha_importada_em")
    private Instant planilhaImportadaEm;

    @Column(name = "planilha_importada_por", length = 100)
    private String planilhaImportadaPor;

    @OneToMany(mappedBy = "obra", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("ordem")
    private List<EnderecoObra> enderecos = new ArrayList<>();

    @OneToMany(mappedBy = "obra", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("dataEmissao")
    private List<LicencaAmbiental> licencas = new ArrayList<>();

    /** Dados da tela de cadastro. */
    public record Dados(String nome, int categoria, int tipoObjeto, int tipoContrato, String codigoContratoAudesp,
                        String codigoEditalAudesp, String itensLicitacao, Integer numeroParcelas,
                        BigDecimal valorParcela, String subcontratadaTipoPessoa, String subcontratadaDocumento,
                        String subcontratadaNome, Integer fonteRecursoAudesp, Integer areaAtuacao,
                        int tipoObraServico, int regimeExecucao, boolean remanescente,
                        String codigoEditalRemanescente, boolean licencaAmbiental, LocalDate dataInicioObra,
                        Integer prazoExecucaoDias, String responsavelTecnico, String artRrt, String observacao,
                        List<Endereco> enderecos, List<Licenca> licencas) {
    }

    public record Endereco(Integer municipioAudesp, String municipioNome, String descricao, BigDecimal latitude,
                           BigDecimal longitude) {
    }

    public record Licenca(String tipo, String numero, LocalDate dataEmissao, LocalDate dataValidade) {
    }

    protected Obra() {
    }

    public Obra(Long contratoId, Dados d) {
        this.contratoId = contratoId;
        definir(d);
    }

    public void alterar(Dados d) {
        definir(d);
    }

    private static void exigir(boolean condicao, String mensagem) {
        if (!condicao) {
            throw new RegraNegocioException(mensagem);
        }
    }

    private static String texto(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    private static boolean em(Map<Integer, String> dominio, Integer codigo) {
        return codigo != null && dominio.containsKey(codigo);
    }

    /** "1, 2,3" vira "1,2,3"; só números inteiros positivos, sem repetir. */
    static String normalizarItens(String itens) {
        String t = texto(itens);
        if (t == null) {
            return null;
        }
        List<String> partes = Arrays.stream(t.split("[,;\\s]+")).filter(p -> !p.isBlank()).toList();
        for (String p : partes) {
            exigir(p.matches("\\d{1,12}"), "Itens da licitação: informe só os números dos itens, separados por vírgula.");
        }
        exigir(partes.stream().distinct().count() == partes.size(), "Itens da licitação: há item repetido.");
        return String.join(",", partes.stream().map(p -> String.valueOf(Long.parseLong(p))).toList());
    }

    private void definir(Dados d) {
        String n = texto(d.nome());
        exigir(n != null, "Informe o nome da obra.");
        exigir(n.length() <= 200, "O nome da obra tem no máximo 200 caracteres.");
        exigir(em(DominiosAudesp.CATEGORIA, d.categoria()), "Escolha se é obra ou serviço de engenharia.");
        exigir(em(DominiosAudesp.TIPO_OBJETO, d.tipoObjeto()), "Tipo de objeto do contrato inválido.");
        exigir(em(DominiosAudesp.TIPO_CONTRATO, d.tipoContrato()), "Tipo de contrato inválido.");
        exigir(em(DominiosAudesp.TIPO_OBRA_SERVICO, d.tipoObraServico()), "Escolha o tipo de obra ou serviço de engenharia.");
        exigir(d.categoria() == 7 ? d.tipoObraServico() < 200 : d.tipoObraServico() >= 200,
                d.categoria() == 7 ? "Para uma obra, escolha um tipo que começa com \"Obras\"."
                        : "Para um serviço de engenharia, escolha um tipo que começa com \"Serviços de engenharia\".");
        exigir(em(DominiosAudesp.REGIME_EXECUCAO, d.regimeExecucao()), "Escolha o regime de execução.");
        exigir(d.areaAtuacao() == null || em(DominiosAudesp.AREA_ATUACAO, d.areaAtuacao()), "Área de atuação inválida.");
        exigir(d.fonteRecursoAudesp() == null || em(DominiosAudesp.FONTE_RECURSO, d.fonteRecursoAudesp()),
                "Fonte de recursos do Audesp inválida.");
        String codContrato = texto(d.codigoContratoAudesp());
        exigir(codContrato == null || codContrato.length() <= 25, "O código do contrato no Audesp tem no máximo 25 caracteres.");
        String codEdital = texto(d.codigoEditalAudesp());
        exigir(codEdital == null || codEdital.length() <= 25, "O código do edital no Audesp tem no máximo 25 caracteres.");
        String codRemanescente = texto(d.codigoEditalRemanescente());
        exigir(!d.remanescente() || codRemanescente != null,
                "Obra remanescente: informe o código do edital da primeira contratação.");
        exigir(codRemanescente == null || codRemanescente.length() <= 25,
                "O código do edital da primeira contratação tem no máximo 25 caracteres.");
        exigir(d.numeroParcelas() == null || d.numeroParcelas() > 0, "O número de parcelas deve ser maior que zero.");
        exigir(d.valorParcela() == null || d.valorParcela().signum() > 0, "O valor da parcela deve ser maior que zero.");
        exigir(d.prazoExecucaoDias() == null || d.prazoExecucaoDias() > 0, "O prazo de execução deve ser maior que zero.");
        String subTipo = texto(d.subcontratadaTipoPessoa());
        String subDoc = texto(d.subcontratadaDocumento());
        String subNome = texto(d.subcontratadaNome());
        boolean temSub = subTipo != null || subDoc != null || subNome != null;
        exigir(!temSub || (subTipo != null && subDoc != null && subNome != null),
                "Subcontratada: informe o tipo de pessoa, o CNPJ/CPF e o nome.");
        String subLimpo = Documento.somenteAlfanumericos(subDoc);
        exigir(!"PJ".equals(subTipo) || Documento.cnpjValido(subLimpo), "CNPJ da subcontratada inválido.");
        exigir(!"PF".equals(subTipo) || Documento.cpfValido(subLimpo), "CPF da subcontratada inválido.");
        exigir(subTipo == null || List.of("PJ", "PF", "PE").contains(subTipo), "Tipo de pessoa da subcontratada inválido.");
        exigir(subNome == null || subNome.length() <= 100, "O nome da subcontratada tem no máximo 100 caracteres.");
        exigir(d.enderecos() != null && !d.enderecos().isEmpty(),
                "Informe ao menos um local da obra (o TCE-SP pede latitude e longitude).");
        exigir(!d.licencaAmbiental() || (d.licencas() != null && !d.licencas().isEmpty()),
                "Se existe licença ambiental, cadastre ao menos uma (tipo, número e data).");

        this.nome = n;
        this.categoria = (short) d.categoria();
        this.tipoObjeto = (short) d.tipoObjeto();
        this.tipoContrato = (short) d.tipoContrato();
        this.codigoContratoAudesp = codContrato;
        this.codigoEditalAudesp = codEdital;
        this.itensLicitacao = normalizarItens(d.itensLicitacao());
        this.numeroParcelas = d.numeroParcelas();
        this.valorParcela = d.valorParcela() == null ? null : d.valorParcela().setScale(4, RoundingMode.HALF_UP);
        this.subcontratadaTipoPessoa = subTipo;
        this.subcontratadaDocumento = subDoc == null ? null : subDoc.replaceAll("[.\\-/\\s]", "").toUpperCase();
        this.subcontratadaNome = subNome;
        this.fonteRecursoAudesp = d.fonteRecursoAudesp() == null ? null : d.fonteRecursoAudesp().shortValue();
        this.areaAtuacao = d.areaAtuacao() == null ? null : d.areaAtuacao().shortValue();
        this.tipoObraServico = (short) d.tipoObraServico();
        this.regimeExecucao = (short) d.regimeExecucao();
        this.remanescente = d.remanescente();
        this.codigoEditalRemanescente = d.remanescente() ? codRemanescente : null;
        this.licencaAmbiental = d.licencaAmbiental();
        this.dataInicioObra = d.dataInicioObra();
        this.prazoExecucaoDias = d.prazoExecucaoDias();
        this.responsavelTecnico = texto(d.responsavelTecnico());
        this.artRrt = texto(d.artRrt());
        this.observacao = texto(d.observacao());

        enderecos.clear();
        int ordem = 1;
        for (Endereco e : d.enderecos()) {
            exigir(e.municipioAudesp() != null && e.municipioAudesp() >= 1 && e.municipioAudesp() <= 9999,
                    "Local " + ordem + ": informe o código do município no Audesp (1 a 9999).");
            String desc = texto(e.descricao());
            exigir(desc != null, "Local " + ordem + ": informe a descrição (endereço).");
            exigir(desc.length() <= 300, "Local " + ordem + ": a descrição tem no máximo 300 caracteres.");
            exigir(e.latitude() != null && e.longitude() != null, "Local " + ordem + ": informe latitude e longitude.");
            exigir(e.latitude().abs().compareTo(BigDecimal.valueOf(90)) <= 0, "Local " + ordem + ": latitude inválida.");
            exigir(e.longitude().abs().compareTo(BigDecimal.valueOf(180)) <= 0, "Local " + ordem + ": longitude inválida.");
            enderecos.add(new EnderecoObra(this, ordem, e.municipioAudesp(), texto(e.municipioNome()), desc,
                    e.latitude().setScale(6, RoundingMode.HALF_UP), e.longitude().setScale(6, RoundingMode.HALF_UP)));
            ordem++;
        }

        licencas.clear();
        if (d.licencaAmbiental()) {
            for (Licenca l : d.licencas()) {
                String tipo = texto(l.tipo());
                String numero = texto(l.numero());
                exigir(tipo != null && numero != null && l.dataEmissao() != null,
                        "Licença ambiental: informe o tipo, o número e a data.");
                exigir(tipo.length() <= 100 && numero.length() <= 50, "Licença ambiental: tipo ou número muito longo.");
                exigir(l.dataValidade() == null || !l.dataValidade().isBefore(l.dataEmissao()),
                        "Licença ambiental: a validade não pode ser antes da emissão.");
                licencas.add(new LicencaAmbiental(this, tipo, numero, l.dataEmissao(), l.dataValidade()));
            }
        }
    }

    /** Números dos itens da licitação, para o arquivo do Audesp. */
    public List<Long> itens() {
        return itensLicitacao == null ? List.of()
                : Arrays.stream(itensLicitacao.split(",")).map(Long::parseLong).toList();
    }

    public Long getContratoId() {
        return contratoId;
    }

    public String getNome() {
        return nome;
    }

    public int getCategoria() {
        return categoria;
    }

    public int getTipoObjeto() {
        return tipoObjeto;
    }

    public int getTipoContrato() {
        return tipoContrato;
    }

    public String getCodigoContratoAudesp() {
        return codigoContratoAudesp;
    }

    public String getCodigoEditalAudesp() {
        return codigoEditalAudesp;
    }

    public String getItensLicitacao() {
        return itensLicitacao;
    }

    public Integer getNumeroParcelas() {
        return numeroParcelas;
    }

    public BigDecimal getValorParcela() {
        return valorParcela;
    }

    public String getSubcontratadaTipoPessoa() {
        return subcontratadaTipoPessoa;
    }

    public String getSubcontratadaDocumento() {
        return subcontratadaDocumento;
    }

    public String getSubcontratadaNome() {
        return subcontratadaNome;
    }

    public Integer getFonteRecursoAudesp() {
        return fonteRecursoAudesp == null ? null : fonteRecursoAudesp.intValue();
    }

    public Integer getAreaAtuacao() {
        return areaAtuacao == null ? null : areaAtuacao.intValue();
    }

    public int getTipoObraServico() {
        return tipoObraServico;
    }

    public int getRegimeExecucao() {
        return regimeExecucao;
    }

    public boolean isRemanescente() {
        return remanescente;
    }

    public String getCodigoEditalRemanescente() {
        return codigoEditalRemanescente;
    }

    public boolean isLicencaAmbiental() {
        return licencaAmbiental;
    }

    public LocalDate getDataInicioObra() {
        return dataInicioObra;
    }

    public Integer getPrazoExecucaoDias() {
        return prazoExecucaoDias;
    }

    public String getResponsavelTecnico() {
        return responsavelTecnico;
    }

    public String getArtRrt() {
        return artRrt;
    }

    public String getObservacao() {
        return observacao;
    }

    public List<EnderecoObra> getEnderecos() {
        return enderecos;
    }

    public List<LicencaAmbiental> getLicencas() {
        return licencas;
    }

    /** Marca a importação da planilha orçamentária (os itens ficam em obras.planilha_item). */
    public void registrarPlanilha(String arquivo, String usuario) {
        this.planilhaArquivo = arquivo == null || arquivo.isBlank() ? "planilha" : limitarNome(arquivo.trim());
        this.planilhaImportadaEm = Instant.now();
        this.planilhaImportadaPor = usuario;
    }

    public void limparPlanilha() {
        this.planilhaArquivo = null;
        this.planilhaImportadaEm = null;
        this.planilhaImportadaPor = null;
    }

    private static String limitarNome(String nome) {
        return nome.length() <= 255 ? nome : nome.substring(nome.length() - 255);
    }

    public String getPlanilhaArquivo() {
        return planilhaArquivo;
    }

    public Instant getPlanilhaImportadaEm() {
        return planilhaImportadaEm;
    }

    public String getPlanilhaImportadaPor() {
        return planilhaImportadaPor;
    }
}

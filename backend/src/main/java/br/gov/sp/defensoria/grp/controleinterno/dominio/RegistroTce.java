package br.gov.sp.defensoria.grp.controleinterno.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Apontamento do TCE-SP ou pedido extraordinário. Os dois têm prazo, responsável, providências, documentos e o mesmo
 * histórico de situação; o apontamento sempre pertence a um processo do Tribunal, e o pedido diz qual órgão pediu.
 */
@Entity
@Table(schema = "controle_interno", name = "registro")
public class RegistroTce extends EntidadeAuditavel {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private EspecieRegistro especie;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "processo_id")
    private ProcessoTce processo;

    @Column(length = 30)
    private String orgao;

    @Column(nullable = false, length = 200)
    private String titulo;

    @Column(nullable = false, length = 10000)
    private String descricao;

    @Column(nullable = false, length = 30)
    private String tipo;

    @Column(nullable = false, length = 30)
    private String assunto;

    @Column(length = 30)
    private String documento;

    @Column(name = "numero_documento", length = 100)
    private String numeroDocumento;

    @Column(name = "data_documento", nullable = false)
    private LocalDate dataDocumento;

    @Column(name = "data_ciencia")
    private LocalDate dataCiencia;

    private LocalDate prazo;

    @Column(name = "unidade_id")
    private Long unidadeId;

    @Column(length = 150)
    private String responsavel;

    @Column(name = "processo_interno", length = 50)
    private String processoInterno;

    @Column(name = "anterior_id")
    private Long anteriorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SituacaoRegistro situacao = SituacaoRegistro.A_PROVIDENCIAR;

    @OneToMany(mappedBy = "registro", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<Providencia> providencias = new ArrayList<>();

    @OneToMany(mappedBy = "registro", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<HistoricoRegistro> historico = new ArrayList<>();

    /** @param orgao quem pediu; só no pedido
     *  @param documento onde o apontamento está (relatório da fiscalização, voto, acórdão...); só no apontamento
     *  @param dataCiencia dia em que a Defensoria tomou ciência ou recebeu o pedido
     *  @param anteriorId apontamento de outro ano que este repete */
    public record Dados(Long processoId, String orgao, String titulo, String descricao, String tipo, String assunto,
                        String documento, String numeroDocumento, LocalDate dataDocumento, LocalDate dataCiencia,
                        LocalDate prazo, Long unidadeId, String responsavel, String processoInterno, Long anteriorId) {
    }

    protected RegistroTce() {
    }

    public RegistroTce(EspecieRegistro especie, ProcessoTce processo, Dados d) {
        this.especie = especie;
        preencher(processo, d);
        historico.add(new HistoricoRegistro(this, situacao, LocalDate.now(), "Cadastrado no GRP."));
    }

    public void alterar(ProcessoTce processo, Dados d) {
        LocalDate antes = prazo;
        preencher(processo, d);
        // a prorrogação fica à vista no histórico, e não só na Auditoria
        if (!Objects.equals(antes, prazo)) {
            historico.add(new HistoricoRegistro(this, situacao, LocalDate.now(),
                    "Prazo alterado de " + texto(antes) + " para " + texto(prazo) + "."));
        }
    }

    private static String texto(LocalDate prazo) {
        return prazo == null ? "sem prazo" : prazo.format(DATA);
    }

    private void preencher(ProcessoTce processo, Dados d) {
        if (apontamento() && processo == null) {
            throw new RegraNegocioException("Escolha o processo do TCE-SP.");
        }
        this.processo = processo;
        this.orgao = apontamento() ? null : d.orgao();
        this.documento = apontamento() ? d.documento() : null;
        this.anteriorId = apontamento() ? d.anteriorId() : null;
        this.titulo = Textos.obrigatorio(d.titulo(), 200, "O título");
        this.descricao = Textos.obrigatorio(d.descricao(), 10000, apontamento() ? "O texto do apontamento" : "O que foi pedido");
        this.tipo = d.tipo();
        this.assunto = d.assunto();
        this.numeroDocumento = Textos.opcional(d.numeroDocumento(), 100, "O número do documento");
        if (d.dataDocumento() == null) {
            throw new RegraNegocioException("Informe a data do documento.");
        }
        this.dataDocumento = exigirPassada(d.dataDocumento(), "A data do documento");
        this.dataCiencia = exigirPassada(d.dataCiencia(), apontamento() ? "A data da ciência" : "A data do recebimento");
        if (d.prazo() != null && d.prazo().isBefore(dataCiencia != null ? dataCiencia : dataDocumento)) {
            throw new RegraNegocioException("O prazo não pode terminar antes "
                    + (dataCiencia == null ? "da data do documento." : apontamento() ? "da ciência." : "do recebimento."));
        }
        this.prazo = d.prazo();
        this.unidadeId = d.unidadeId();
        this.responsavel = Textos.opcional(d.responsavel(), 150, "O responsável");
        this.processoInterno = Textos.opcional(d.processoInterno(), 50, "O processo interno");
    }

    private static LocalDate exigirPassada(LocalDate data, String campo) {
        if (data != null && data.isAfter(LocalDate.now())) {
            throw new RegraNegocioException(campo + " não pode ser futura.");
        }
        return data;
    }

    /** @param exigeProvidencia se o apontamento só pode ficar atendido com ao menos uma providência concluída */
    public void mudarSituacao(SituacaoRegistro nova, LocalDate data, String observacao, boolean exigeProvidencia) {
        if (nova == null) {
            throw new RegraNegocioException("Escolha a situação.");
        }
        if (nova == situacao) {
            throw new RegraNegocioException("O registro já está nessa situação.");
        }
        if (nova == SituacaoRegistro.ATENDIDO && apontamento() && exigeProvidencia
                && providencias.stream().noneMatch(p -> p.getConcluidaEm() != null)) {
            throw new RegraNegocioException("Para marcar como atendido, registre ao menos uma providência concluída.");
        }
        String texto = Textos.opcional(observacao, 2000, "A observação");
        if (texto == null && (nova.encerra() || situacao.encerra() || nova == SituacaoRegistro.RESPONDIDO)) {
            throw new RegraNegocioException(nova == SituacaoRegistro.RESPONDIDO ? "Informe o documento ou o protocolo da resposta."
                    : nova.encerra() ? "Explique como foi resolvido." : "Explique por que foi reaberto.");
        }
        LocalDate dia = exigirPassada(data, "A data");
        historico.add(new HistoricoRegistro(this, nova, dia == null ? LocalDate.now() : dia, texto));
        this.situacao = nova;
    }

    public Providencia incluirProvidencia(Providencia.Dados d) {
        exigirAberto();
        Providencia p = new Providencia(this, d);
        providencias.add(p);
        return p;
    }

    public void excluirProvidencia(Providencia p) {
        exigirAberto();
        providencias.remove(p);
    }

    /** As providências explicam o encerramento: para mexer nelas, é preciso reabrir. */
    void exigirAberto() {
        if (situacao.encerra()) {
            throw new RegraNegocioException("O registro está encerrado. Mude a situação antes de mexer nas providências.");
        }
    }

    public boolean apontamento() {
        return especie == EspecieRegistro.APONTAMENTO;
    }

    public EspecieRegistro getEspecie() { return especie; }
    public ProcessoTce getProcesso() { return processo; }
    public String getOrgao() { return orgao; }
    public String getTitulo() { return titulo; }
    public String getDescricao() { return descricao; }
    public String getTipo() { return tipo; }
    public String getAssunto() { return assunto; }
    public String getDocumento() { return documento; }
    public String getNumeroDocumento() { return numeroDocumento; }
    public LocalDate getDataDocumento() { return dataDocumento; }
    public LocalDate getDataCiencia() { return dataCiencia; }
    public LocalDate getPrazo() { return prazo; }
    public Long getUnidadeId() { return unidadeId; }
    public String getResponsavel() { return responsavel; }
    public String getProcessoInterno() { return processoInterno; }
    public Long getAnteriorId() { return anteriorId; }
    public SituacaoRegistro getSituacao() { return situacao; }
    public List<Providencia> getProvidencias() { return providencias; }
    public List<HistoricoRegistro> getHistorico() { return historico; }
}

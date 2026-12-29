package br.gov.sp.defensoria.grp.controleinterno.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Prestação de contas anual de uma Unidade Gestora ao TCE-SP: o que precisa ser entregue, por quem e até quando. */
@Entity
@Table(schema = "controle_interno", name = "prestacao")
public class PrestacaoContas extends EntidadeAuditavel {

    @Column(nullable = false, updatable = false)
    private int exercicio;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_gestora_id", nullable = false, updatable = false)
    private UnidadeGestora unidadeGestora;

    @Column(nullable = false)
    private LocalDate prazo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "processo_id")
    private ProcessoTce processo;

    @Column(length = 150)
    private String responsavel;

    @Column(length = 2000)
    private String observacao;

    /** Nula enquanto está em preparação. */
    @Column(name = "enviada_em")
    private LocalDate enviadaEm;

    @Column(length = 200)
    private String protocolo;

    @Column(name = "motivo_reabertura", length = 2000)
    private String motivoReabertura;

    @OneToMany(mappedBy = "prestacao", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<ItemPrestacao> itens = new ArrayList<>();

    public record Dados(LocalDate prazo, String responsavel, String observacao) {
    }

    protected PrestacaoContas() {
    }

    /** @param documentos código e nome de cada documento que a lista pede no momento da criação */
    public PrestacaoContas(int exercicio, UnidadeGestora ug, LocalDate prazo, Map<String, String> documentos) {
        if (exercicio < 2000 || exercicio > LocalDate.now().getYear()) {
            throw new RegraNegocioException("Informe um exercício até " + LocalDate.now().getYear() + ".");
        }
        this.exercicio = exercicio;
        this.unidadeGestora = ug;
        this.prazo = prazo;
        documentos.forEach((codigo, nome) -> itens.add(new ItemPrestacao(this, codigo, nome)));
    }

    public void alterar(ProcessoTce processo, Dados d) {
        if (d.prazo() == null) {
            throw new RegraNegocioException("Informe o prazo de entrega.");
        }
        if (d.prazo().getYear() < exercicio) {
            throw new RegraNegocioException("O prazo de entrega não pode ser antes do exercício.");
        }
        this.prazo = d.prazo();
        this.processo = processo;
        this.responsavel = Textos.opcional(d.responsavel(), 150, "O responsável");
        this.observacao = Textos.opcional(d.observacao(), 2000, "A observação");
    }

    /** Documento que só esta prestação pede; o que vale para todas fica na lista em Tabelas. */
    public ItemPrestacao incluirItem(String nome) {
        exigirEmPreparacao();
        String n = Textos.obrigatorio(nome, 300, "O documento");
        if (itens.stream().anyMatch(i -> i.getNome().equalsIgnoreCase(n))) {
            throw new RegraNegocioException("Este documento já está na lista.");
        }
        ItemPrestacao item = new ItemPrestacao(this, null, n);
        itens.add(item);
        return item;
    }

    public void excluirItem(ItemPrestacao item) {
        exigirEmPreparacao();
        itens.remove(item);
    }

    /** @param exigeCompleta se todos os documentos precisam estar prontos ou marcados como não se aplica */
    public void enviar(LocalDate data, String protocolo, boolean exigeCompleta) {
        exigirEmPreparacao();
        if (data == null) {
            throw new RegraNegocioException("Informe a data do envio.");
        }
        if (data.isAfter(LocalDate.now())) {
            throw new RegraNegocioException("A data do envio não pode ser futura.");
        }
        if (data.getYear() < exercicio) {
            throw new RegraNegocioException("A data do envio não pode ser antes do exercício.");
        }
        String p = Textos.obrigatorio(protocolo, 200, "O protocolo ou o recibo do envio");
        long faltam = itens.stream().filter(i -> !i.getSituacao().resolvido()).count();
        if (exigeCompleta && faltam > 0) {
            throw new RegraNegocioException(faltam == 1 ? "Falta 1 documento. Marque-o como pronto ou como não se aplica."
                    : "Faltam " + faltam + " documentos. Marque cada um como pronto ou como não se aplica.");
        }
        this.enviadaEm = data;
        this.protocolo = p;
    }

    public void reabrir(String motivo) {
        if (enviadaEm == null) {
            throw new RegraNegocioException("Esta prestação de contas ainda está em preparação.");
        }
        this.motivoReabertura = Textos.obrigatorio(motivo, 2000, "O motivo da reabertura");
        this.enviadaEm = null;
        this.protocolo = null;
    }

    public void exigirEmPreparacao() {
        if (enviadaEm != null) {
            throw new RegraNegocioException("A prestação de contas já foi enviada. Reabra-a para mudar os documentos.");
        }
    }

    public int getExercicio() { return exercicio; }
    public UnidadeGestora getUnidadeGestora() { return unidadeGestora; }
    public LocalDate getPrazo() { return prazo; }
    public ProcessoTce getProcesso() { return processo; }
    public String getResponsavel() { return responsavel; }
    public String getObservacao() { return observacao; }
    public LocalDate getEnviadaEm() { return enviadaEm; }
    public String getProtocolo() { return protocolo; }
    public String getMotivoReabertura() { return motivoReabertura; }
    public List<ItemPrestacao> getItens() { return itens; }
}

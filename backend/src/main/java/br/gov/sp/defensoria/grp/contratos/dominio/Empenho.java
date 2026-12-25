package br.gov.sp.defensoria.grp.contratos.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.TreeMap;

/** Nota de empenho do contrato ou da despesa sem contrato (aba "Empenhos"), com a programação mensal. */
@Entity
@Table(schema = "contratos", name = "empenho")
public class Empenho extends EntidadeAuditavel {

    /** Contrato ou despesa sem contrato de onde vem o empenho (só um dos dois). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "contrato_id", updatable = false)
    private Contrato contrato;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "despesa_id", updatable = false)
    private DespesaSemContrato despesa;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_gestora_id")
    private UnidadeGestora unidadeGestora;

    @Column(nullable = false)
    private short ano;

    @Column(nullable = false, length = 20)
    private String numero;

    @Column(name = "data_emissao", nullable = false)
    private LocalDate dataEmissao;

    /** Dotação da LOA (módulo de Orçamento). */
    @Column(name = "dotacao_id", nullable = false)
    private Long dotacaoId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fornecedor_id")
    private Fornecedor fornecedor;

    @Column(length = 30)
    private String processo;

    @Column(name = "nota_reserva", length = 30)
    private String notaReserva;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Column(length = 2000)
    private String observacao;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(schema = "contratos", name = "empenho_mes", joinColumns = @JoinColumn(name = "empenho_id"))
    @MapKeyColumn(name = "mes")
    @Column(name = "valor", nullable = false, precision = 15, scale = 2)
    private Map<Short, BigDecimal> meses = new TreeMap<>();

    public record Dados(UnidadeGestora unidadeGestora, int ano, String numero, LocalDate dataEmissao, Long dotacaoId,
                        Fornecedor fornecedor, String processo, String notaReserva, Map<Integer, BigDecimal> meses,
                        String observacao) {
    }

    protected Empenho() {
    }

    public Empenho(ProcessoFinanceiro origem, Dados d) {
        switch (origem) {
            case Contrato c -> this.contrato = c;
            case DespesaSemContrato ds -> this.despesa = ds;
            default -> throw new IllegalArgumentException("Origem de empenho desconhecida");
        }
        definir(d);
    }

    public void alterar(Dados d) {
        definir(d);
    }

    private void definir(Dados d) {
        if (!getOrigem().getFornecedores().contains(d.fornecedor())) {
            throw new RegraNegocioException("O fornecedor do empenho precisa ser um dos fornecedores do "
                    + (contrato != null ? "contrato." : "processo."));
        }
        if (d.dataEmissao().getYear() != d.ano()) {
            throw new RegraNegocioException("A data de emissão precisa ser do mesmo ano do empenho.");
        }
        Map<Short, BigDecimal> novos = validarMeses(d.meses());
        this.unidadeGestora = d.unidadeGestora();
        this.ano = (short) d.ano();
        this.numero = d.numero().trim().toUpperCase();
        this.dataEmissao = d.dataEmissao();
        this.dotacaoId = d.dotacaoId();
        this.fornecedor = d.fornecedor();
        this.processo = Fornecedor.vazioComoNulo(d.processo());
        this.notaReserva = Fornecedor.vazioComoNulo(d.notaReserva());
        this.observacao = Fornecedor.vazioComoNulo(d.observacao());
        this.meses.clear();
        this.meses.putAll(novos);
        somarMeses();
    }

    /** Meses com valor, sem os zerados; recusa mês inválido, valor negativo e programação vazia. */
    static Map<Short, BigDecimal> validarMeses(Map<Integer, BigDecimal> meses) {
        Map<Short, BigDecimal> validos = new TreeMap<>();
        for (var e : meses.entrySet()) {
            if (e.getKey() < 1 || e.getKey() > 12) {
                throw new RegraNegocioException("Mês inválido na programação.");
            }
            BigDecimal v = e.getValue() == null ? BigDecimal.ZERO : e.getValue();
            if (v.signum() < 0) {
                throw new RegraNegocioException("A programação mensal não pode ter valor negativo.");
            }
            if (v.signum() > 0) {
                validos.put(e.getKey().shortValue(), v);
            }
        }
        if (validos.isEmpty()) {
            throw new RegraNegocioException("Informe a programação: o valor de ao menos um mês.");
        }
        return validos;
    }

    private void somarMeses() {
        this.valor = meses.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Reforço soma nos meses do movimento; anulação tira deles. */
    public void aplicar(MovimentoExecucao m) {
        boolean reforco = m.getTipo() == MovimentoExecucao.Tipo.REFORCO;
        m.getMeses().forEach((mes, v) -> {
            BigDecimal novo = programadoNoMes(mes).add(reforco ? v : v.negate());
            if (novo.signum() == 0) {
                meses.remove(mes);
            } else {
                meses.put(mes, novo);
            }
        });
        somarMeses();
    }

    /** Valor programado no mês (zero se não houver). */
    public BigDecimal programadoNoMes(int mes) {
        return meses.getOrDefault((short) mes, BigDecimal.ZERO);
    }

    /** Número no formato do sistema atual: 2026NE00012. */
    public String numeroFormatado() {
        return ano + "NE" + numero;
    }

    public Contrato getContrato() { return contrato; }
    public DespesaSemContrato getDespesa() { return despesa; }
    public ProcessoFinanceiro getOrigem() { return contrato != null ? contrato : despesa; }
    public UnidadeGestora getUnidadeGestora() { return unidadeGestora; }
    public short getAno() { return ano; }
    public String getNumero() { return numero; }
    public LocalDate getDataEmissao() { return dataEmissao; }
    public Long getDotacaoId() { return dotacaoId; }
    public Fornecedor getFornecedor() { return fornecedor; }
    public String getProcesso() { return processo; }
    public String getNotaReserva() { return notaReserva; }
    public BigDecimal getValor() { return valor; }
    public String getObservacao() { return observacao; }
    public Map<Short, BigDecimal> getMeses() { return meses; }
}

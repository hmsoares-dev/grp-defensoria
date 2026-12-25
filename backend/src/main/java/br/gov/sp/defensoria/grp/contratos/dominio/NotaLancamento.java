package br.gov.sp.defensoria.grp.contratos.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Nota de lançamento (liquidação) de um empenho, num mês da programação. */
@Entity
@Table(schema = "contratos", name = "nota_lancamento")
public class NotaLancamento extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empenho_id", updatable = false)
    private Empenho empenho;

    /** Fatura atestada que a nota liquida. Vazio nas anteriores à V46 e nas que a regra ou o Administrador Geral dispensam. */
    @Column(name = "ateste_id")
    private Long atesteId;

    @Column(nullable = false)
    private short ano;

    @Column(nullable = false, length = 20)
    private String numero;

    @Column(name = "data_lancamento", nullable = false)
    private LocalDate data;

    @Column(name = "mes_referencia", nullable = false)
    private short mesReferencia;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Column(length = 2000)
    private String observacao;

    public record Dados(int ano, String numero, LocalDate data, int mesReferencia, BigDecimal valor,
                        String observacao, Long atesteId) {
    }

    protected NotaLancamento() {
    }

    public NotaLancamento(Empenho empenho, Dados d) {
        this.empenho = empenho;
        definir(d);
    }

    public void alterar(Dados d) {
        definir(d);
    }

    /** Liga a nota à fatura atestada depois, ou desliga (null) quando o ateste é excluído. */
    public void ligarAteste(Long atesteId) {
        this.atesteId = atesteId;
    }

    /** Estorno, no todo ou em parte: diminui o valor vigente. */
    public void aplicar(MovimentoExecucao m) {
        this.valor = valor.subtract(m.getValor());
    }

    private void definir(Dados d) {
        if (empenho.programadoNoMes(d.mesReferencia()).signum() == 0) {
            throw new RegraNegocioException("O empenho não tem valor programado nesse mês.");
        }
        if (d.data().isBefore(empenho.getDataEmissao())) {
            throw new RegraNegocioException("A nota de lançamento não pode ser anterior ao empenho.");
        }
        this.atesteId = d.atesteId();
        this.ano = (short) d.ano();
        this.numero = d.numero().trim().toUpperCase();
        this.data = d.data();
        this.mesReferencia = (short) d.mesReferencia();
        this.valor = d.valor();
        this.observacao = Fornecedor.vazioComoNulo(d.observacao());
    }

    /** Número no formato do sistema atual: 2026NL00034. */
    public String numeroFormatado() {
        return ano + "NL" + numero;
    }

    public Empenho getEmpenho() { return empenho; }
    public Long getAtesteId() { return atesteId; }
    public short getAno() { return ano; }
    public String getNumero() { return numero; }
    public LocalDate getData() { return data; }
    public short getMesReferencia() { return mesReferencia; }
    public BigDecimal getValor() { return valor; }
    public String getObservacao() { return observacao; }
}

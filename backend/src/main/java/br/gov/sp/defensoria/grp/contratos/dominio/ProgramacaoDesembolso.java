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

/** Programação de desembolso (PD) de uma nota de lançamento. */
@Entity
@Table(schema = "contratos", name = "programacao_desembolso")
public class ProgramacaoDesembolso extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "nota_lancamento_id", updatable = false)
    private NotaLancamento notaLancamento;

    @Column(nullable = false)
    private short ano;

    @Column(nullable = false, length = 20)
    private String numero;

    @Column(name = "data_programacao", nullable = false)
    private LocalDate data;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Column(length = 2000)
    private String observacao;

    public record Dados(int ano, String numero, LocalDate data, BigDecimal valor, String observacao) {
    }

    protected ProgramacaoDesembolso() {
    }

    public ProgramacaoDesembolso(NotaLancamento notaLancamento, Dados d) {
        this.notaLancamento = notaLancamento;
        definir(d);
    }

    public void alterar(Dados d) {
        definir(d);
    }

    /** Cancelamento, no todo ou em parte: diminui o valor vigente. */
    public void aplicar(MovimentoExecucao m) {
        this.valor = valor.subtract(m.getValor());
    }

    private void definir(Dados d) {
        if (d.data().isBefore(notaLancamento.getData())) {
            throw new RegraNegocioException("A programação de desembolso não pode ser anterior à nota de lançamento.");
        }
        this.ano = (short) d.ano();
        this.numero = d.numero().trim().toUpperCase();
        this.data = d.data();
        this.valor = d.valor();
        this.observacao = Fornecedor.vazioComoNulo(d.observacao());
    }

    /** Número no formato do sistema atual: 2026PD00056. */
    public String numeroFormatado() {
        return ano + "PD" + numero;
    }

    public NotaLancamento getNotaLancamento() { return notaLancamento; }
    public short getAno() { return ano; }
    public String getNumero() { return numero; }
    public LocalDate getData() { return data; }
    public BigDecimal getValor() { return valor; }
    public String getObservacao() { return observacao; }
}

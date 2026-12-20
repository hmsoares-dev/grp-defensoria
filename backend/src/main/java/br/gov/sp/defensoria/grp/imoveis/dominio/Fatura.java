package br.gov.sp.defensoria.grp.imoveis.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

/** Fatura mensal de uma conta de consumo (competência = mês de consumo). */
@Entity
@Table(schema = "imoveis", name = "fatura")
public class Fatura extends EntidadeAuditavel {

    public record Dados(Integer ano, Integer mes, LocalDate vencimento, BigDecimal valor, BigDecimal consumo,
                        String numeroDocumento, LocalDate dataPagamento, String observacao) {
    }

    @Column(name = "servico_id", nullable = false, updatable = false)
    private Long servicoId;

    @Column(nullable = false)
    private short ano;

    @Column(nullable = false)
    private short mes;

    private LocalDate vencimento;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Column(precision = 15, scale = 3)
    private BigDecimal consumo;

    @Column(name = "numero_documento", length = 50)
    private String numeroDocumento;

    @Column(name = "data_pagamento")
    private LocalDate dataPagamento;

    @Column(length = 1000)
    private String observacao;

    protected Fatura() {
    }

    public Fatura(Long servicoId) {
        this.servicoId = servicoId;
    }

    public void alterar(Dados d, LocalDate hoje) {
        int a = Textos.exigir(d.ano(), "O ano da competência");
        int m = Textos.exigir(d.mes(), "O mês da competência");
        if (a < 2000 || a > 2100 || m < 1 || m > 12) {
            throw new RegraNegocioException("Competência inválida.");
        }
        if (YearMonth.of(a, m).isAfter(YearMonth.from(hoje))) {
            throw new RegraNegocioException("A competência não pode ser futura.");
        }
        this.ano = (short) a;
        this.mes = (short) m;
        this.vencimento = d.vencimento();
        this.valor = Textos.naoNegativo(Textos.exigir(d.valor(), "O valor"), "O valor");
        this.consumo = Textos.naoNegativo(d.consumo(), "O consumo");
        this.numeroDocumento = Textos.opcional(d.numeroDocumento(), 50, "O nº do documento");
        this.dataPagamento = d.dataPagamento();
        if (dataPagamento != null && dataPagamento.isAfter(hoje)) {
            throw new RegraNegocioException("A data de pagamento não pode ser futura.");
        }
        this.observacao = Textos.opcional(d.observacao(), 1000, "A observação");
    }

    public Long getServicoId() {
        return servicoId;
    }

    public int getAno() {
        return ano;
    }

    public int getMes() {
        return mes;
    }

    public LocalDate getVencimento() {
        return vencimento;
    }

    public BigDecimal getValor() {
        return valor;
    }

    public BigDecimal getConsumo() {
        return consumo;
    }

    public String getNumeroDocumento() {
        return numeroDocumento;
    }

    public LocalDate getDataPagamento() {
        return dataPagamento;
    }

    public String getObservacao() {
        return observacao;
    }
}

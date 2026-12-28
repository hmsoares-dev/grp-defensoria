package br.gov.sp.defensoria.grp.portal.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.YearMonth;

/** Período, em meses de referência, em que um contrato pede um tipo de documento. Sem fim, vale daqui em diante. */
@Entity
@Table(schema = "portal", name = "documento_contrato")
public class DocumentoContrato extends EntidadeAuditavel {

    @Column(name = "contrato_id", nullable = false, updatable = false)
    private Long contratoId;

    @Column(name = "documento_codigo", nullable = false, updatable = false, length = 30)
    private String documentoCodigo;

    /** Sempre dia 1, como o fim. */
    @Column(nullable = false, updatable = false)
    private LocalDate inicio;

    private LocalDate fim;

    protected DocumentoContrato() {
    }

    public DocumentoContrato(Long contratoId, String documentoCodigo, YearMonth inicio) {
        this.contratoId = contratoId;
        this.documentoCodigo = documentoCodigo;
        this.inicio = inicio.atDay(1);
    }

    public void encerrar(YearMonth ultimoMes) {
        this.fim = ultimoMes.atDay(1);
    }

    public boolean valeEm(YearMonth mes) {
        return !mes.isBefore(getInicio()) && (fim == null || !mes.isAfter(getFim()));
    }

    /** Se um período sem fim, começando no mês, passaria por cima deste. */
    public boolean conflitaDesde(YearMonth mes) {
        return fim == null || !getFim().isBefore(mes);
    }

    public Long getContratoId() { return contratoId; }
    public String getDocumentoCodigo() { return documentoCodigo; }
    public YearMonth getInicio() { return YearMonth.from(inicio); }
    public YearMonth getFim() { return fim == null ? null : YearMonth.from(fim); }
}

package br.gov.sp.defensoria.grp.licitacoes.dominio;

import br.gov.sp.defensoria.grp.comum.Documento;
import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.FonteCotacao;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Um preço coletado na pesquisa de preços (art. 23 da Lei 14.133/2021; IN SEGES 65/2021, art. 5º). */
@Entity
@Table(schema = "licitacoes", name = "cotacao")
public class Cotacao extends EntidadeAuditavel {

    public record Dados(FonteCotacao fonte, String origem, String documento, LocalDate dataCotacao,
                        BigDecimal valorUnitario, String referencia, Boolean descartada, String motivoDescarte) {
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "processo_item_id")
    private ItemProcesso item;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private FonteCotacao fonte;

    @Column(nullable = false, length = 300)
    private String origem;

    @Column(length = 14)
    private String documento;

    @Column(name = "data_cotacao", nullable = false)
    private LocalDate dataCotacao;

    @Column(name = "valor_unitario", nullable = false, precision = 17, scale = 4)
    private BigDecimal valorUnitario;

    @Column(length = 512)
    private String referencia;

    @Column(nullable = false)
    private boolean descartada;

    @Column(name = "motivo_descarte", length = 500)
    private String motivoDescarte;

    protected Cotacao() {
    }

    Cotacao(ItemProcesso item) {
        this.item = item;
    }

    void alterar(Dados d, LocalDate hoje) {
        this.fonte = Textos.exigir(d.fonte(), "A fonte do preço");
        this.origem = Textos.obrigatorio(d.origem(), 300, "De onde veio o preço (fornecedor, órgão, site...)");
        String informado = Textos.opcional(d.documento(), 18, "O CNPJ/CPF");
        String doc = informado == null ? null : Documento.somenteAlfanumericos(informado);
        if (doc != null && !Documento.cpfValido(doc) && !Documento.cnpjValido(doc)) {
            throw new RegraNegocioException("CNPJ ou CPF inválido. O CNPJ tem 14 posições (as 12 primeiras aceitam letras) "
                    + "e o CPF tem 11 números.");
        }
        this.documento = doc;
        this.dataCotacao = Textos.exigir(d.dataCotacao(), "A data do preço");
        if (dataCotacao.isAfter(hoje)) {
            throw new RegraNegocioException("A data do preço não pode ser futura.");
        }
        this.valorUnitario = Textos.positivo(d.valorUnitario(), "O valor unitário");
        this.referencia = Textos.opcional(d.referencia(), 512, "A referência (link, nº do contrato, nota fiscal)");
        this.descartada = Boolean.TRUE.equals(d.descartada());
        this.motivoDescarte = descartada ? Textos.obrigatorio(d.motivoDescarte(), 500, "O motivo de desconsiderar o preço") : null;
    }

    /** Se o preço está velho para a fonte. @param mesesValidade o que a regra da fonte manda na data de referência */
    public boolean antiga(LocalDate referencia, int mesesValidade) {
        return dataCotacao.plusMonths(mesesValidade).isBefore(referencia);
    }

    public ItemProcesso getItem() {
        return item;
    }

    public FonteCotacao getFonte() {
        return fonte;
    }

    public String getOrigem() {
        return origem;
    }

    public String getDocumento() {
        return documento;
    }

    public LocalDate getDataCotacao() {
        return dataCotacao;
    }

    public BigDecimal getValorUnitario() {
        return valorUnitario;
    }

    public String getReferencia() {
        return referencia;
    }

    public boolean isDescartada() {
        return descartada;
    }

    public String getMotivoDescarte() {
        return motivoDescarte;
    }
}

package br.gov.sp.defensoria.grp.obras.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;

/**
 * Recebimento da obra (Lei 14.133/2021, art. 140): o provisório pelo fiscal, quando a contratada comunica o término;
 * o definitivo por servidor ou comissão, depois de conferir que o contrato foi cumprido. Cada um com termo detalhado.
 */
@Entity
@Table(schema = "obras", name = "recebimento")
public class Recebimento extends EntidadeAuditavel {

    public enum Tipo { PROVISORIO, DEFINITIVO }

    /**
     * Regras do dia do recebimento (Tabelas, Regras do sistema).
     *
     * @param prazoDefinitivoDias prazo usual para o definitivo quando o contrato não diz outro
     * @param garantiaMinimaAnos garantia mínima de solidez e segurança da obra (art. 140, § 6º)
     */
    public record Limites(int prazoDefinitivoDias, int garantiaMinimaAnos) {
    }

    @Column(name = "obra_id", nullable = false, updatable = false)
    private Long obraId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private Tipo tipo;

    @Column(name = "data_comunicacao")
    private LocalDate dataComunicacao;

    @Column(name = "data_recebimento", nullable = false)
    private LocalDate dataRecebimento;

    @Column(nullable = false, length = 500)
    private String responsaveis;

    @Column(length = 4000)
    private String observacao;

    @Column(name = "prazo_definitivo_dias")
    private Integer prazoDefinitivoDias;

    @Column(name = "garantia_anos")
    private Integer garantiaAnos;

    protected Recebimento() {
    }

    public Recebimento(Long obraId, Tipo tipo) {
        this.obraId = obraId;
        this.tipo = tipo;
    }

    private static String texto(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    public void alterar(LocalDate dataComunicacao, LocalDate dataRecebimento, String responsaveis, String observacao,
                        Integer prazoDefinitivoDias, Integer garantiaAnos, Limites limites) {
        if (dataRecebimento == null) {
            throw new RegraNegocioException("Informe a data do recebimento.");
        }
        if (dataRecebimento.isAfter(LocalDate.now())) {
            throw new RegraNegocioException("A data do recebimento não pode ser futura.");
        }
        String resp = texto(responsaveis);
        if (resp == null) {
            throw new RegraNegocioException(tipo == Tipo.PROVISORIO
                    ? "Informe quem recebeu a obra (o fiscal do contrato)."
                    : "Informe quem recebeu a obra (servidor ou comissão designada).");
        }
        if (resp.length() > 500) {
            throw new RegraNegocioException("Os responsáveis têm no máximo 500 caracteres.");
        }
        String obs = texto(observacao);
        if (obs != null && obs.length() > 4000) {
            throw new RegraNegocioException("A observação tem no máximo 4.000 caracteres.");
        }
        if (tipo == Tipo.PROVISORIO) {
            if (dataComunicacao != null && dataComunicacao.isAfter(dataRecebimento)) {
                throw new RegraNegocioException("A comunicação do término não pode ser depois do recebimento provisório.");
            }
            if (prazoDefinitivoDias != null && prazoDefinitivoDias <= 0) {
                throw new RegraNegocioException("O prazo para o recebimento definitivo deve ser maior que zero.");
            }
            this.dataComunicacao = dataComunicacao;
            this.prazoDefinitivoDias = prazoDefinitivoDias == null ? limites.prazoDefinitivoDias() : prazoDefinitivoDias;
            this.garantiaAnos = null;
        } else {
            int anos = garantiaAnos == null ? limites.garantiaMinimaAnos() : garantiaAnos;
            if (anos < limites.garantiaMinimaAnos()) {
                throw new RegraNegocioException("A garantia da obra é de no mínimo " + limites.garantiaMinimaAnos() + " anos (Lei 14.133/2021, art. 140, § 6º).");
            }
            this.dataComunicacao = null;
            this.prazoDefinitivoDias = null;
            this.garantiaAnos = anos;
        }
        this.dataRecebimento = dataRecebimento;
        this.responsaveis = resp;
        this.observacao = obs;
    }

    /** Provisório: data limite para o definitivo. */
    public LocalDate prazoDefinitivo() {
        return tipo == Tipo.PROVISORIO ? dataRecebimento.plusDays(prazoDefinitivoDias) : null;
    }

    /** Definitivo: fim da garantia de solidez e segurança. */
    public LocalDate garantiaAte() {
        return tipo == Tipo.DEFINITIVO ? dataRecebimento.plusYears(garantiaAnos) : null;
    }

    public Long getObraId() {
        return obraId;
    }

    public Tipo getTipo() {
        return tipo;
    }

    public LocalDate getDataComunicacao() {
        return dataComunicacao;
    }

    public LocalDate getDataRecebimento() {
        return dataRecebimento;
    }

    public String getResponsaveis() {
        return responsaveis;
    }

    public String getObservacao() {
        return observacao;
    }

    public Integer getPrazoDefinitivoDias() {
        return prazoDefinitivoDias;
    }

    public Integer getGarantiaAnos() {
        return garantiaAnos;
    }
}

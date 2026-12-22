package br.gov.sp.defensoria.grp.licitacoes.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Acompanhamento do DFD: anotação de uma pessoa ou registro automático (envio e análise). */
@Entity
@Table(schema = "licitacoes", name = "demanda_acompanhamento")
public class AcompanhamentoDemanda extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "demanda_id")
    private Demanda demanda;

    @Column(nullable = false, length = 1200)
    private String texto;

    protected AcompanhamentoDemanda() {
    }

    AcompanhamentoDemanda(Demanda demanda, String texto) {
        this.demanda = demanda;
        this.texto = texto;
    }

    public Demanda getDemanda() {
        return demanda;
    }

    public String getTexto() {
        return texto;
    }
}

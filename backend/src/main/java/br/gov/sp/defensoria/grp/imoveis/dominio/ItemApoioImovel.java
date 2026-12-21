package br.gov.sp.defensoria.grp.imoveis.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** Item de uma tabela de apoio do módulo de Imóveis (regional, característica, categoria de gasto...). */
@Entity
@Table(schema = "imoveis", name = "item_apoio")
public class ItemApoioImovel extends EntidadeAuditavel {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 30)
    private TipoApoio tipo;

    @Column(length = 30, updatable = false)
    private String codigo;

    @Column(nullable = false, length = 150)
    private String descricao;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_resposta", length = 10)
    private TipoResposta tipoResposta;

    @Column(name = "unidade_medida", length = 20)
    private String unidadeMedida;

    /** Só nos tipos de imóvel: funciona como próprio, cedido ou alugado (decide campos e avisos). */
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Ocupacao natureza;

    @Column(nullable = false)
    private boolean ativo = true;

    protected ItemApoioImovel() {
    }

    public ItemApoioImovel(TipoApoio tipo) {
        this.tipo = Textos.exigir(tipo, "O tipo da tabela");
    }

    public void alterar(String descricao, TipoResposta tipoResposta, String unidadeMedida, Ocupacao natureza,
                        boolean ativo) {
        this.descricao = Textos.obrigatorio(descricao, 150, "A descrição");
        if (tipo == TipoApoio.CARACTERISTICA) {
            this.tipoResposta = Textos.exigir(tipoResposta, "O tipo de resposta");
        } else {
            this.tipoResposta = null;
        }
        this.unidadeMedida = tipo == TipoApoio.CARACTERISTICA || tipo == TipoApoio.TIPO_SERVICO
                ? Textos.opcional(unidadeMedida, 20, "A unidade de medida") : null;
        if (tipo == TipoApoio.TIPO_IMOVEL) {
            Ocupacao n = Textos.exigir(natureza, "Como o tipo funciona (próprio, cedido ou alugado)");
            if (codigo != null && this.natureza != null && n != this.natureza) {
                throw new RegraNegocioException("“" + this.descricao + "” é usado pelo sistema: só a descrição pode mudar.");
            }
            this.natureza = n;
        } else {
            this.natureza = null;
        }
        if (!ativo && codigo != null) {
            throw new RegraNegocioException("“" + this.descricao + "” é usado pelo sistema e não pode ser desativado.");
        }
        this.ativo = ativo;
    }

    public TipoApoio getTipo() {
        return tipo;
    }

    public String getCodigo() {
        return codigo;
    }

    public String getDescricao() {
        return descricao;
    }

    public TipoResposta getTipoResposta() {
        return tipoResposta;
    }

    public String getUnidadeMedida() {
        return unidadeMedida;
    }

    public Ocupacao getNatureza() {
        return natureza;
    }

    public boolean isAtivo() {
        return ativo;
    }
}

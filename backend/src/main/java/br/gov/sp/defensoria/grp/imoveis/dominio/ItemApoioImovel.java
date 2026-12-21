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

    @Column(nullable = false)
    private boolean ativo = true;

    protected ItemApoioImovel() {
    }

    public ItemApoioImovel(TipoApoio tipo) {
        this.tipo = Textos.exigir(tipo, "O tipo da tabela");
    }

    public void alterar(String descricao, TipoResposta tipoResposta, String unidadeMedida, boolean ativo) {
        this.descricao = Textos.obrigatorio(descricao, 150, "A descrição");
        if (tipo == TipoApoio.CARACTERISTICA) {
            this.tipoResposta = Textos.exigir(tipoResposta, "O tipo de resposta");
        } else {
            this.tipoResposta = null;
        }
        this.unidadeMedida = tipo == TipoApoio.CARACTERISTICA || tipo == TipoApoio.TIPO_SERVICO
                ? Textos.opcional(unidadeMedida, 20, "A unidade de medida") : null;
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

    public boolean isAtivo() {
        return ativo;
    }
}

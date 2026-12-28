package br.gov.sp.defensoria.grp.frota.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.Formula;

/** Unidade da Defensoria (fiscal dos serviços) e os serviços de transporte de que dispõe. */
@Entity
@Table(schema = "frota", name = "unidade")
public class Unidade extends EntidadeAuditavel {

    /** Unidade no cadastro da Defensoria, de onde vêm o nome, a sigla, a Regional e o endereço. */
    @Column(name = "unidade_defensoria_id", nullable = false, updatable = false)
    private Long unidadeDefensoriaId;

    @Formula("(SELECT a.nome FROM unidades.unidade_atual a WHERE a.id = unidade_defensoria_id)")
    private String nome;

    @Formula("(SELECT a.sigla FROM unidades.unidade_atual a WHERE a.id = unidade_defensoria_id)")
    private String sigla;

    @Formula("(SELECT a.nome FROM unidades.unidade_atual a WHERE a.id = unidades.regional_de(unidade_defensoria_id))")
    private String regional;

    @Formula("(SELECT a.endereco FROM unidades.unidade_atual a WHERE a.id = unidade_defensoria_id)")
    private String endereco;

    @Column(nullable = false)
    private boolean ativa = true;

    @Column(name = "usa_veiculo_proprio", nullable = false)
    private boolean usaVeiculoProprio;

    @Column(name = "usa_locacao", nullable = false)
    private boolean usaLocacao;

    @Column(name = "usa_aplicativo", nullable = false)
    private boolean usaAplicativo;

    @Column(name = "usa_combustivel", nullable = false)
    private boolean usaCombustivel;

    protected Unidade() {
    }

    public Unidade(Long unidadeDefensoriaId) {
        this.unidadeDefensoriaId = unidadeDefensoriaId;
    }

    public void alterar(boolean ativa, boolean veiculoProprio, boolean locacao, boolean aplicativo, boolean combustivel) {
        this.ativa = ativa;
        this.usaVeiculoProprio = veiculoProprio;
        this.usaLocacao = locacao;
        this.usaAplicativo = aplicativo;
        this.usaCombustivel = combustivel;
    }

    /** A unidade dispõe do serviço do atestado? */
    public boolean dispoe(TipoAtestado tipo) {
        return switch (tipo) {
            case LOCACAO -> usaLocacao;
            case APLICATIVO -> usaAplicativo;
            case COMBUSTIVEL -> usaCombustivel;
        };
    }

    public Long getUnidadeDefensoriaId() {
        return unidadeDefensoriaId;
    }

    public String getNome() {
        return nome;
    }

    public String getSigla() {
        return sigla;
    }

    public String getRegional() {
        return regional;
    }

    public String getEndereco() {
        return endereco;
    }

    public boolean isAtiva() {
        return ativa;
    }

    public boolean isUsaVeiculoProprio() {
        return usaVeiculoProprio;
    }

    public boolean isUsaLocacao() {
        return usaLocacao;
    }

    public boolean isUsaAplicativo() {
        return usaAplicativo;
    }

    public boolean isUsaCombustivel() {
        return usaCombustivel;
    }
}

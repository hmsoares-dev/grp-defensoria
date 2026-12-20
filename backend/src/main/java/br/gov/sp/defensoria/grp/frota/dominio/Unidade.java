package br.gov.sp.defensoria.grp.frota.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Unidade da Defensoria (fiscal dos serviços) e os serviços de transporte de que dispõe. */
@Entity
@Table(schema = "frota", name = "unidade")
public class Unidade extends EntidadeAuditavel {

    @Column(nullable = false, length = 150)
    private String nome;

    @Column(length = 20)
    private String sigla;

    @Column(length = 100)
    private String regional;

    @Column(length = 300)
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

    public void alterar(String nome, String sigla, String regional, String endereco, boolean ativa,
                        boolean veiculoProprio, boolean locacao, boolean aplicativo, boolean combustivel) {
        this.nome = Textos.obrigatorio(nome, 150, "O nome da unidade");
        this.sigla = Textos.opcional(sigla, 20, "A sigla");
        this.regional = Textos.opcional(regional, 100, "A regional");
        this.endereco = Textos.opcional(endereco, 300, "O endereço");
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

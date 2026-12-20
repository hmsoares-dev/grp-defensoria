package br.gov.sp.defensoria.grp.frota.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Year;

/** Veículo próprio ou locado, lotado em uma Unidade. */
@Entity
@Table(schema = "frota", name = "veiculo")
public class Veiculo extends EntidadeAuditavel {

    public enum Propriedade { PROPRIO, LOCADO }

    public enum Combustivel { FLEX, GASOLINA, ETANOL, DIESEL, ELETRICO, HIBRIDO }

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Propriedade propriedade;

    @Column(nullable = false, length = 7)
    private String placa;

    @Column(length = 20)
    private String prefixo;

    @Column(name = "marca_modelo", nullable = false, length = 100)
    private String marcaModelo;

    @Column(name = "ano_fabricacao")
    private Short anoFabricacao;

    @Column(name = "ano_modelo")
    private Short anoModelo;

    @Column(length = 30)
    private String cor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Combustivel combustivel;

    @Column(length = 11)
    private String renavam;

    @Column(name = "unidade_id", nullable = false)
    private Long unidadeId;

    @Column(name = "locadora_id")
    private Long locadoraId;

    @Column(name = "valor_mensal", precision = 17, scale = 2)
    private BigDecimal valorMensal;

    @Column(name = "com_motorista", nullable = false)
    private boolean comMotorista;

    @Column(name = "cartao_combustivel", length = 40)
    private String cartaoCombustivel;

    @Column(name = "km_atual")
    private Integer kmAtual;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(length = 1000)
    private String observacao;

    /** Placa no padrão antigo (ABC1234) ou Mercosul (ABC1D23), sem hífen. */
    public static String normalizarPlaca(String placa) {
        String p = placa == null ? "" : placa.replaceAll("[\\s\\-]", "").toUpperCase();
        if (!p.matches("[A-Z]{3}[0-9][A-Z0-9][0-9]{2}")) {
            throw new RegraNegocioException("Placa inválida. Use o formato ABC1234 ou ABC1D23.");
        }
        return p;
    }

    public void alterar(Propriedade propriedade, String placa, String prefixo, String marcaModelo,
                        Integer anoFabricacao, Integer anoModelo, String cor, Combustivel combustivel, String renavam,
                        Long unidadeId, Long locadoraId, BigDecimal valorMensal, boolean comMotorista,
                        String cartaoCombustivel, Integer kmAtual, boolean ativo, String observacao) {
        if (propriedade == null) {
            throw new RegraNegocioException("Informe se o veículo é próprio ou locado.");
        }
        if (combustivel == null) {
            throw new RegraNegocioException("Informe o combustível do veículo.");
        }
        if (unidadeId == null) {
            throw new RegraNegocioException("Informe a unidade onde o veículo está lotado.");
        }
        int limite = Year.now().getValue() + 1;
        if ((anoFabricacao != null && (anoFabricacao < 1950 || anoFabricacao > limite))
                || (anoModelo != null && (anoModelo < 1950 || anoModelo > limite + 1))) {
            throw new RegraNegocioException("Ano de fabricação ou modelo inválido.");
        }
        if (anoFabricacao != null && anoModelo != null && anoModelo < anoFabricacao) {
            throw new RegraNegocioException("O ano do modelo não pode ser anterior ao de fabricação.");
        }
        if (kmAtual != null && kmAtual < 0) {
            throw new RegraNegocioException("A quilometragem não pode ser negativa.");
        }
        String ren = renavam == null ? null : renavam.replaceAll("\\D", "");
        if (ren != null && ren.isEmpty()) {
            ren = null;
        }
        if (ren != null && ren.length() != 11) {
            throw new RegraNegocioException("O RENAVAM tem 11 números.");
        }
        if (propriedade == Propriedade.PROPRIO) {
            locadoraId = null;
            valorMensal = null;
        } else {
            if (locadoraId == null) {
                throw new RegraNegocioException("Informe a locadora do veículo locado.");
            }
            if (valorMensal != null && valorMensal.signum() < 0) {
                throw new RegraNegocioException("O valor mensal da locação não pode ser negativo.");
            }
        }
        this.propriedade = propriedade;
        this.placa = normalizarPlaca(placa);
        this.prefixo = Textos.opcional(prefixo, 20, "O prefixo");
        this.marcaModelo = Textos.obrigatorio(marcaModelo, 100, "A marca/modelo");
        this.anoFabricacao = anoFabricacao == null ? null : anoFabricacao.shortValue();
        this.anoModelo = anoModelo == null ? null : anoModelo.shortValue();
        this.cor = Textos.opcional(cor, 30, "A cor");
        this.combustivel = combustivel;
        this.renavam = ren;
        this.unidadeId = unidadeId;
        this.locadoraId = locadoraId;
        this.valorMensal = valorMensal;
        this.comMotorista = comMotorista;
        this.cartaoCombustivel = Textos.opcional(cartaoCombustivel, 40, "O número do cartão combustível");
        this.kmAtual = kmAtual;
        this.ativo = ativo;
        this.observacao = Textos.opcional(observacao, 1000, "A observação");
    }

    /** Atualiza a quilometragem quando um registro mais recente (abastecimento, manutenção) traz um valor maior. */
    public void registrarKm(Integer km) {
        if (km != null && (kmAtual == null || km > kmAtual)) {
            kmAtual = km;
        }
    }

    public String descricao() {
        return marcaModelo + " - " + placa;
    }

    public Propriedade getPropriedade() {
        return propriedade;
    }

    public String getPlaca() {
        return placa;
    }

    public String getPrefixo() {
        return prefixo;
    }

    public String getMarcaModelo() {
        return marcaModelo;
    }

    public Short getAnoFabricacao() {
        return anoFabricacao;
    }

    public Short getAnoModelo() {
        return anoModelo;
    }

    public String getCor() {
        return cor;
    }

    public Combustivel getCombustivel() {
        return combustivel;
    }

    public String getRenavam() {
        return renavam;
    }

    public Long getUnidadeId() {
        return unidadeId;
    }

    public Long getLocadoraId() {
        return locadoraId;
    }

    public BigDecimal getValorMensal() {
        return valorMensal;
    }

    public boolean isComMotorista() {
        return comMotorista;
    }

    public String getCartaoCombustivel() {
        return cartaoCombustivel;
    }

    public Integer getKmAtual() {
        return kmAtual;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public String getObservacao() {
        return observacao;
    }
}

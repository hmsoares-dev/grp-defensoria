package br.gov.sp.defensoria.grp.equipamentos.dominio;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Licenças entregues a uma pessoa ou a uma Unidade, até serem retiradas. */
@Entity
@Table(schema = "equipamentos", name = "distribuicao_licenca")
public class DistribuicaoLicenca extends Entregue {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "licenca_id", nullable = false, updatable = false)
    private Licenca licenca;

    @Column(nullable = false)
    private int quantidade;

    /** Usuário, e-mail ou computador em que a licença está. Nunca a senha nem a chave. */
    @Column(length = 200)
    private String conta;

    @Column(name = "data_retirada")
    private LocalDate dataRetirada;

    @Column(name = "motivo_retirada", length = 500)
    private String motivoRetirada;

    public record Dados(String responsavel, String matricula, String cargo, Long unidadeId, LocalDate dataEntrega,
                        Integer quantidade, String conta, String sei, String observacao) {
    }

    public record Retirada(LocalDate data, String motivo) {
    }

    protected DistribuicaoLicenca() {
    }

    DistribuicaoLicenca(Licenca licenca, Dados d) {
        this.licenca = licenca;
        alterar(d);
    }

    final void alterar(Dados d) {
        preencher(d.responsavel(), d.matricula(), d.cargo(), d.unidadeId(), d.dataEntrega(), d.sei(), d.observacao());
        if (getResponsavel() == null && getUnidadeId() == null) {
            throw new RegraNegocioException("Informe o responsável ou a Unidade.");
        }
        if (d.quantidade() == null || d.quantidade() < 1) {
            throw new RegraNegocioException("Informe quantas licenças foram entregues.");
        }
        if (dataRetirada != null && getDataEntrega().isAfter(dataRetirada)) {
            throw new RegraNegocioException("A entrega não pode ser posterior à retirada, em " + Textos.data(dataRetirada) + ".");
        }
        this.quantidade = d.quantidade();
        this.conta = Textos.opcional(d.conta(), 200, "A conta ou o computador");
    }

    public void retirar(Retirada r) {
        if (r.data() == null) {
            throw new RegraNegocioException("Informe a data da retirada.");
        }
        Textos.exigirPassada(r.data(), "A data da retirada");
        if (r.data().isBefore(getDataEntrega())) {
            throw new RegraNegocioException("A retirada não pode ser anterior à entrega, em " + Textos.data(getDataEntrega()) + ".");
        }
        this.dataRetirada = r.data();
        this.motivoRetirada = Textos.opcional(r.motivo(), 500, "O motivo");
    }

    void cancelarRetirada() {
        if (dataRetirada == null) {
            throw new RegraNegocioException("A retirada ainda não foi registrada.");
        }
        this.dataRetirada = null;
        this.motivoRetirada = null;
    }

    public Licenca getLicenca() { return licenca; }
    public int getQuantidade() { return quantidade; }
    public String getConta() { return conta; }
    public LocalDate getDataRetirada() { return dataRetirada; }
    public String getMotivoRetirada() { return motivoRetirada; }
}

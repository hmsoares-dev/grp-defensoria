package br.gov.sp.defensoria.grp.equipamentos.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Licenças de um programa contratadas juntas: quantas são, até quando valem e com quem está cada uma. */
@Entity
@Table(schema = "equipamentos", name = "licenca")
public class Licenca extends EntidadeAuditavel {

    @Column(nullable = false, length = 200)
    private String produto;

    @Column(length = 150)
    private String fabricante;

    @Column(nullable = false, length = 30)
    private String tipo;

    @Column(nullable = false)
    private int quantidade;

    private LocalDate inicio;

    /** Último dia de uso; vazio na licença sem prazo. */
    private LocalDate fim;

    @Column(length = 100)
    private String contrato;

    @Column(length = 50)
    private String sei;

    @Column(length = 1000)
    private String observacao;

    @OneToMany(mappedBy = "licenca", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<DistribuicaoLicenca> distribuicoes = new ArrayList<>();

    public record Dados(String produto, String fabricante, String tipo, Integer quantidade, LocalDate inicio, LocalDate fim,
                        String contrato, String sei, String observacao) {
    }

    protected Licenca() {
    }

    public Licenca(Dados d, boolean aceitaAcimaDoSaldo) {
        alterar(d, aceitaAcimaDoSaldo);
    }

    public final void alterar(Dados d, boolean aceitaAcimaDoSaldo) {
        this.produto = Textos.obrigatorio(d.produto(), 200, "O produto");
        this.fabricante = Textos.opcional(d.fabricante(), 150, "O fabricante");
        this.tipo = d.tipo();
        if (d.quantidade() == null || d.quantidade() < 1) {
            throw new RegraNegocioException("Informe quantas licenças foram contratadas.");
        }
        if (!aceitaAcimaDoSaldo && d.quantidade() < distribuidas()) {
            throw new RegraNegocioException("Já há " + distribuidas() + " licenças distribuídas. Registre a retirada antes de diminuir a quantidade.");
        }
        this.quantidade = d.quantidade();
        if (d.inicio() != null && d.fim() != null && d.fim().isBefore(d.inicio())) {
            throw new RegraNegocioException("O fim da validade não pode ser anterior ao início.");
        }
        this.inicio = d.inicio();
        this.fim = d.fim();
        this.contrato = Textos.opcional(d.contrato(), 100, "O contrato");
        this.sei = Textos.opcional(d.sei(), 50, "O número do SEI");
        this.observacao = Textos.opcional(d.observacao(), 1000, "A observação");
    }

    /** Quantas estão com alguém hoje. */
    public int distribuidas() {
        return distribuicoes.stream().filter(d -> d.getDataRetirada() == null).mapToInt(DistribuicaoLicenca::getQuantidade).sum();
    }

    /** Negativo quando há mais licenças distribuídas do que contratadas. */
    public int saldo() {
        return quantidade - distribuidas();
    }

    public DistribuicaoLicenca distribuir(DistribuicaoLicenca.Dados d, boolean aceitaAcimaDoSaldo) {
        DistribuicaoLicenca nova = new DistribuicaoLicenca(this, d);
        distribuicoes.add(nova);
        conferirSaldo(aceitaAcimaDoSaldo);
        return nova;
    }

    public void alterarDistribuicao(DistribuicaoLicenca x, DistribuicaoLicenca.Dados d, boolean aceitaAcimaDoSaldo) {
        int antes = distribuidas();
        x.alterar(d);
        // corrigir o nome de quem está com a licença não pode esbarrar num saldo que já era negativo
        if (distribuidas() > antes) {
            conferirSaldo(aceitaAcimaDoSaldo);
        }
    }

    public void cancelarRetirada(DistribuicaoLicenca x, boolean aceitaAcimaDoSaldo) {
        x.cancelarRetirada();
        conferirSaldo(aceitaAcimaDoSaldo);
    }

    private void conferirSaldo(boolean aceitaAcimaDoSaldo) {
        if (!aceitaAcimaDoSaldo && saldo() < 0) {
            throw new RegraNegocioException("Não há licenças suficientes: são " + quantidade + " contratadas, e ficariam "
                    + distribuidas() + " distribuídas.");
        }
    }

    public String getProduto() { return produto; }
    public String getFabricante() { return fabricante; }
    public String getTipo() { return tipo; }
    public int getQuantidade() { return quantidade; }
    public LocalDate getInicio() { return inicio; }
    public LocalDate getFim() { return fim; }
    public String getContrato() { return contrato; }
    public String getSei() { return sei; }
    public String getObservacao() { return observacao; }
    public List<DistribuicaoLicenca> getDistribuicoes() { return distribuicoes; }
}

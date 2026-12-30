package br.gov.sp.defensoria.grp.equipamentos.dominio;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;

/**
 * Período em que o aparelho ficou com uma pessoa. A linha é copiada do aparelho, para o histórico mostrar quem respondia
 * por ela. O texto de cada termo é guardado aqui e só é refeito enquanto não houver o número do SEI: depois disso, o
 * documento já foi assinado.
 */
@Entity
@Table(schema = "equipamentos", name = "entrega_aparelho")
public class EntregaAparelho extends Entregue {

    public enum Desfecho { DEVOLVIDO, EXTRAVIADO }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "aparelho_id", nullable = false, updatable = false)
    private Aparelho aparelho;

    @Column(length = 14)
    private String linha;

    @Column(length = 500)
    private String acessorios;

    @Column(length = 200)
    private String estado;

    @Column(name = "termo_recebimento", nullable = false)
    private String termoRecebimento = "";

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Desfecho desfecho;

    @Column(name = "data_devolucao")
    private LocalDate dataDevolucao;

    @Column(length = 150)
    private String recebedor;

    @Column(name = "acessorios_devolvidos", length = 500)
    private String acessoriosDevolvidos;

    @Column(name = "estado_devolucao", length = 200)
    private String estadoDevolucao;

    @Column(name = "sei_devolucao", length = 50)
    private String seiDevolucao;

    @Column(name = "observacao_devolucao", length = 1000)
    private String observacaoDevolucao;

    @Column(name = "termo_devolucao")
    private String termoDevolucao;

    /** @param sei número do SEI que tem o termo de recebimento */
    public record Dados(String responsavel, String matricula, String cargo, Long unidadeId, LocalDate dataEntrega,
                        String acessorios, String estado, String sei, String observacao) {
    }

    /** @param recebedor quem recebeu o aparelho de volta
     *  @param sei número do SEI que tem o termo de devolução */
    public record Devolucao(Desfecho desfecho, LocalDate data, String recebedor, String acessorios, String estado, String sei,
                            String observacao) {
    }

    protected EntregaAparelho() {
    }

    EntregaAparelho(Aparelho aparelho, Dados d) {
        this.aparelho = aparelho;
        this.linha = aparelho.getLinha();
        alterar(d);
    }

    final void alterar(Dados d) {
        Textos.obrigatorio(d.responsavel(), 150, "O responsável");
        preencher(d.responsavel(), d.matricula(), d.cargo(), d.unidadeId(), d.dataEntrega(), d.sei(), d.observacao());
        if (dataDevolucao != null && getDataEntrega().isAfter(dataDevolucao)) {
            throw new RegraNegocioException("A entrega não pode ser posterior à devolução, em " + Textos.data(dataDevolucao) + ".");
        }
        this.acessorios = Textos.opcional(d.acessorios(), 500, "Os acessórios");
        this.estado = Textos.opcional(d.estado(), 200, "O estado do aparelho");
    }

    void trocarLinha(String nova) {
        this.linha = nova;
    }

    void encerrar(Devolucao d) {
        if (d.desfecho() == null) {
            throw new RegraNegocioException("Informe se o aparelho foi devolvido ou extraviado.");
        }
        boolean extraviado = d.desfecho() == Desfecho.EXTRAVIADO;
        if (d.data() == null) {
            throw new RegraNegocioException(extraviado ? "Informe a data do extravio." : "Informe a data da devolução.");
        }
        Textos.exigirPassada(d.data(), "A data");
        if (d.data().isBefore(getDataEntrega())) {
            throw new RegraNegocioException("A data não pode ser anterior à entrega, em " + Textos.data(getDataEntrega()) + ".");
        }
        this.dataDevolucao = d.data();
        this.recebedor = extraviado ? null : Textos.obrigatorio(d.recebedor(), 150, "Quem recebeu o aparelho");
        this.acessoriosDevolvidos = extraviado ? null : Textos.opcional(d.acessorios(), 500, "Os acessórios");
        this.estadoDevolucao = extraviado ? null : Textos.opcional(d.estado(), 200, "O estado do aparelho");
        this.seiDevolucao = Textos.opcional(d.sei(), 50, "O número do SEI");
        this.observacaoDevolucao = extraviado
                ? Textos.obrigatorio(d.observacao(), 1000, "O que aconteceu e o número do boletim de ocorrência")
                : Textos.opcional(d.observacao(), 1000, "A observação");
        this.desfecho = d.desfecho();
    }

    void reabrir() {
        this.desfecho = null;
        this.dataDevolucao = null;
        this.recebedor = null;
        this.acessoriosDevolvidos = null;
        this.estadoDevolucao = null;
        this.seiDevolucao = null;
        this.observacaoDevolucao = null;
        this.termoDevolucao = null;
    }

    public void guardarTermoRecebimento(String texto) {
        this.termoRecebimento = texto;
    }

    public void guardarTermoDevolucao(String texto) {
        this.termoDevolucao = texto;
    }

    public Aparelho getAparelho() { return aparelho; }
    public String getLinha() { return linha; }
    public String getAcessorios() { return acessorios; }
    public String getEstado() { return estado; }
    public String getTermoRecebimento() { return termoRecebimento; }
    public Desfecho getDesfecho() { return desfecho; }
    public LocalDate getDataDevolucao() { return dataDevolucao; }
    public String getRecebedor() { return recebedor; }
    public String getAcessoriosDevolvidos() { return acessoriosDevolvidos; }
    public String getEstadoDevolucao() { return estadoDevolucao; }
    public String getSeiDevolucao() { return seiDevolucao; }
    public String getObservacaoDevolucao() { return observacaoDevolucao; }
    public String getTermoDevolucao() { return termoDevolucao; }
}

package br.gov.sp.defensoria.grp.equipamentos.dominio;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.hibernate.annotations.BatchSize;

/**
 * Período em que o equipamento ficou com uma pessoa. A linha é copiada do equipamento, para o histórico mostrar quem respondia
 * por ela. O texto de cada termo é guardado aqui e só é refeito enquanto não estiver assinado, no
 * GRP ou no SEI (com o número informado).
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

    @OneToMany(mappedBy = "entrega", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    @BatchSize(size = 200)
    private List<EnvioTermo> envios = new ArrayList<>();

    /** @param sei número do SEI que tem o termo de recebimento */
    public record Dados(String responsavel, String matricula, String cargo, Long unidadeId, LocalDate dataEntrega,
                        String acessorios, String estado, String sei, String observacao) {
    }

    /** @param recebedor quem recebeu o equipamento de volta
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
        this.estado = Textos.opcional(d.estado(), 200, "O estado do equipamento");
    }

    void trocarLinha(String nova) {
        this.linha = nova;
    }

    void encerrar(Devolucao d) {
        if (d.desfecho() == null) {
            throw new RegraNegocioException("Informe se o equipamento foi devolvido ou extraviado.");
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
        this.recebedor = extraviado ? null : Textos.obrigatorio(d.recebedor(), 150, "Quem recebeu o equipamento");
        this.acessoriosDevolvidos = extraviado ? null : Textos.opcional(d.acessorios(), 500, "Os acessórios");
        this.estadoDevolucao = extraviado ? null : Textos.opcional(d.estado(), 200, "O estado do equipamento");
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
        // a recusa era do termo que deixou de existir
        envios.stream().filter(x -> x.getTermo() == EnvioTermo.Termo.DEVOLUCAO).forEach(EnvioTermo::encerrarRecusa);
    }

    /** O envio que vale para o termo: o último que não foi cancelado. */
    public Optional<EnvioTermo> envio(EnvioTermo.Termo termo) {
        return envios.reversed().stream()
                .filter(x -> x.getTermo() == termo && x.getSituacao() != EnvioTermo.Situacao.CANCELADO).findFirst();
    }

    private Optional<EnvioTermo> envioAtivo(EnvioTermo.Termo termo) {
        return envio(termo).filter(x -> x.getSituacao() != EnvioTermo.Situacao.RECUSADO);
    }

    public EnvioTermo enviar(EnvioTermo.Termo termo, String login, String nome) {
        envioAtivo(termo).ifPresent(x -> {
            throw new RegraNegocioException(x.getSituacao() == EnvioTermo.Situacao.ASSINADO ? "Este termo já foi assinado."
                    : "O termo já está com " + x.getNome() + " para assinar. Cancele esse envio antes de fazer outro.");
        });
        if (texto(termo) == null) {
            throw new RegraNegocioException("Esta entrega não tem termo de devolução.");
        }
        EnvioTermo novo = new EnvioTermo(this, termo, texto(termo), login, nome);
        envios.add(novo);
        return novo;
    }

    public void cancelarEnvio(EnvioTermo.Termo termo, String quem, String motivo) {
        envio(termo).filter(x -> x.getSituacao() == EnvioTermo.Situacao.AGUARDANDO)
                .orElseThrow(() -> new RegraNegocioException("Este termo não está esperando assinatura."))
                .cancelar(quem, motivo);
    }

    void exigirSemAssinatura(EnvioTermo.Termo termo, String acao) {
        envioAtivo(termo).ifPresent(x -> {
            throw new RegraNegocioException(x.getSituacao() == EnvioTermo.Situacao.ASSINADO
                    ? "O termo já foi assinado por " + x.getNome() + ". Não dá mais para " + acao + "."
                    : "O termo está com " + x.getNome() + " para assinar. Cancele o envio antes de " + acao + ".");
        });
    }

    public String texto(EnvioTermo.Termo termo) {
        return termo == EnvioTermo.Termo.RECEBIMENTO ? termoRecebimento : termoDevolucao;
    }

    /** Número do SEI do termo. */
    public String sei(EnvioTermo.Termo termo) {
        return termo == EnvioTermo.Termo.RECEBIMENTO ? getSei() : seiDevolucao;
    }

    /** Data do que o termo registra. */
    public LocalDate dataDo(EnvioTermo.Termo termo) {
        return termo == EnvioTermo.Termo.RECEBIMENTO ? getDataEntrega() : dataDevolucao;
    }

    public void guardarTermoRecebimento(String texto) {
        this.termoRecebimento = texto;
    }

    public void guardarTermoDevolucao(String texto) {
        this.termoDevolucao = texto;
    }

    public List<EnvioTermo> getEnvios() { return envios; }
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

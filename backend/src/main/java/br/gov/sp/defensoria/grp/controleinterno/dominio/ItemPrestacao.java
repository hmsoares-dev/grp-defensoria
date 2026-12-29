package br.gov.sp.defensoria.grp.controleinterno.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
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

/** Documento ou informação da prestação de contas. O nome é copiado da lista, para não mudar se ela mudar. */
@Entity
@Table(schema = "controle_interno", name = "item_prestacao")
public class ItemPrestacao extends EntidadeAuditavel {

    public enum Situacao {
        PENDENTE, EM_ELABORACAO, PRONTO, NAO_SE_APLICA;

        public boolean resolvido() {
            return this == PRONTO || this == NAO_SE_APLICA;
        }
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "prestacao_id", nullable = false, updatable = false)
    private PrestacaoContas prestacao;

    @Column(updatable = false, length = 30)
    private String codigo;

    @Column(nullable = false, updatable = false, length = 300)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Situacao situacao = Situacao.PENDENTE;

    @Column(length = 150)
    private String responsavel;

    private LocalDate prazo;

    @Column(length = 1000)
    private String observacao;

    /** @param prazo data interna, antes da entrega ao Tribunal */
    public record Dados(Situacao situacao, String responsavel, LocalDate prazo, String observacao) {
    }

    protected ItemPrestacao() {
    }

    ItemPrestacao(PrestacaoContas prestacao, String codigo, String nome) {
        this.prestacao = prestacao;
        this.codigo = codigo;
        this.nome = nome;
    }

    public void alterar(Dados d) {
        prestacao.exigirEmPreparacao();
        if (d.situacao() == null) {
            throw new RegraNegocioException("Escolha a situação do documento.");
        }
        this.observacao = Textos.opcional(d.observacao(), 1000, "A observação");
        if (d.situacao() == Situacao.NAO_SE_APLICA && observacao == null) {
            throw new RegraNegocioException("Explique por que o documento não se aplica.");
        }
        this.situacao = d.situacao();
        this.responsavel = Textos.opcional(d.responsavel(), 150, "O responsável");
        this.prazo = d.prazo();
    }

    public PrestacaoContas getPrestacao() { return prestacao; }
    public String getCodigo() { return codigo; }
    public String getNome() { return nome; }
    public Situacao getSituacao() { return situacao; }
    public String getResponsavel() { return responsavel; }
    public LocalDate getPrazo() { return prazo; }
    public String getObservacao() { return observacao; }
}

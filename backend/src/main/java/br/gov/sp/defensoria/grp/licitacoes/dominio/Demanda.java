package br.gov.sp.defensoria.grp.licitacoes.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.Prioridade;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoDemanda;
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
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Demanda de uma Unidade para o Plano de Contratações Anual: o Documento de Formalização da Demanda (DFD).
 * A Unidade preenche e envia; a área de planejamento inclui no PCA (os itens viram itens do plano), devolve
 * para ajuste ou rejeita.
 */
@Entity
@Table(schema = "licitacoes", name = "demanda")
public class Demanda extends EntidadeAuditavel {

    public record Dados(Long unidadeGestoraId, Integer ano, String unidadeRequisitante, String responsavel,
                        String objeto, String justificativa, Integer categoriaPca, LocalDate dataDesejada,
                        Prioridade prioridade, String contratacaoVigente) {
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_gestora_id")
    private UnidadeGestora unidadeGestora;

    @Column(nullable = false)
    private short ano;

    @Column(nullable = false)
    private int numero;

    @Column(name = "unidade_requisitante", nullable = false, length = 255)
    private String unidadeRequisitante;

    @Column(nullable = false, length = 200)
    private String responsavel;

    @Column(nullable = false, length = 2000)
    private String objeto;

    @Column(nullable = false, length = 4000)
    private String justificativa;

    @Column(name = "categoria_pca", nullable = false)
    private int categoriaPca;

    @Column(name = "data_desejada", nullable = false)
    private LocalDate dataDesejada;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Prioridade prioridade;

    @Column(name = "contratacao_vigente", length = 300)
    private String contratacaoVigente;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SituacaoDemanda situacao = SituacaoDemanda.RASCUNHO;

    @Column(name = "enviada_em")
    private Instant enviadaEm;

    @Column(name = "analisada_em")
    private Instant analisadaEm;

    @Column(name = "analisada_por", length = 100)
    private String analisadaPor;

    @Column(name = "parecer_analise", length = 1000)
    private String parecerAnalise;

    @OneToMany(mappedBy = "demanda", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("numero")
    private List<ItemDemanda> itens = new ArrayList<>();

    protected Demanda() {
    }

    public Demanda(UnidadeGestora unidadeGestora, int ano, int numero) {
        this.unidadeGestora = unidadeGestora;
        this.ano = (short) ano;
        this.numero = numero;
    }

    /** Só em rascunho ou devolvida a Unidade altera a demanda. */
    public void exigirEditavel() {
        if (situacao != SituacaoDemanda.RASCUNHO && situacao != SituacaoDemanda.DEVOLVIDA) {
            throw new RegraNegocioException("A demanda " + numeroAno() + " já foi enviada e não pode ser alterada.");
        }
    }

    public void alterar(Dados d, LocalDate hoje) {
        exigirEditavel();
        this.unidadeRequisitante = Textos.obrigatorio(d.unidadeRequisitante(), 255, "A Unidade requisitante");
        this.responsavel = Textos.obrigatorio(d.responsavel(), 200, "O responsável pela demanda");
        this.objeto = Textos.obrigatorio(d.objeto(), 2000, "O objeto");
        this.justificativa = Textos.obrigatorio(d.justificativa(), 4000, "A justificativa da necessidade");
        this.categoriaPca = Textos.exigir(d.categoriaPca(), "A categoria");
        this.dataDesejada = Textos.exigir(d.dataDesejada(), "A data desejada");
        if (dataDesejada.getYear() != ano) {
            throw new RegraNegocioException("A data desejada deve ser dentro de " + ano + ", o ano do PCA.");
        }
        this.prioridade = Textos.exigir(d.prioridade(), "O grau de prioridade");
        this.contratacaoVigente = Textos.opcional(d.contratacaoVigente(), 300, "A contratação vigente");
    }

    public void definirItens(List<ItemDemanda.Dados> dados) {
        exigirEditavel();
        itens.clear();
        int n = 1;
        for (ItemDemanda.Dados d : dados) {
            ItemDemanda i = new ItemDemanda(this, n++);
            i.alterar(d);
            itens.add(i);
        }
    }

    public void enviar() {
        exigirEditavel();
        if (itens.isEmpty()) {
            throw new RegraNegocioException("Inclua pelo menos um item na demanda antes de enviar.");
        }
        situacao = SituacaoDemanda.ENVIADA;
        enviadaEm = Instant.now();
    }

    private void analisar(SituacaoDemanda nova, String parecer, String login) {
        if (situacao != SituacaoDemanda.ENVIADA) {
            throw new RegraNegocioException("Só uma demanda enviada pode ser analisada.");
        }
        situacao = nova;
        parecerAnalise = parecer;
        analisadaEm = Instant.now();
        analisadaPor = login;
    }

    public void devolver(String motivo, String login) {
        analisar(SituacaoDemanda.DEVOLVIDA, Textos.obrigatorio(motivo, 1000, "O que a Unidade deve ajustar"), login);
    }

    public void rejeitar(String motivo, String login) {
        analisar(SituacaoDemanda.REJEITADA, Textos.obrigatorio(motivo, 1000, "O motivo da rejeição"), login);
    }

    public void incluirNoPca(String observacao, String login) {
        analisar(SituacaoDemanda.INCLUIDA_PCA, Textos.opcional(observacao, 1000, "A observação"), login);
    }

    public BigDecimal valorTotal() {
        return itens.stream().map(ItemDemanda::valorTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public String numeroAno() {
        return numero + "/" + ano;
    }

    public UnidadeGestora getUnidadeGestora() {
        return unidadeGestora;
    }

    public int getAno() {
        return ano;
    }

    public int getNumero() {
        return numero;
    }

    public String getUnidadeRequisitante() {
        return unidadeRequisitante;
    }

    public String getResponsavel() {
        return responsavel;
    }

    public String getObjeto() {
        return objeto;
    }

    public String getJustificativa() {
        return justificativa;
    }

    public int getCategoriaPca() {
        return categoriaPca;
    }

    public LocalDate getDataDesejada() {
        return dataDesejada;
    }

    public Prioridade getPrioridade() {
        return prioridade;
    }

    public String getContratacaoVigente() {
        return contratacaoVigente;
    }

    public SituacaoDemanda getSituacao() {
        return situacao;
    }

    public Instant getEnviadaEm() {
        return enviadaEm;
    }

    public Instant getAnalisadaEm() {
        return analisadaEm;
    }

    public String getAnalisadaPor() {
        return analisadaPor;
    }

    public String getParecerAnalise() {
        return parecerAnalise;
    }

    public List<ItemDemanda> getItens() {
        return itens;
    }
}

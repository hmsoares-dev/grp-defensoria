package br.gov.sp.defensoria.grp.licitacoes.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.Prioridade;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoDemanda;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.TipoItem;
import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.hibernate.annotations.BatchSize;

/**
 * Demanda de uma Unidade para o Plano de Contratações Anual: o Documento de Formalização da Demanda (DFD).
 * A Unidade preenche e envia; a área de planejamento inclui no PCA (os itens viram itens do plano), devolve
 * para ajuste ou rejeita.
 */
@Entity
@Table(schema = "licitacoes", name = "demanda")
public class Demanda extends EntidadeAuditavel {

    /** Tamanho da descrição sucinta do objeto no DFD do Compras.gov.br. */
    public static final int MAX_OBJETO = 200;
    private static final Pattern NUMERO_DFD = Pattern.compile("\\s*(\\d{1,6})\\s*/\\s*(\\d{4})\\s*");

    public record Dados(Long unidadeGestoraId, Integer ano, String numeroDfd, String unidadeRequisitante,
                        List<ResponsavelDemanda> responsaveis, String objeto, String justificativa,
                        LocalDate dataDesejada, Prioridade prioridade, String contratacaoVigente,
                        List<Long> relacionadas) {
    }

    /** Número do DFD: sequencial e ano em que o documento foi feito. */
    public record Numero(int numero, int ano) {
        /** Lê "40/2026"; vazio devolve null (o GRP numera). */
        public static Numero ler(String texto) {
            if (texto == null || texto.isBlank()) {
                return null;
            }
            Matcher m = NUMERO_DFD.matcher(texto);
            if (!m.matches() || Integer.parseInt(m.group(1)) == 0) {
                throw new RegraNegocioException("Número do DFD inválido: use o formato 40/2026.");
            }
            return new Numero(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
        }
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_gestora_id")
    private UnidadeGestora unidadeGestora;

    /** Ano do PCA (não é o ano do número do DFD). */
    @Column(nullable = false)
    private short ano;

    @Column(name = "ano_documento", nullable = false)
    private short anoDocumento;

    @Column(nullable = false)
    private int numero;

    @Column(name = "unidade_requisitante", nullable = false, length = 255)
    private String unidadeRequisitante;

    @ElementCollection
    @CollectionTable(schema = "licitacoes", name = "demanda_responsavel", joinColumns = @JoinColumn(name = "demanda_id"))
    @OrderColumn(name = "ordem")
    @BatchSize(size = 100)
    private List<ResponsavelDemanda> responsaveis = new ArrayList<>();

    @Column(nullable = false, length = 2000)
    private String objeto;

    @Column(nullable = false, length = 4000)
    private String justificativa;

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
    @OrderBy("tipo, numero")
    @BatchSize(size = 100)
    private List<ItemDemanda> itens = new ArrayList<>();

    @OneToMany(mappedBy = "demanda", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    @BatchSize(size = 100)
    private List<AcompanhamentoDemanda> acompanhamentos = new ArrayList<>();

    @ManyToMany
    @JoinTable(schema = "licitacoes", name = "demanda_relacionamento", joinColumns = @JoinColumn(name = "demanda_id"),
            inverseJoinColumns = @JoinColumn(name = "relacionada_id"))
    @OrderBy("anoDocumento, numero")
    @BatchSize(size = 100)
    private Set<Demanda> relacionadas = new LinkedHashSet<>();

    /** Os DFDs que apontam para este. */
    @ManyToMany(mappedBy = "relacionadas")
    @OrderBy("anoDocumento, numero")
    @BatchSize(size = 100)
    private Set<Demanda> relacionadaPor = new LinkedHashSet<>();

    protected Demanda() {
    }

    public Demanda(UnidadeGestora unidadeGestora, int ano, Numero numero) {
        if (numero.ano() < 2000 || numero.ano() > ano) {
            throw new RegraNegocioException("O ano do número do DFD não pode ser depois do ano do PCA (" + ano + ").");
        }
        this.unidadeGestora = unidadeGestora;
        this.ano = (short) ano;
        this.anoDocumento = (short) numero.ano();
        this.numero = numero.numero();
    }

    /** Só em rascunho ou devolvida a Unidade altera a demanda. */
    public void exigirEditavel() {
        if (situacao != SituacaoDemanda.RASCUNHO && situacao != SituacaoDemanda.DEVOLVIDA) {
            throw new RegraNegocioException("A demanda " + numeroAno() + " já foi enviada e não pode ser alterada.");
        }
    }

    public void alterar(Dados d, LocalDate hoje) {
        exigirEditavel();
        this.unidadeRequisitante = Textos.obrigatorio(d.unidadeRequisitante(), 255, "A área requisitante");
        List<ResponsavelDemanda> novos = d.responsaveis() == null ? List.of()
                : d.responsaveis().stream().map(ResponsavelDemanda::conferido).toList();
        if (!novos.equals(List.copyOf(responsaveis))) {
            responsaveis.clear();
            responsaveis.addAll(novos);
        }
        this.objeto = Textos.obrigatorio(d.objeto(), MAX_OBJETO, "A descrição sucinta do objeto");
        this.justificativa = Textos.obrigatorio(d.justificativa(), 4000, "A justificativa de necessidade");
        this.dataDesejada = Textos.exigir(d.dataDesejada(), "A data da conclusão da contratação");
        if (dataDesejada.getYear() != ano) {
            throw new RegraNegocioException("A data da conclusão da contratação deve ser dentro de " + ano + ", o ano do PCA.");
        }
        this.prioridade = Textos.exigir(d.prioridade(), "O grau de prioridade");
        this.contratacaoVigente = Textos.opcional(d.contratacaoVigente(), 300, "A contratação vigente");
    }

    public void definirItens(List<ItemDemanda.Dados> dados) {
        exigirEditavel();
        Map<TipoItem, Integer> ultimos = new EnumMap<>(TipoItem.class);
        List<ItemDemanda> novos = new ArrayList<>();
        for (ItemDemanda.Dados d : dados) {
            TipoItem tipo = Textos.exigir(d.tipo(), "Se cada item é material ou serviço");
            int n = ultimos.merge(tipo, 1, Integer::sum);
            // Aproveita o item que já tem este número, para não gravar dois com o mesmo número na base
            ItemDemanda i = itens.stream().filter(x -> x.getTipo() == tipo && x.getNumero() == n).findFirst()
                    .orElseGet(() -> new ItemDemanda(this, tipo, n));
            i.alterar(d);
            novos.add(i);
        }
        itens.removeIf(i -> !novos.contains(i));
        novos.stream().filter(i -> !itens.contains(i)).forEach(itens::add);
        itens.sort(Comparator.comparing(ItemDemanda::getTipo).thenComparing(ItemDemanda::getNumero));
    }

    /** Relacionamentos: vinculação ou dependência com outros DFDs. */
    public void relacionar(Set<Demanda> outras) {
        exigirEditavel();
        if (outras.contains(this)) {
            throw new RegraNegocioException("O DFD não pode ser relacionado com ele mesmo.");
        }
        relacionadas.retainAll(outras);
        relacionadas.addAll(outras);
    }

    /** Anotação no acompanhamento, possível em qualquer situação. */
    public void acompanhar(String texto) {
        registrar(Textos.obrigatorio(texto, 1000, "O acompanhamento"));
    }

    private void registrar(String texto) {
        acompanhamentos.add(new AcompanhamentoDemanda(this, texto));
    }

    public void enviar() {
        exigirEditavel();
        if (itens.isEmpty()) {
            throw new RegraNegocioException("Inclua pelo menos um item na demanda antes de enviar.");
        }
        situacao = SituacaoDemanda.ENVIADA;
        enviadaEm = Instant.now();
        registrar("DFD enviado para análise.");
    }

    private void analisar(SituacaoDemanda nova, String registro, String parecer, String login) {
        if (situacao != SituacaoDemanda.ENVIADA) {
            throw new RegraNegocioException("Só uma demanda enviada pode ser analisada.");
        }
        situacao = nova;
        parecerAnalise = parecer;
        analisadaEm = Instant.now();
        analisadaPor = login;
        registrar(registro + (parecer == null ? "" : " " + parecer));
    }

    public void devolver(String motivo, String login) {
        analisar(SituacaoDemanda.DEVOLVIDA, "DFD devolvido para ajuste:", Textos.obrigatorio(motivo, 1000, "O que a Unidade deve ajustar"), login);
    }

    public void rejeitar(String motivo, String login) {
        analisar(SituacaoDemanda.REJEITADA, "DFD rejeitado:", Textos.obrigatorio(motivo, 1000, "O motivo da rejeição"), login);
    }

    public void incluirNoPca(String observacao, String login) {
        analisar(SituacaoDemanda.INCLUIDA_PCA, "DFD incluído no PCA " + ano + ".", Textos.opcional(observacao, 1000, "A observação"), login);
    }

    public BigDecimal valorTotal() {
        return itens.stream().map(ItemDemanda::valorTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public String numeroAno() {
        return numero + "/" + anoDocumento;
    }

    public UnidadeGestora getUnidadeGestora() {
        return unidadeGestora;
    }

    public int getAno() {
        return ano;
    }

    public int getAnoDocumento() {
        return anoDocumento;
    }

    public int getNumero() {
        return numero;
    }

    public String getUnidadeRequisitante() {
        return unidadeRequisitante;
    }

    public List<ResponsavelDemanda> getResponsaveis() {
        return responsaveis;
    }

    public List<AcompanhamentoDemanda> getAcompanhamentos() {
        return acompanhamentos;
    }

    public Set<Demanda> getRelacionadas() {
        return relacionadas;
    }

    public Set<Demanda> getRelacionadaPor() {
        return relacionadaPor;
    }

    public String getObjeto() {
        return objeto;
    }

    public String getJustificativa() {
        return justificativa;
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

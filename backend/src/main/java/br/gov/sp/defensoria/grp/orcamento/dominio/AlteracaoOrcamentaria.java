package br.gov.sp.defensoria.grp.orcamento.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.Liberacao;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Trava;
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
import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Alteração do orçamento depois da LOA publicada: crédito adicional (suplementar, especial ou extraordinário)
 * ou remanejamento entre dotações. Só muda os saldos quando efetivada; depois disso fica travada.
 */
@Entity
@Table(schema = "orcamento", name = "alteracao_orcamentaria")
public class AlteracaoOrcamentaria extends EntidadeAuditavel {

    /** Nome no banco, para a trava de saldo. */
    public static final String TABELA = "orcamento.alteracao_orcamentaria";

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "loa_id", updatable = false)
    private Loa loa;

    @Column(nullable = false, updatable = false)
    private int numero;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoAlteracao tipo;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private RecursoAlteracao recurso;

    @Column(name = "tipo_ato", length = 30)
    private String tipoAto;

    @Column(name = "numero_ato", length = 30)
    private String numeroAto;

    @Column(name = "data_ato")
    private LocalDate dataAto;

    @Column(name = "data_publicacao")
    private LocalDate dataPublicacao;

    @Column(length = 2000)
    private String justificativa;

    /** Por que foi efetivada trocando a fonte de recurso; nula quando as fontes batem. */
    @Column(name = "justificativa_fontes", length = 500)
    private String justificativaFontes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SituacaoAlteracao situacao = SituacaoAlteracao.RASCUNHO;

    @Column(name = "efetivada_em")
    private Instant efetivadaEm;

    @Column(name = "efetivada_por", length = 100)
    private String efetivadaPor;

    @OneToMany(mappedBy = "alteracao", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<ItemAlteracao> itens = new ArrayList<>();

    public record Dados(TipoAlteracao tipo, RecursoAlteracao recurso, String tipoAto, String numeroAto,
                        LocalDate dataAto, LocalDate dataPublicacao, String justificativa) {
    }

    protected AlteracaoOrcamentaria() {
    }

    public AlteracaoOrcamentaria(Loa loa, int numero, Dados d) {
        if (loa.getSituacao() != SituacaoLoa.PUBLICADA) {
            throw new RegraNegocioException("A LOA de " + loa.getExercicio() + " ainda não foi publicada: "
                    + "enquanto estiver em elaboração, altere as dotações direto na LOA.");
        }
        this.loa = loa;
        this.numero = numero;
        definir(d);
    }

    public void alterar(Dados d) {
        exigirRascunho();
        definir(d);
    }

    private void definir(Dados d) {
        if (d.tipo() == null) {
            throw new RegraNegocioException("Informe o tipo da alteração.");
        }
        if (d.dataAto() != null && d.dataPublicacao() != null && d.dataPublicacao().isBefore(d.dataAto())) {
            throw new RegraNegocioException("A data de publicação não pode ser anterior à data do ato.");
        }
        this.tipo = d.tipo();
        // remanejamento não é crédito adicional: não tem recurso de cobertura
        this.recurso = d.tipo() == TipoAlteracao.REMANEJAMENTO ? null : d.recurso();
        this.tipoAto = vazioComoNulo(d.tipoAto());
        this.numeroAto = vazioComoNulo(d.numeroAto());
        this.dataAto = d.dataAto();
        this.dataPublicacao = d.dataPublicacao();
        this.justificativa = vazioComoNulo(d.justificativa());
    }

    public void exigirRascunho() {
        if (situacao == SituacaoAlteracao.EFETIVADA) {
            throw new RegraNegocioException("A alteração " + identificacao() + " já foi efetivada e não pode mais mudar.");
        }
    }

    /** Inclui um item, conferindo as regras de cada tipo de alteração. */
    public ItemAlteracao adicionar(ItemAlteracao item) {
        exigirRascunho();
        if (item.isDotacaoNova()) {
            if (tipo == TipoAlteracao.SUPLEMENTAR) {
                throw new RegraNegocioException("Crédito suplementar reforça dotações que já existem. "
                        + "Para criar uma dotação nova, use crédito especial.");
            }
            if (itens.stream().anyMatch(item::mesmaClassificacao)) {
                throw new RegraNegocioException("Essa dotação nova já está nesta alteração.");
            }
        } else {
            if (!item.getDotacao().getLoa().getId().equals(loa.getId())) {
                throw new RegraNegocioException("A dotação precisa ser da LOA de " + loa.getExercicio() + ".");
            }
            if (tipo == TipoAlteracao.ESPECIAL && item.getOperacao() == OperacaoAlteracao.ACRESCIMO) {
                throw new RegraNegocioException("Crédito especial cria dotação nova (despesa sem dotação na LOA). "
                        + "Para reforçar uma dotação existente, use crédito suplementar.");
            }
            if (itens.stream().anyMatch(i -> i.getDotacao() != null
                    && i.getDotacao().getId().equals(item.getDotacao().getId()))) {
                throw new RegraNegocioException("Essa dotação já está nesta alteração: altere o valor do item existente.");
            }
        }
        item.vincular(this);
        itens.add(item);
        return item;
    }

    public void remover(Long itemId) {
        exigirRascunho();
        if (!itens.removeIf(i -> Objects.equals(i.getId(), itemId))) {
            throw new RegraNegocioException("Item não encontrado nesta alteração.");
        }
    }

    public BigDecimal total(OperacaoAlteracao operacao) {
        return itens.stream().filter(i -> i.getOperacao() == operacao).map(ItemAlteracao::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Confere se a alteração pode ser efetivada.
     *
     * @param disponivel saldo disponível (dotação atualizada − empenhado) das dotações que são reduzidas
     */
    public void validarParaEfetivar(Map<Long, BigDecimal> disponivel) {
        exigirRascunho();
        if (tipoAto == null || numeroAto == null || dataAto == null) {
            throw new RegraNegocioException("Para efetivar, informe o tipo, o número e a data do ato (decreto, resolução...).");
        }
        BigDecimal acrescimos = total(OperacaoAlteracao.ACRESCIMO);
        BigDecimal reducoes = total(OperacaoAlteracao.REDUCAO);
        if (acrescimos.signum() == 0) {
            throw new RegraNegocioException("Inclua ao menos uma dotação acrescida.");
        }
        if (tipo.exigeRecurso() && recurso == null) {
            throw new RegraNegocioException("Informe o recurso que cobre o " + tipo.nome() + ".");
        }
        if (comReducoes()) {
            if (reducoes.signum() == 0) {
                throw new RegraNegocioException("Inclua as dotações reduzidas (de onde sai o valor).");
            }
            if (reducoes.compareTo(acrescimos) != 0) {
                throw new RegraNegocioException("O total reduzido (" + moeda(reducoes) + ") precisa ser igual ao total acrescido ("
                        + moeda(acrescimos) + ").");
            }
        } else if (reducoes.signum() > 0) {
            throw new RegraNegocioException("Só remanejamento ou crédito coberto por anulação de dotações tem reduções. "
                    + "Retire as reduções ou mude o recurso.");
        }
        for (ItemAlteracao i : itens) {
            if (tipo == TipoAlteracao.SUPLEMENTAR && i.isDotacaoNova()) {
                throw new RegraNegocioException("Crédito suplementar não cria dotação nova: retire o item "
                        + i.getProgramaTrabalho() + " ou mude para crédito especial.");
            }
            if (tipo == TipoAlteracao.ESPECIAL && i.getOperacao() == OperacaoAlteracao.ACRESCIMO && !i.isDotacaoNova()) {
                throw new RegraNegocioException("Crédito especial só acrescenta em dotação nova: a dotação "
                        + i.getProgramaTrabalho() + " já existe (use crédito suplementar).");
            }
            if (i.getOperacao() != OperacaoAlteracao.REDUCAO) {
                continue;
            }
            BigDecimal saldo = disponivel.getOrDefault(i.getDotacao().getId(), BigDecimal.ZERO);
            if (i.getValor().compareTo(saldo) > 0) {
                throw new RegraNegocioException("A dotação " + i.getProgramaTrabalho() + " · " + i.getNatureza().getCodigo()
                        + " tem saldo disponível de " + moeda(saldo) + ": não dá para reduzir " + moeda(i.getValor()) + ".");
            }
        }
    }

    /** Remanejamento e crédito por anulação de dotações: o valor sai de umas dotações e entra em outras. */
    private boolean comReducoes() {
        return tipo == TipoAlteracao.REMANEJAMENTO || recurso == RecursoAlteracao.ANULACAO_DOTACOES;
    }

    /**
     * Quanto cada fonte de recurso ganha (positivo) ou perde (negativo) com a alteração. Vazio quando as fontes
     * batem ou quando o tipo de alteração não tira valor de outras dotações.
     */
    public Map<Long, BigDecimal> diferencaPorFonte() {
        if (!comReducoes()) {
            return Map.of();
        }
        Map<Long, BigDecimal> porFonte = new LinkedHashMap<>();
        for (ItemAlteracao i : itens) {
            BigDecimal valor = i.getOperacao() == OperacaoAlteracao.ACRESCIMO ? i.getValor() : i.getValor().negate();
            porFonte.merge(i.getFonteId(), valor, BigDecimal::add);
        }
        porFonte.values().removeIf(v -> v.signum() == 0);
        return porFonte;
    }

    public void justificarFontes(String motivo) {
        exigirRascunho();
        String texto = vazioComoNulo(motivo);
        if (texto == null || texto.length() < 10) {
            throw new RegraNegocioException("Explique por que a fonte de recurso pode ser trocada (ao menos 10 letras).");
        }
        if (texto.length() > 500) {
            throw new RegraNegocioException("A justificativa da troca de fonte passa de 500 letras.");
        }
        this.justificativaFontes = texto;
    }

    public void marcarEfetivada(String usuario, Instant agora) {
        this.situacao = SituacaoAlteracao.EFETIVADA;
        this.efetivadaEm = agora;
        this.efetivadaPor = usuario;
    }

    /** Volta a rascunho: os valores deixam de contar no saldo das dotações. Só o Administrador Geral. */
    public void reabrir() {
        if (situacao != SituacaoAlteracao.EFETIVADA) {
            throw new RegraNegocioException("Esta alteração ainda não foi efetivada.");
        }
        Liberacao.exigir(Trava.ALTERACAO_EFETIVADA, Trava.ALTERACAO_EFETIVADA.area(),
                "Só o Administrador Geral reabre uma alteração já efetivada.",
                "A alteração " + identificacao() + " volta a rascunho e os valores dela saem do saldo das dotações até "
                        + "ser efetivada de novo.");
        this.situacao = SituacaoAlteracao.RASCUNHO;
        this.efetivadaEm = null;
        this.efetivadaPor = null;
        this.justificativaFontes = null;
    }

    /** "nº 3/2027", para mensagens. */
    public String identificacao() {
        return "nº " + numero + "/" + loa.getExercicio();
    }

    public static String moeda(BigDecimal v) {
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR")).format(v);
    }

    private static String vazioComoNulo(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    public Loa getLoa() { return loa; }
    public int getNumero() { return numero; }
    public TipoAlteracao getTipo() { return tipo; }
    public RecursoAlteracao getRecurso() { return recurso; }
    public String getTipoAto() { return tipoAto; }
    public String getNumeroAto() { return numeroAto; }
    public LocalDate getDataAto() { return dataAto; }
    public LocalDate getDataPublicacao() { return dataPublicacao; }
    public String getJustificativa() { return justificativa; }
    public String getJustificativaFontes() { return justificativaFontes; }
    public SituacaoAlteracao getSituacao() { return situacao; }
    public Instant getEfetivadaEm() { return efetivadaEm; }
    public String getEfetivadaPor() { return efetivadaPor; }
    public List<ItemAlteracao> getItens() { return itens; }
}

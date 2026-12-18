package br.gov.sp.defensoria.grp.contratos.atas;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.contratos.dominio.Contrato;
import br.gov.sp.defensoria.grp.contratos.dominio.FormaContratacao;
import br.gov.sp.defensoria.grp.contratos.dominio.Fornecedor;
import br.gov.sp.defensoria.grp.contratos.dominio.ItemApoio;
import br.gov.sp.defensoria.grp.contratos.dominio.TipoItemApoio;
import br.gov.sp.defensoria.grp.contratos.dominio.UnidadePrazo;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/** Ata de Registro de Preço: dados da aba "Registro de Preço" do sistema atual. */
@Entity
@Table(schema = "contratos", name = "ata_registro_preco")
public class AtaRegistroPreco extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_gestora_id")
    private UnidadeGestora unidadeGestora;

    @Column(nullable = false)
    private int numero;

    @Column(nullable = false)
    private short ano;

    @Column(name = "processo_administrativo", nullable = false, length = 30)
    private String processoAdministrativo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private TipoAta tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private SituacaoAta situacao;

    @Column(name = "estrutura_gestora", length = 200)
    private String estruturaGestora;

    @Column(nullable = false, length = 2000)
    private String objeto;

    @Column(length = 2000)
    private String justificativa;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fundamentacao_id")
    private ItemApoio fundamentacao;

    @Enumerated(EnumType.STRING)
    @Column(name = "forma_contratacao", nullable = false, length = 30)
    private FormaContratacao formaContratacao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "modalidade_id")
    private ItemApoio modalidade;

    @Column(name = "numero_licitacao", length = 30)
    private String numeroLicitacao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dispositivo_legal_id")
    private ItemApoio dispositivoLegal;

    @Column(name = "data_assinatura")
    private LocalDate dataAssinatura;

    @Column(name = "data_publicacao")
    private LocalDate dataPublicacao;

    @Column(name = "data_inicio_vigencia", nullable = false)
    private LocalDate dataInicioVigencia;

    @Column(name = "prazo_vigencia", nullable = false)
    private int prazoVigencia;

    @Enumerated(EnumType.STRING)
    @Column(name = "unidade_prazo", nullable = false, length = 10)
    private UnidadePrazo unidadePrazo;

    @Column(name = "data_final", nullable = false)
    private LocalDate dataFinal;

    @ManyToMany
    @JoinTable(schema = "contratos", name = "ata_fornecedor", joinColumns = @JoinColumn(name = "ata_id"),
            inverseJoinColumns = @JoinColumn(name = "fornecedor_id"))
    private Set<Fornecedor> fornecedores = new LinkedHashSet<>();

    /** Contratos assinados a partir desta ARP (aba "Contrato"). */
    @ManyToMany
    @JoinTable(schema = "contratos", name = "ata_contrato", joinColumns = @JoinColumn(name = "ata_id"),
            inverseJoinColumns = @JoinColumn(name = "contrato_id"))
    private Set<Contrato> contratos = new LinkedHashSet<>();

    /** Dados do formulário, já com as referências carregadas. */
    public record Dados(UnidadeGestora unidadeGestora, int numero, int ano, String processoAdministrativo,
                        TipoAta tipo, SituacaoAta situacao, String estruturaGestora, String objeto,
                        String justificativa, ItemApoio fundamentacao, FormaContratacao formaContratacao,
                        ItemApoio modalidade, String numeroLicitacao, ItemApoio dispositivoLegal,
                        LocalDate dataAssinatura, LocalDate dataPublicacao, LocalDate dataInicioVigencia,
                        int prazoVigencia, UnidadePrazo unidadePrazo, Collection<Fornecedor> fornecedores) {
    }

    protected AtaRegistroPreco() {
    }

    public AtaRegistroPreco(Dados d) {
        alterar(d);
    }

    public void alterar(Dados d) {
        if (d.fornecedores() == null || d.fornecedores().isEmpty()) {
            throw new RegraNegocioException("Informe ao menos um fornecedor.");
        }
        if (d.formaContratacao() == FormaContratacao.LICITACAO && d.modalidade() == null) {
            throw new RegraNegocioException("Informe a modalidade da licitação.");
        }
        if (d.dataAssinatura() != null && d.dataPublicacao() != null && d.dataPublicacao().isBefore(d.dataAssinatura())) {
            throw new RegraNegocioException("A data de publicação não pode ser anterior à assinatura.");
        }
        this.unidadeGestora = d.unidadeGestora();
        this.numero = d.numero();
        this.ano = (short) d.ano();
        this.processoAdministrativo = d.processoAdministrativo().trim();
        this.tipo = d.tipo();
        this.situacao = d.situacao();
        this.estruturaGestora = vazioComoNulo(d.estruturaGestora());
        this.objeto = d.objeto().trim();
        this.justificativa = vazioComoNulo(d.justificativa());
        this.fundamentacao = exigir(d.fundamentacao(), TipoItemApoio.FUNDAMENTACAO);
        this.formaContratacao = d.formaContratacao();
        this.modalidade = exigir(d.modalidade(), TipoItemApoio.MODALIDADE);
        this.numeroLicitacao = vazioComoNulo(d.numeroLicitacao());
        this.dispositivoLegal = exigir(d.dispositivoLegal(), TipoItemApoio.DISPOSITIVO_LEGAL);
        this.dataAssinatura = d.dataAssinatura();
        this.dataPublicacao = d.dataPublicacao();
        this.dataInicioVigencia = d.dataInicioVigencia();
        this.prazoVigencia = d.prazoVigencia();
        this.unidadePrazo = d.unidadePrazo();
        this.dataFinal = d.unidadePrazo().dataFinal(d.dataInicioVigencia(), d.prazoVigencia());
        this.fornecedores.clear();
        this.fornecedores.addAll(d.fornecedores());
    }

    private static ItemApoio exigir(ItemApoio item, TipoItemApoio tipo) {
        return item == null ? null : item.exigirTipo(tipo);
    }

    private static String vazioComoNulo(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    public boolean vigente(LocalDate data) {
        return situacao == SituacaoAta.EM_EXECUCAO && !data.isBefore(dataInicioVigencia) && !data.isAfter(dataFinal);
    }

    public long diasParaVencimento(LocalDate hoje) {
        return ChronoUnit.DAYS.between(hoje, dataFinal);
    }

    /** Número no formato do sistema atual: 0000000005/2025. */
    public String numeroFormatado() {
        return "%010d/%d".formatted(numero, ano);
    }

    public boolean temFornecedor(Fornecedor f) {
        return fornecedores.stream().anyMatch(x -> x.getId().equals(f.getId()));
    }

    public UnidadeGestora getUnidadeGestora() { return unidadeGestora; }
    public int getNumero() { return numero; }
    public short getAno() { return ano; }
    public String getProcessoAdministrativo() { return processoAdministrativo; }
    public TipoAta getTipo() { return tipo; }
    public SituacaoAta getSituacao() { return situacao; }
    public String getEstruturaGestora() { return estruturaGestora; }
    public String getObjeto() { return objeto; }
    public String getJustificativa() { return justificativa; }
    public ItemApoio getFundamentacao() { return fundamentacao; }
    public FormaContratacao getFormaContratacao() { return formaContratacao; }
    public ItemApoio getModalidade() { return modalidade; }
    public String getNumeroLicitacao() { return numeroLicitacao; }
    public ItemApoio getDispositivoLegal() { return dispositivoLegal; }
    public LocalDate getDataAssinatura() { return dataAssinatura; }
    public LocalDate getDataPublicacao() { return dataPublicacao; }
    public LocalDate getDataInicioVigencia() { return dataInicioVigencia; }
    public int getPrazoVigencia() { return prazoVigencia; }
    public UnidadePrazo getUnidadePrazo() { return unidadePrazo; }
    public LocalDate getDataFinal() { return dataFinal; }
    public Set<Fornecedor> getFornecedores() { return fornecedores; }
    public Set<Contrato> getContratos() { return contratos; }
}

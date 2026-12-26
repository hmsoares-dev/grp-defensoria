package br.gov.sp.defensoria.grp.licitacoes.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoDocumento;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.TipoDocumento;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.MapKeyEnumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Estudo Técnico Preliminar ou Termo de Referência do processo, com o texto de cada seção exigida pela lei.
 * Concluído, fica travado; o ETP pode ser dispensado com justificativa (ex.: contratação direta de pequeno
 * valor, art. 72, I), e o TR também (obra com projeto básico).
 */
@Entity
@Table(schema = "licitacoes", name = "documento_planejamento")
public class DocumentoPlanejamento extends EntidadeAuditavel {

    @Column(name = "processo_id", nullable = false, updatable = false)
    private Long processoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 5, updatable = false)
    private TipoDocumento tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private SituacaoDocumento situacao = SituacaoDocumento.RASCUNHO;

    @Column(name = "justificativa_dispensa", length = 2000)
    private String justificativaDispensa;

    @Column(length = 200)
    private String responsavel;

    @Column(name = "concluido_em")
    private Instant concluidoEm;

    @Column(name = "concluido_por", length = 100)
    private String concluidoPor;

    @ElementCollection
    @CollectionTable(schema = "licitacoes", name = "documento_secao", joinColumns = @JoinColumn(name = "documento_id"))
    @MapKeyColumn(name = "secao", length = 40)
    @MapKeyEnumerated(EnumType.STRING)
    @Column(name = "texto", nullable = false, columnDefinition = "text")
    private Map<SecaoDocumento, String> secoes = new HashMap<>();

    protected DocumentoPlanejamento() {
    }

    public DocumentoPlanejamento(Long processoId, TipoDocumento tipo) {
        this.processoId = processoId;
        this.tipo = tipo;
    }

    private void exigirRascunho() {
        if (situacao != SituacaoDocumento.RASCUNHO) {
            throw new RegraNegocioException(nome() + " está " + (situacao == SituacaoDocumento.CONCLUIDO
                    ? "concluído" : "dispensado") + ": reabra para alterar.");
        }
    }

    public void alterar(String responsavel, Map<SecaoDocumento, String> textos) {
        exigirRascunho();
        this.responsavel = Textos.opcional(responsavel, 200, "O responsável");
        Map<SecaoDocumento, String> novas = new EnumMap<>(SecaoDocumento.class);
        if (textos != null) {
            textos.forEach((s, t) -> {
                if (s.tipo() != tipo) {
                    throw new RegraNegocioException("A seção “" + s.titulo() + "” não é do " + tipo + ".");
                }
                String v = t == null || t.isBlank() ? null : t.strip();
                if (v != null) {
                    novas.put(s, v);
                }
            });
        }
        secoes.clear();
        secoes.putAll(novas);
    }

    /** @param regras o que vale na data do documento: hoje no rascunho, a data da conclusão depois dela */
    public List<SecaoDocumento> obrigatorias(Function<RegraSistema, String> regras) {
        return SecaoDocumento.de(tipo).stream().filter(s -> s.obrigatoria(regras)).toList();
    }

    /** Seções obrigatórias ainda vazias. */
    public List<SecaoDocumento> faltando(Function<RegraSistema, String> regras) {
        return obrigatorias(regras).stream().filter(s -> !secoes.containsKey(s)).toList();
    }

    public void concluir(String login, Function<RegraSistema, String> regras) {
        exigirRascunho();
        List<SecaoDocumento> f = faltando(regras);
        if (!f.isEmpty()) {
            throw new RegraNegocioException("Preencha as seções obrigatórias do " + tipo + ": "
                    + String.join("; ", f.stream().map(s -> s.inciso() + " - " + s.titulo()).toList()) + ".");
        }
        if (responsavel == null) {
            throw new RegraNegocioException("Informe o responsável pela elaboração do " + tipo + ".");
        }
        situacao = SituacaoDocumento.CONCLUIDO;
        concluidoEm = Instant.now();
        concluidoPor = login;
    }

    public void dispensar(String justificativa, String login) {
        exigirRascunho();
        this.justificativaDispensa = Textos.obrigatorio(justificativa, 2000, "A justificativa da dispensa do " + tipo);
        situacao = SituacaoDocumento.DISPENSADO;
        concluidoEm = Instant.now();
        concluidoPor = login;
    }

    public void reabrir() {
        if (situacao == SituacaoDocumento.RASCUNHO) {
            throw new RegraNegocioException(nome() + " já está em elaboração.");
        }
        situacao = SituacaoDocumento.RASCUNHO;
        justificativaDispensa = null;
        concluidoEm = null;
        concluidoPor = null;
    }

    public boolean pronto() {
        return situacao != SituacaoDocumento.RASCUNHO;
    }

    private String nome() {
        return tipo == TipoDocumento.ETP ? "O ETP" : "O termo de referência";
    }

    public Long getProcessoId() {
        return processoId;
    }

    public TipoDocumento getTipo() {
        return tipo;
    }

    public SituacaoDocumento getSituacao() {
        return situacao;
    }

    public String getJustificativaDispensa() {
        return justificativaDispensa;
    }

    public String getResponsavel() {
        return responsavel;
    }

    public Instant getConcluidoEm() {
        return concluidoEm;
    }

    public String getConcluidoPor() {
        return concluidoPor;
    }

    public Map<SecaoDocumento, String> getSecoes() {
        return secoes;
    }
}

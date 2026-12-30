package br.gov.sp.defensoria.grp.portal.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.hibernate.annotations.BatchSize;

/**
 * Uma nota fiscal ou um dos demais documentos, sempre de um contrato e de um mês. Não muda depois de enviado: se houver
 * erro, é devolvido e o fornecedor envia outro.
 */
@Entity
@Table(schema = "portal", name = "envio")
public class Envio extends EntidadeAuditavel {

    public enum Situacao {
        ENVIADA, CONFERIDA, DEVOLVIDA
    }

    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");

    @Column(name = "fornecedor_id", nullable = false, updatable = false)
    private Long fornecedorId;

    @Column(name = "acesso_id", nullable = false, updatable = false)
    private Long acessoId;

    @Column(name = "contrato_id", nullable = false, updatable = false)
    private Long contratoId;

    /** Tipo do documento; nulo na nota fiscal. */
    @Column(name = "documento_codigo", updatable = false, length = 30)
    private String documentoCodigo;

    @Column(name = "documento_nome", updatable = false, length = 300)
    private String documentoNome;

    @Column(name = "numero_nota", updatable = false, length = 30)
    private String numeroNota;

    @Column(name = "data_emissao", updatable = false)
    private LocalDate dataEmissao;

    @Column(name = "valor_total", updatable = false, precision = 15, scale = 2)
    private BigDecimal valorTotal;

    /** Sempre dia 1. */
    @Column(name = "mes_referencia", nullable = false, updatable = false)
    private LocalDate mesReferencia;

    /** Unidades a que a nota se refere, código e nome do dia do envio; vazio nos demais documentos. */
    @ElementCollection
    @BatchSize(size = 200)
    @CollectionTable(schema = "portal", name = "envio_unidade", joinColumns = @JoinColumn(name = "envio_id"))
    @MapKeyColumn(name = "codigo", length = 30)
    @Column(name = "nome", nullable = false, length = 300)
    private Map<String, String> unidades = new HashMap<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Situacao situacao = Situacao.ENVIADA;

    @Column(name = "analisado_em")
    private Instant analisadoEm;

    @Column(name = "analisado_por", length = 100)
    private String analisadoPor;

    @Column(name = "motivo_devolucao", length = 1000)
    private String motivoDevolucao;

    /** O que o XML da nota tem de diferente do informado, uma diferença por linha; nulo se confere ou se não veio XML. */
    @Column(updatable = false, length = 2000)
    private String divergencias;

    /** De quem, de que contrato e de que mês é o envio. */
    public record Origem(Long fornecedorId, Long acessoId, Long contratoId, YearMonth mesReferencia) {
    }

    public record Nota(String numero, LocalDate dataEmissao, BigDecimal valorTotal, Map<String, String> unidades,
                       List<String> divergencias) {
    }

    protected Envio() {
    }

    private Envio(Origem o) {
        this.fornecedorId = o.fornecedorId();
        this.acessoId = o.acessoId();
        this.contratoId = o.contratoId();
        this.mesReferencia = o.mesReferencia().atDay(1);
    }

    public static Envio nota(Origem origem, Nota n, LocalDate hoje) {
        if (n.dataEmissao().isAfter(hoje)) {
            throw new RegraNegocioException("A data da emissão da nota não pode ser futura.");
        }
        Envio e = new Envio(origem);
        e.numeroNota = n.numero().strip();
        e.dataEmissao = n.dataEmissao();
        e.valorTotal = n.valorTotal();
        e.unidades.putAll(n.unidades());
        e.divergencias = n.divergencias().isEmpty() ? null : String.join("\n", n.divergencias());
        return e;
    }

    public static Envio documento(Origem origem, String codigo, String nome) {
        Envio e = new Envio(origem);
        e.documentoCodigo = codigo;
        e.documentoNome = nome;
        return e;
    }

    public void conferir(String usuario, Instant agora) {
        analisar(Situacao.CONFERIDA, usuario, agora);
    }

    public void devolver(String motivo, String usuario, Instant agora) {
        analisar(Situacao.DEVOLVIDA, usuario, agora);
        this.motivoDevolucao = motivo.strip();
    }

    private void analisar(Situacao nova, String usuario, Instant agora) {
        if (situacao != Situacao.ENVIADA) {
            throw new RegraNegocioException("Este envio já foi " + (situacao == Situacao.CONFERIDA ? "conferido." : "devolvido."));
        }
        this.situacao = nova;
        this.analisadoPor = usuario;
        this.analisadoEm = agora;
    }

    /** Número que o fornecedor guarda como comprovante, ex.: 2026-000012. */
    public String protocolo() {
        return "%d-%06d".formatted(getCriadoEm().atZone(BRASILIA).getYear(), getId());
    }

    public Long getFornecedorId() { return fornecedorId; }
    public Long getAcessoId() { return acessoId; }
    public Long getContratoId() { return contratoId; }
    public String getDocumentoCodigo() { return documentoCodigo; }
    public String getDocumentoNome() { return documentoNome; }
    public String getNumeroNota() { return numeroNota; }
    public LocalDate getDataEmissao() { return dataEmissao; }
    public BigDecimal getValorTotal() { return valorTotal; }
    public LocalDate getMesReferencia() { return mesReferencia; }
    public List<String> getUnidades() { return unidades.values().stream().sorted().toList(); }
    public Situacao getSituacao() { return situacao; }
    public Instant getAnalisadoEm() { return analisadoEm; }
    public String getAnalisadoPor() { return analisadoPor; }
    public List<String> getDivergencias() { return divergencias == null ? List.of() : divergencias.lines().toList(); }
    public String getMotivoDevolucao() { return motivoDevolucao; }
}

package br.gov.sp.defensoria.grp.portal.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;

/** Nota fiscal enviada pelo fornecedor. Não muda depois de enviada: se houver erro, é devolvida e o fornecedor envia outra. */
@Entity
@Table(schema = "portal", name = "envio_nota")
public class EnvioNota extends EntidadeAuditavel {

    public enum Situacao {
        ENVIADA, CONFERIDA, DEVOLVIDA
    }

    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");

    @Column(name = "fornecedor_id", nullable = false, updatable = false)
    private Long fornecedorId;

    @Column(name = "acesso_id", nullable = false, updatable = false)
    private Long acessoId;

    @Column(name = "numero_nota", nullable = false, updatable = false, length = 30)
    private String numeroNota;

    @Column(name = "data_emissao", nullable = false, updatable = false)
    private LocalDate dataEmissao;

    @Column(name = "valor_total", nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal valorTotal;

    /** Sempre dia 1. */
    @Column(name = "mes_referencia", nullable = false, updatable = false)
    private LocalDate mesReferencia;

    @Column(name = "unidade_codigo", nullable = false, updatable = false, length = 30)
    private String unidadeCodigo;

    @Column(name = "unidade_nome", nullable = false, updatable = false, length = 300)
    private String unidadeNome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Situacao situacao = Situacao.ENVIADA;

    @Column(name = "analisado_em")
    private Instant analisadoEm;

    @Column(name = "analisado_por", length = 100)
    private String analisadoPor;

    @Column(name = "motivo_devolucao", length = 1000)
    private String motivoDevolucao;

    public record Dados(String numeroNota, LocalDate dataEmissao, BigDecimal valorTotal, YearMonth mesReferencia,
                        String unidadeCodigo) {
    }

    protected EnvioNota() {
    }

    public EnvioNota(Long fornecedorId, Long acessoId, Dados d, String unidadeNome, LocalDate hoje) {
        if (d.dataEmissao().isAfter(hoje)) {
            throw new RegraNegocioException("A data da emissão da nota não pode ser futura.");
        }
        this.fornecedorId = fornecedorId;
        this.acessoId = acessoId;
        this.numeroNota = d.numeroNota().strip();
        this.dataEmissao = d.dataEmissao();
        this.valorTotal = d.valorTotal();
        this.mesReferencia = d.mesReferencia().atDay(1);
        this.unidadeCodigo = d.unidadeCodigo();
        this.unidadeNome = unidadeNome;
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
            throw new RegraNegocioException("Esta nota já foi " + (situacao == Situacao.CONFERIDA ? "conferida." : "devolvida."));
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
    public String getNumeroNota() { return numeroNota; }
    public LocalDate getDataEmissao() { return dataEmissao; }
    public BigDecimal getValorTotal() { return valorTotal; }
    public LocalDate getMesReferencia() { return mesReferencia; }
    public String getUnidadeCodigo() { return unidadeCodigo; }
    public String getUnidadeNome() { return unidadeNome; }
    public Situacao getSituacao() { return situacao; }
    public Instant getAnalisadoEm() { return analisadoEm; }
    public String getAnalisadoPor() { return analisadoPor; }
    public String getMotivoDevolucao() { return motivoDevolucao; }
}

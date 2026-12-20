package br.gov.sp.defensoria.grp.frota.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.frota.dominio.TipoAtestado.Competencia;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Atestado de utilização do serviço preenchido pela Unidade (fiscal). Nasce em rascunho; enviado ao DIM fica
 * travado. Gestor/Administrador podem devolvê-lo para correção (volta a rascunho, com o motivo).
 */
@Entity
@Table(schema = "frota", name = "atestado")
public class Atestado extends EntidadeAuditavel {

    public enum Situacao { RASCUNHO, ENVIADO }

    public enum Avaliacao { SATISFATORIO, PARCIALMENTE_SATISFATORIO, INSATISFATORIO }

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15, updatable = false)
    private TipoAtestado tipo;

    @Column(name = "unidade_id", nullable = false, updatable = false)
    private Long unidadeId;

    @Column(name = "empresa_id")
    private Long empresaId;

    @Column(nullable = false, updatable = false)
    private short ano;

    @Column(nullable = false, updatable = false)
    private short mes;

    @Column(nullable = false, updatable = false)
    private short quinzena;

    @Column(name = "periodo_inicio", nullable = false, updatable = false)
    private LocalDate periodoInicio;

    @Column(name = "periodo_fim", nullable = false, updatable = false)
    private LocalDate periodoFim;

    @Column(nullable = false, updatable = false)
    private LocalDate prazo;

    @Column(name = "houve_utilizacao", nullable = false)
    private boolean houveUtilizacao;

    @Enumerated(EnumType.STRING)
    @Column(length = 25)
    private Avaliacao avaliacao;

    @Column(length = 4000)
    private String ocorrencias;

    @Column(name = "responsavel_nome", length = 150)
    private String responsavelNome;

    @Column(name = "responsavel_cargo", length = 150)
    private String responsavelCargo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Situacao situacao = Situacao.RASCUNHO;

    @Column(name = "enviado_em")
    private Instant enviadoEm;

    @Column(name = "enviado_por", length = 100)
    private String enviadoPor;

    @Column(name = "devolucao_motivo", length = 1000)
    private String devolucaoMotivo;

    @OneToMany(mappedBy = "atestado", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<VeiculoAtestado> veiculos = new ArrayList<>();

    @OneToMany(mappedBy = "atestado", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("data, id")
    private List<Corrida> corridas = new ArrayList<>();

    @OneToMany(mappedBy = "atestado", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("data, id")
    private List<Abastecimento> abastecimentos = new ArrayList<>();

    protected Atestado() {
    }

    public Atestado(TipoAtestado tipo, Long unidadeId, Competencia c) {
        this.tipo = tipo;
        this.unidadeId = unidadeId;
        this.ano = (short) c.ano();
        this.mes = (short) c.mes();
        this.quinzena = (short) c.quinzena();
        this.periodoInicio = c.inicio();
        this.periodoFim = c.fim();
        this.prazo = c.prazo();
    }

    public Competencia competencia() {
        return new Competencia(ano, mes, quinzena, periodoInicio, periodoFim, prazo);
    }

    public void exigirRascunho() {
        if (situacao != Situacao.RASCUNHO) {
            throw new RegraNegocioException("O atestado já foi enviado. Peça ao DIM para devolvê-lo se precisar corrigir.");
        }
    }

    /** Dados gerais. Os itens (veículos, corridas, abastecimentos) são trocados pelo serviço. */
    public void alterar(Long empresaId, boolean houveUtilizacao, Avaliacao avaliacao, String ocorrencias,
                        String responsavelNome, String responsavelCargo) {
        exigirRascunho();
        this.empresaId = empresaId;
        this.houveUtilizacao = tipo == TipoAtestado.LOCACAO || houveUtilizacao;
        this.avaliacao = avaliacao;
        this.ocorrencias = Textos.opcional(ocorrencias, 4000, "As ocorrências");
        this.responsavelNome = Textos.opcional(responsavelNome, 150, "O nome do responsável");
        this.responsavelCargo = Textos.opcional(responsavelCargo, 150, "O cargo do responsável");
    }

    public void validarItem(LocalDate data, String oQue) {
        if (data == null) {
            throw new RegraNegocioException("Informe a data de cada " + oQue + ".");
        }
        if (data.isBefore(periodoInicio) || data.isAfter(periodoFim)) {
            throw new RegraNegocioException("A data " + data.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                    + " está fora do período do atestado (" + competencia().descricao() + ").");
        }
    }

    /** Envia ao DIM: confere se está completo e trava. */
    public void enviar(String login, LocalDate hoje) {
        exigirRascunho();
        if (hoje.isBefore(periodoFim)) {
            throw new RegraNegocioException("O atestado só pode ser enviado depois do fim do período ("
                    + periodoFim.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ").");
        }
        if (empresaId == null) {
            throw new RegraNegocioException("Informe a empresa contratada.");
        }
        if (responsavelNome == null) {
            throw new RegraNegocioException("Informe o nome de quem atesta.");
        }
        switch (tipo) {
            case LOCACAO -> {
                if (veiculos.isEmpty()) {
                    throw new RegraNegocioException("Inclua ao menos um veículo locado no atestado.");
                }
            }
            case APLICATIVO -> {
                if (houveUtilizacao && corridas.isEmpty()) {
                    throw new RegraNegocioException("Inclua as corridas do mês ou marque que não houve utilização.");
                }
            }
            case COMBUSTIVEL -> {
                if (houveUtilizacao && abastecimentos.isEmpty()) {
                    throw new RegraNegocioException(
                            "Inclua os abastecimentos da quinzena ou marque que não houve abastecimento.");
                }
            }
        }
        if (houveUtilizacao && avaliacao == null) {
            throw new RegraNegocioException("Informe a avaliação do serviço.");
        }
        if (avaliacao != null && avaliacao != Avaliacao.SATISFATORIO && ocorrencias == null) {
            throw new RegraNegocioException("Descreva nas ocorrências o que não foi satisfatório.");
        }
        situacao = Situacao.ENVIADO;
        enviadoEm = Instant.now();
        enviadoPor = login;
        devolucaoMotivo = null;
    }

    /** Devolução pelo DIM (Gestor/Administrador) para a Unidade corrigir. */
    public void devolver(String motivo) {
        if (situacao != Situacao.ENVIADO) {
            throw new RegraNegocioException("Só atestado enviado pode ser devolvido.");
        }
        situacao = Situacao.RASCUNHO;
        devolucaoMotivo = Textos.obrigatorio(motivo, 1000, "O motivo da devolução");
        enviadoEm = null;
        enviadoPor = null;
    }

    public boolean enviadoComAtraso() {
        return enviadoEm != null && enviadoEm.atZone(java.time.ZoneId.of("America/Sao_Paulo")).toLocalDate().isAfter(prazo);
    }

    public TipoAtestado getTipo() {
        return tipo;
    }

    public Long getUnidadeId() {
        return unidadeId;
    }

    public Long getEmpresaId() {
        return empresaId;
    }

    public int getAno() {
        return ano;
    }

    public int getMes() {
        return mes;
    }

    public int getQuinzena() {
        return quinzena;
    }

    public LocalDate getPeriodoInicio() {
        return periodoInicio;
    }

    public LocalDate getPeriodoFim() {
        return periodoFim;
    }

    public LocalDate getPrazo() {
        return prazo;
    }

    public boolean isHouveUtilizacao() {
        return houveUtilizacao;
    }

    public Avaliacao getAvaliacao() {
        return avaliacao;
    }

    public String getOcorrencias() {
        return ocorrencias;
    }

    public String getResponsavelNome() {
        return responsavelNome;
    }

    public String getResponsavelCargo() {
        return responsavelCargo;
    }

    public Situacao getSituacao() {
        return situacao;
    }

    public Instant getEnviadoEm() {
        return enviadoEm;
    }

    public String getEnviadoPor() {
        return enviadoPor;
    }

    public String getDevolucaoMotivo() {
        return devolucaoMotivo;
    }

    public List<VeiculoAtestado> getVeiculos() {
        return veiculos;
    }

    public List<Corrida> getCorridas() {
        return corridas;
    }

    public List<Abastecimento> getAbastecimentos() {
        return abastecimentos;
    }
}

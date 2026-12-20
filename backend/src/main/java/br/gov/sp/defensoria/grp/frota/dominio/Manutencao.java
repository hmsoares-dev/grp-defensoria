package br.gov.sp.defensoria.grp.frota.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Revisão ou reparo de veículo próprio. */
@Entity
@Table(schema = "frota", name = "manutencao")
public class Manutencao extends EntidadeAuditavel {

    public enum Tipo { REVISAO, REPARO }

    public enum Situacao { AGENDADA, EM_ANDAMENTO, CONCLUIDA }

    @Column(name = "veiculo_id", nullable = false)
    private Long veiculoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Tipo tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Situacao situacao;

    @Column(name = "data_entrada", nullable = false)
    private LocalDate dataEntrada;

    @Column(name = "data_saida")
    private LocalDate dataSaida;

    private Integer km;

    @Column(length = 200)
    private String oficina;

    @Column(nullable = false, length = 2000)
    private String descricao;

    @Column(length = 50)
    private String documento;

    @Column(precision = 17, scale = 2)
    private BigDecimal valor;

    @Column(name = "proxima_revisao_data")
    private LocalDate proximaRevisaoData;

    @Column(name = "proxima_revisao_km")
    private Integer proximaRevisaoKm;

    public void alterar(Long veiculoId, Tipo tipo, Situacao situacao, LocalDate dataEntrada, LocalDate dataSaida,
                        Integer km, String oficina, String descricao, String documento, BigDecimal valor,
                        LocalDate proximaRevisaoData, Integer proximaRevisaoKm) {
        if (veiculoId == null || tipo == null || situacao == null) {
            throw new RegraNegocioException("Informe o veículo, o tipo (revisão ou reparo) e a situação.");
        }
        if (dataEntrada == null) {
            throw new RegraNegocioException("Informe a data de entrada (ou a data agendada).");
        }
        if (situacao != Situacao.AGENDADA && dataEntrada.isAfter(LocalDate.now())) {
            throw new RegraNegocioException("Só manutenção agendada pode ter data de entrada futura.");
        }
        if (situacao == Situacao.CONCLUIDA && dataSaida == null) {
            throw new RegraNegocioException("Informe a data de saída da manutenção concluída.");
        }
        if (dataSaida != null && dataSaida.isBefore(dataEntrada)) {
            throw new RegraNegocioException("A data de saída não pode ser antes da entrada.");
        }
        if (dataSaida != null && dataSaida.isAfter(LocalDate.now())) {
            throw new RegraNegocioException("A data de saída não pode ser futura.");
        }
        if ((km != null && km < 0) || (proximaRevisaoKm != null && proximaRevisaoKm < 0)
                || (valor != null && valor.signum() < 0)) {
            throw new RegraNegocioException("Km e valor não podem ser negativos.");
        }
        if (proximaRevisaoKm != null && km != null && proximaRevisaoKm <= km) {
            throw new RegraNegocioException("O km da próxima revisão deve ser maior que o km atual.");
        }
        this.veiculoId = veiculoId;
        this.tipo = tipo;
        this.situacao = situacao;
        this.dataEntrada = dataEntrada;
        this.dataSaida = situacao == Situacao.CONCLUIDA ? dataSaida : null;
        this.km = km;
        this.oficina = Textos.opcional(oficina, 200, "A oficina");
        this.descricao = Textos.obrigatorio(descricao, 2000, "A descrição do serviço");
        this.documento = Textos.opcional(documento, 50, "O documento (OS/nota fiscal)");
        this.valor = valor;
        this.proximaRevisaoData = proximaRevisaoData;
        this.proximaRevisaoKm = proximaRevisaoKm;
    }

    public Long getVeiculoId() {
        return veiculoId;
    }

    public Tipo getTipo() {
        return tipo;
    }

    public Situacao getSituacao() {
        return situacao;
    }

    public LocalDate getDataEntrada() {
        return dataEntrada;
    }

    public LocalDate getDataSaida() {
        return dataSaida;
    }

    public Integer getKm() {
        return km;
    }

    public String getOficina() {
        return oficina;
    }

    public String getDescricao() {
        return descricao;
    }

    public String getDocumento() {
        return documento;
    }

    public BigDecimal getValor() {
        return valor;
    }

    public LocalDate getProximaRevisaoData() {
        return proximaRevisaoData;
    }

    public Integer getProximaRevisaoKm() {
        return proximaRevisaoKm;
    }
}

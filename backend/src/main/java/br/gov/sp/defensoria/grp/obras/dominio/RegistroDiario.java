package br.gov.sp.defensoria.grp.obras.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Diário de obra: o que aconteceu na obra em um dia (clima, equipe, atividades e ocorrências). */
@Entity
@Table(schema = "obras", name = "diario")
public class RegistroDiario extends EntidadeAuditavel {

    public enum Clima { BOM, NUBLADO, CHUVA, IMPRATICAVEL }

    @Column(name = "obra_id", nullable = false, updatable = false)
    private Long obraId;

    @Column(nullable = false)
    private LocalDate data;

    @Enumerated(EnumType.STRING)
    @Column(name = "clima_manha", nullable = false, length = 20)
    private Clima climaManha;

    @Enumerated(EnumType.STRING)
    @Column(name = "clima_tarde", nullable = false, length = 20)
    private Clima climaTarde;

    @Column(nullable = false)
    private int trabalhadores;

    @Column(nullable = false, length = 4000)
    private String atividades;

    @Column(length = 4000)
    private String ocorrencias;

    @Column(length = 150)
    private String responsavel;

    protected RegistroDiario() {
    }

    public RegistroDiario(Long obraId) {
        this.obraId = obraId;
    }

    private static String texto(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    public void alterar(LocalDate data, Clima manha, Clima tarde, Integer trabalhadores, String atividades,
                        String ocorrencias, String responsavel) {
        if (data == null) {
            throw new RegraNegocioException("Informe a data do registro.");
        }
        if (data.isAfter(LocalDate.now())) {
            throw new RegraNegocioException("A data do registro não pode ser futura.");
        }
        if (manha == null || tarde == null) {
            throw new RegraNegocioException("Informe o tempo de manhã e à tarde.");
        }
        if (trabalhadores == null || trabalhadores < 0) {
            throw new RegraNegocioException("Informe quantos trabalhadores estavam na obra (zero se ninguém).");
        }
        String ativ = texto(atividades);
        if (ativ == null) {
            throw new RegraNegocioException("Descreva as atividades do dia.");
        }
        String ocor = texto(ocorrencias);
        String resp = texto(responsavel);
        if (ativ.length() > 4000 || (ocor != null && ocor.length() > 4000)) {
            throw new RegraNegocioException("Atividades e ocorrências têm no máximo 4.000 caracteres cada.");
        }
        if (resp != null && resp.length() > 150) {
            throw new RegraNegocioException("O responsável tem no máximo 150 caracteres.");
        }
        this.data = data;
        this.climaManha = manha;
        this.climaTarde = tarde;
        this.trabalhadores = trabalhadores;
        this.atividades = ativ;
        this.ocorrencias = ocor;
        this.responsavel = resp;
    }

    public Long getObraId() {
        return obraId;
    }

    public LocalDate getData() {
        return data;
    }

    public Clima getClimaManha() {
        return climaManha;
    }

    public Clima getClimaTarde() {
        return climaTarde;
    }

    public int getTrabalhadores() {
        return trabalhadores;
    }

    public String getAtividades() {
        return atividades;
    }

    public String getOcorrencias() {
        return ocorrencias;
    }

    public String getResponsavel() {
        return responsavel;
    }
}

package br.gov.sp.defensoria.grp.tabelas.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Quem assina as Autorizações de Reserva de uma UG, com a validade (configuração do sistema atual). */
@Entity
@Table(schema = "tabelas", name = "assinante_ar")
public class AssinanteAr extends EntidadeAuditavel {

    @Column(name = "unidade_gestora_id", nullable = false)
    private Long unidadeGestoraId;

    @Column(nullable = false, length = 200)
    private String nome;

    @Column(nullable = false, length = 200)
    private String cargo;

    @Column(nullable = false)
    private LocalDate inicio;

    private LocalDate fim;

    public void alterar(Long unidadeGestoraId, String nome, String cargo, LocalDate inicio, LocalDate fim) {
        this.unidadeGestoraId = unidadeGestoraId;
        this.nome = nome;
        this.cargo = cargo;
        this.inicio = inicio;
        this.fim = fim;
    }

    public Long getUnidadeGestoraId() { return unidadeGestoraId; }
    public String getNome() { return nome; }
    public String getCargo() { return cargo; }
    public LocalDate getInicio() { return inicio; }
    public LocalDate getFim() { return fim; }
}

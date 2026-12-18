package br.gov.sp.defensoria.grp.tabelas.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Substituto de quem assina as Autorizações de Reserva, por um período. */
@Entity
@Table(schema = "tabelas", name = "substituicao_ar")
public class SubstituicaoAr extends EntidadeAuditavel {

    @Column(name = "assinante_id", nullable = false)
    private Long assinanteId;

    @Column(nullable = false, length = 200)
    private String nome;

    @Column(nullable = false, length = 200)
    private String cargo;

    @Column(nullable = false)
    private LocalDate inicio;

    @Column(nullable = false)
    private LocalDate fim;

    @Column(length = 500)
    private String motivo;

    public void alterar(Long assinanteId, String nome, String cargo, LocalDate inicio, LocalDate fim, String motivo) {
        this.assinanteId = assinanteId;
        this.nome = nome;
        this.cargo = cargo;
        this.inicio = inicio;
        this.fim = fim;
        this.motivo = motivo;
    }

    public Long getAssinanteId() { return assinanteId; }
    public String getNome() { return nome; }
    public String getCargo() { return cargo; }
    public LocalDate getInicio() { return inicio; }
    public LocalDate getFim() { return fim; }
    public String getMotivo() { return motivo; }
}

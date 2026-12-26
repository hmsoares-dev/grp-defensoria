package br.gov.sp.defensoria.grp.receita.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Período em que uma {@link FonteRecurso} usou um código e um nome. Sem fim, vale daqui em diante. */
@Entity
@Table(schema = "receita", name = "nomenclatura_fonte")
public class NomenclaturaFonte extends EntidadeAuditavel {

    @Column(name = "fonte_id", nullable = false, updatable = false)
    private Long fonteId;

    @Column(nullable = false, length = 30)
    private String codigo;

    @Column(nullable = false, length = 300)
    private String descricao;

    @Column(nullable = false, updatable = false)
    private LocalDate inicio;

    private LocalDate fim;

    @Column(nullable = false, length = 500)
    private String motivo;

    protected NomenclaturaFonte() {
    }

    public NomenclaturaFonte(Long fonteId, String codigo, String descricao, LocalDate inicio, String motivo) {
        this.fonteId = fonteId;
        this.inicio = inicio;
        corrigir(codigo, descricao, motivo);
    }

    /** Só para o período que começa hoje; a trilha de auditoria guarda o que estava antes. */
    public void corrigir(String codigo, String descricao, String motivo) {
        this.codigo = codigo;
        this.descricao = descricao;
        this.motivo = motivo;
    }

    public void encerrar(LocalDate ultimoDia) {
        this.fim = ultimoDia;
    }

    public void reabrir() {
        this.fim = null;
    }

    public Long getFonteId() { return fonteId; }
    public String getCodigo() { return codigo; }
    public String getDescricao() { return descricao; }
    public LocalDate getInicio() { return inicio; }
    public LocalDate getFim() { return fim; }
    public String getMotivo() { return motivo; }
}

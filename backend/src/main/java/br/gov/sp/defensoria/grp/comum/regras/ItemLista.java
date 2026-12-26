package br.gov.sp.defensoria.grp.comum.regras;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Período em que um item de {@link ListaSistema} foi usado com um nome. Sem fim, vale daqui em diante. */
@Entity
@Table(schema = "comum", name = "item_lista")
public class ItemLista extends EntidadeAuditavel {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 40)
    private ListaSistema lista;

    @Column(nullable = false, updatable = false, length = 30)
    private String codigo;

    @Column(nullable = false, updatable = false, length = 300)
    private String descricao;

    @Column(nullable = false, updatable = false)
    private LocalDate inicio;

    private LocalDate fim;

    @Column(nullable = false, updatable = false, length = 500)
    private String motivo;

    @Column(name = "motivo_fim", length = 500)
    private String motivoFim;

    protected ItemLista() {
    }

    ItemLista(ListaSistema lista, String codigo, String descricao, LocalDate inicio, String motivo) {
        this.lista = lista;
        this.codigo = codigo;
        this.descricao = descricao;
        this.inicio = inicio;
        this.motivo = motivo.trim();
    }

    /** @param motivoFim por que deixa de ser usado; null quando só dá lugar ao período seguinte */
    void encerrar(LocalDate ultimoDia, String motivoFim) {
        this.fim = ultimoDia;
        this.motivoFim = motivoFim;
    }

    void reabrir() {
        encerrar(null, null);
    }

    boolean valeEm(LocalDate data) {
        return !data.isBefore(inicio) && (fim == null || !data.isAfter(fim));
    }

    public ListaSistema getLista() { return lista; }
    public String getCodigo() { return codigo; }
    public String getDescricao() { return descricao; }
    public LocalDate getInicio() { return inicio; }
    public LocalDate getFim() { return fim; }
    public String getMotivo() { return motivo; }
    public String getMotivoFim() { return motivoFim; }
}

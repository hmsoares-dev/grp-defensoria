package br.gov.sp.defensoria.grp.receita.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Natureza de receita (classificação orçamentária). Só naturezas analíticas recebem lançamentos. */
@Entity
@Table(schema = "receita", name = "natureza_receita")
public class NaturezaReceita extends EntidadeAuditavel {

    @Column(nullable = false, unique = true, length = 30)
    private String codigo;

    @Column(nullable = false, length = 300)
    private String descricao;

    @Column(nullable = false)
    private boolean analitica = true;

    @Column(name = "vigencia_inicio", nullable = false)
    private LocalDate vigenciaInicio;

    @Column(name = "vigencia_fim")
    private LocalDate vigenciaFim;

    protected NaturezaReceita() {
    }

    public NaturezaReceita(String codigo, String descricao, LocalDate vigenciaInicio) {
        this.codigo = codigo;
        this.descricao = descricao;
        this.vigenciaInicio = vigenciaInicio;
    }

    public NaturezaReceita(String codigo, String descricao, boolean analitica,
                           LocalDate vigenciaInicio, LocalDate vigenciaFim) {
        this(codigo, descricao, vigenciaInicio);
        this.analitica = analitica;
        this.vigenciaFim = vigenciaFim;
    }

    public void alterar(String codigo, String descricao, boolean analitica,
                        LocalDate vigenciaInicio, LocalDate vigenciaFim) {
        this.codigo = codigo;
        this.descricao = descricao;
        this.analitica = analitica;
        this.vigenciaInicio = vigenciaInicio;
        this.vigenciaFim = vigenciaFim;
    }

    public boolean vigenteEm(LocalDate data) {
        return !data.isBefore(vigenciaInicio) && (vigenciaFim == null || !data.isAfter(vigenciaFim));
    }

    public String getCodigo() {
        return codigo;
    }

    public String getDescricao() {
        return descricao;
    }

    public boolean isAnalitica() {
        return analitica;
    }

    public LocalDate getVigenciaInicio() {
        return vigenciaInicio;
    }

    public LocalDate getVigenciaFim() {
        return vigenciaFim;
    }
}

package br.gov.sp.defensoria.grp.tabelas.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Faixa de dias para o alerta de vencimento de um módulo, com os e-mails que recebem o aviso. */
@Entity
@Table(schema = "tabelas", name = "periodo_vigencia")
public class PeriodoVigencia extends EntidadeAuditavel {

    @Column(name = "modulo_id", nullable = false)
    private Long moduloId;

    @Column(name = "dias_de", nullable = false)
    private int diasDe;

    @Column(name = "dias_ate", nullable = false)
    private int diasAte;

    /** E-mails separados por vírgula. */
    @Column(nullable = false, length = 2000)
    private String emails;

    @Column(nullable = false)
    private boolean ativo = true;

    public void alterar(Long moduloId, int diasDe, int diasAte, String emails, boolean ativo) {
        this.moduloId = moduloId;
        this.diasDe = diasDe;
        this.diasAte = diasAte;
        this.emails = emails;
        this.ativo = ativo;
    }

    public Long getModuloId() { return moduloId; }
    public int getDiasDe() { return diasDe; }
    public int getDiasAte() { return diasAte; }
    public String getEmails() { return emails; }
    public boolean isAtivo() { return ativo; }
}

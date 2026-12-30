package br.gov.sp.defensoria.grp.equipamentos.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import java.time.LocalDate;

/** O que toda entrega tem, de aparelho ou de licença: com quem está, em que Unidade, desde quando e o número no SEI. */
@MappedSuperclass
public abstract class Entregue extends EntidadeAuditavel {

    @Column(length = 150)
    private String responsavel;

    @Column(length = 30)
    private String matricula;

    @Column(length = 150)
    private String cargo;

    @Column(name = "unidade_id")
    private Long unidadeId;

    @Column(name = "data_entrega", nullable = false)
    private LocalDate dataEntrega;

    @Column(length = 50)
    private String sei;

    @Column(length = 1000)
    private String observacao;

    protected void preencher(String responsavel, String matricula, String cargo, Long unidadeId, LocalDate dataEntrega,
                             String sei, String observacao) {
        this.responsavel = Textos.opcional(responsavel, 150, "O responsável");
        this.matricula = Textos.opcional(matricula, 30, "A matrícula");
        this.cargo = Textos.opcional(cargo, 150, "O cargo");
        this.unidadeId = unidadeId;
        if (dataEntrega == null) {
            throw new RegraNegocioException("Informe a data da entrega.");
        }
        this.dataEntrega = Textos.exigirPassada(dataEntrega, "A data da entrega");
        this.sei = Textos.opcional(sei, 50, "O número do SEI");
        this.observacao = Textos.opcional(observacao, 1000, "A observação");
    }

    public String getResponsavel() { return responsavel; }
    public String getMatricula() { return matricula; }
    public String getCargo() { return cargo; }
    public Long getUnidadeId() { return unidadeId; }
    public LocalDate getDataEntrega() { return dataEntrega; }
    public String getSei() { return sei; }
    public String getObservacao() { return observacao; }
}

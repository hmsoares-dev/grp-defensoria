package br.gov.sp.defensoria.grp.frota.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Empresa contratada para um serviço de transporte (locadora, aplicativo, cartão combustível ou oficina). */
@Entity
@Table(schema = "frota", name = "empresa")
public class Empresa extends EntidadeAuditavel {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Servico servico;

    @Column(nullable = false, length = 200)
    private String nome;

    @Column(length = 14)
    private String cnpj;

    @Column(name = "numero_contrato", length = 30)
    private String numeroContrato;

    @Column(name = "vigencia_fim")
    private LocalDate vigenciaFim;

    @Column(nullable = false)
    private boolean ativa = true;

    public void alterar(Servico servico, String nome, String cnpj, String numeroContrato, LocalDate vigenciaFim,
                        boolean ativa) {
        if (servico == null) {
            throw new RegraNegocioException("Informe o serviço prestado pela empresa.");
        }
        String doc = cnpj == null ? null : cnpj.replaceAll("[./\\-\\s]", "").toUpperCase();
        if (doc != null && doc.isEmpty()) {
            doc = null;
        }
        if (doc != null && !doc.matches("[0-9A-Z]{12}[0-9]{2}")) {
            throw new RegraNegocioException("CNPJ inválido: use 14 caracteres (12 letras ou números e 2 dígitos).");
        }
        this.servico = servico;
        this.nome = Textos.obrigatorio(nome, 200, "O nome da empresa");
        this.cnpj = doc;
        this.numeroContrato = Textos.opcional(numeroContrato, 30, "O número do contrato");
        this.vigenciaFim = vigenciaFim;
        this.ativa = ativa;
    }

    public Servico getServico() {
        return servico;
    }

    public String getNome() {
        return nome;
    }

    public String getCnpj() {
        return cnpj;
    }

    public String getNumeroContrato() {
        return numeroContrato;
    }

    public LocalDate getVigenciaFim() {
        return vigenciaFim;
    }

    public boolean isAtiva() {
        return ativa;
    }
}

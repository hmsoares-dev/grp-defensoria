package br.gov.sp.defensoria.grp.portal.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;

/** Pessoa autorizada a usar o portal em nome de um fornecedor. A senha e o convite ficam à parte (Credenciais). */
@Entity
@Table(schema = "portal", name = "acesso_fornecedor")
public class AcessoFornecedor extends EntidadeAuditavel {

    @Column(name = "fornecedor_id", nullable = false, updatable = false)
    private Long fornecedorId;

    @Column(nullable = false, length = 150)
    private String nome;

    @Column(nullable = false, updatable = false, length = 90)
    private String email;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "convidado_em")
    private Instant convidadoEm;

    protected AcessoFornecedor() {
    }

    public AcessoFornecedor(Long fornecedorId, String nome, String email) {
        this.fornecedorId = fornecedorId;
        this.nome = nome.strip();
        this.email = normalizar(email);
    }

    public static String normalizar(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    public void convidar(Instant agora) {
        this.convidadoEm = agora;
    }

    public void definirAtivo(boolean ativo) {
        this.ativo = ativo;
    }

    public Long getFornecedorId() { return fornecedorId; }
    public String getNome() { return nome; }
    public String getEmail() { return email; }
    public boolean isAtivo() { return ativo; }
    public Instant getConvidadoEm() { return convidadoEm; }
}

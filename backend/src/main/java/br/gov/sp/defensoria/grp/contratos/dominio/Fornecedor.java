package br.gov.sp.defensoria.grp.contratos.dominio;

import br.gov.sp.defensoria.grp.comum.Documento;
import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** Fornecedor (pessoa jurídica ou física) que pode ser parte de contratos. */
@Entity
@Table(schema = "contratos", name = "fornecedor")
public class Fornecedor extends EntidadeAuditavel {

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_pessoa", nullable = false, length = 10)
    private TipoPessoa tipoPessoa;

    @Column(nullable = false, unique = true, length = 14)
    private String documento;

    @Column(nullable = false, length = 200)
    private String nome;

    @Column(name = "nome_fantasia", length = 200)
    private String nomeFantasia;

    @Column(name = "inscricao_estadual", length = 30)
    private String inscricaoEstadual;

    @Column(name = "inscricao_municipal", length = 30)
    private String inscricaoMunicipal;

    @Column(length = 150)
    private String email;

    @Column(length = 30)
    private String telefone;

    @Column(length = 8)
    private String cep;

    @Column(length = 200)
    private String logradouro;

    @Column(length = 20)
    private String numero;

    @Column(length = 100)
    private String complemento;

    @Column(length = 100)
    private String bairro;

    @Column(length = 100)
    private String municipio;

    @Column(length = 2)
    private String uf;

    @Column(nullable = false)
    private boolean ativo = true;

    public record Dados(TipoPessoa tipoPessoa, String documento, String nome, String nomeFantasia,
                       String inscricaoEstadual, String inscricaoMunicipal, String email, String telefone, String cep,
                       String logradouro, String numero, String complemento, String bairro, String municipio,
                       String uf, boolean ativo) {
    }

    protected Fornecedor() {
    }

    public Fornecedor(Dados d) {
        definir(d);
    }

    public void alterar(Dados d) {
        definir(d);
    }

    private void definir(Dados d) {
        String doc = d.tipoPessoa() == TipoPessoa.JURIDICA
                ? Documento.somenteAlfanumericos(d.documento()) : Documento.somenteDigitos(d.documento());
        if (d.tipoPessoa() == TipoPessoa.JURIDICA && !Documento.cnpjValido(doc)) {
            throw new RegraNegocioException("CNPJ inválido.");
        }
        if (d.tipoPessoa() == TipoPessoa.FISICA && !Documento.cpfValido(doc)) {
            throw new RegraNegocioException("CPF inválido.");
        }
        String cepDigitos = Documento.somenteDigitos(d.cep());
        if (!cepDigitos.isEmpty() && cepDigitos.length() != 8) {
            throw new RegraNegocioException("CEP deve ter 8 dígitos.");
        }
        this.tipoPessoa = d.tipoPessoa();
        this.documento = doc;
        this.nome = d.nome().trim();
        this.nomeFantasia = d.tipoPessoa() == TipoPessoa.JURIDICA ? vazioComoNulo(d.nomeFantasia()) : null;
        this.inscricaoEstadual = vazioComoNulo(d.inscricaoEstadual());
        this.inscricaoMunicipal = vazioComoNulo(d.inscricaoMunicipal());
        this.email = vazioComoNulo(d.email());
        this.telefone = vazioComoNulo(d.telefone());
        this.cep = cepDigitos.isEmpty() ? null : cepDigitos;
        this.logradouro = vazioComoNulo(d.logradouro());
        this.numero = vazioComoNulo(d.numero());
        this.complemento = vazioComoNulo(d.complemento());
        this.bairro = vazioComoNulo(d.bairro());
        this.municipio = vazioComoNulo(d.municipio());
        this.uf = d.uf() == null || d.uf().isBlank() ? null : d.uf().trim().toUpperCase();
        this.ativo = d.ativo();
    }

    static String vazioComoNulo(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    public TipoPessoa getTipoPessoa() { return tipoPessoa; }
    public String getDocumento() { return documento; }
    public String getNome() { return nome; }
    public String getNomeFantasia() { return nomeFantasia; }
    public String getInscricaoEstadual() { return inscricaoEstadual; }
    public String getInscricaoMunicipal() { return inscricaoMunicipal; }
    public String getEmail() { return email; }
    public String getTelefone() { return telefone; }
    public String getCep() { return cep; }
    public String getLogradouro() { return logradouro; }
    public String getNumero() { return numero; }
    public String getComplemento() { return complemento; }
    public String getBairro() { return bairro; }
    public String getMunicipio() { return municipio; }
    public String getUf() { return uf; }
    public boolean isAtivo() { return ativo; }
}

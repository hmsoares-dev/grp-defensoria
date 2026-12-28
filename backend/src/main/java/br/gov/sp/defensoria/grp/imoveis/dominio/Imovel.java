package br.gov.sp.defensoria.grp.imoveis.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.hibernate.annotations.Formula;

/** Imóvel ocupado por uma Unidade da Defensoria; o tipo vem da tabela de apoio e funciona como próprio, cedido ou alugado. */
@Entity
@Table(schema = "imoveis", name = "imovel")
public class Imovel extends EntidadeAuditavel {

    /** O que se digita no cadastro do imóvel (as características ficam à parte). */
    public record Dados(String nome, String sigla, Long regionalId, Set<Long> unidades, Long tipoImovelId, Boolean ativo, String cep,
                        String logradouro, String numero, String complemento, String bairro, String municipio,
                        String uf, String matricula, String cartorio, String inscricaoIptu, String proprietario,
                        String instrumentoCessao, LocalDate cessaoFim, LocalDate dataOcupacao,
                        LocalDate dataDesocupacao, BigDecimal valorImovel, BigDecimal areaTerreno,
                        BigDecimal areaConstruida, Integer pisos, Integer elevadores, Integer vagasServidores,
                        Integer vagasVisitantes, Integer vagasPcd, Integer acessosEntrada, String observacao) {
    }

    private static final Pattern CEP = Pattern.compile("\\d{5}-?\\d{3}");
    private static final Pattern UF = Pattern.compile("[A-Z]{2}");

    @Column(nullable = false, length = 150)
    private String nome;

    @Column(length = 20)
    private String sigla;

    /** Regional escolhida na tela; vale quando as Unidades não dizem qual é. */
    @Column(name = "regional_id")
    private Long regionalId;

    /** Regional das Unidades que ficam no imóvel, quando é uma só. */
    @Formula("(SELECT CASE WHEN count(DISTINCT unidades.regional_de(iu.unidade_id)) = 1 THEN min(unidades.regional_de(iu.unidade_id)) END"
            + " FROM imoveis.imovel_unidade iu WHERE iu.imovel_id = id)")
    private Long regionalDasUnidades;

    /** Unidades da Defensoria que ficam no imóvel. */
    @ElementCollection
    @CollectionTable(schema = "imoveis", name = "imovel_unidade", joinColumns = @JoinColumn(name = "imovel_id"))
    @Column(name = "unidade_id", nullable = false)
    private Set<Long> unidades = new HashSet<>();

    @Column(name = "tipo_imovel_id", nullable = false)
    private Long tipoImovelId;

    /** Natureza do tipo do imóvel (próprio, cedido ou alugado), copiada do tipo ao salvar. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Ocupacao ocupacao;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(length = 9)
    private String cep;

    @Column(length = 200)
    private String logradouro;

    @Column(length = 20)
    private String numero;

    @Column(length = 100)
    private String complemento;

    @Column(length = 100)
    private String bairro;

    @Column(nullable = false, length = 100)
    private String municipio;

    @Column(nullable = false, length = 2)
    private String uf;

    @Column(length = 50)
    private String matricula;

    @Column(length = 150)
    private String cartorio;

    @Column(name = "inscricao_iptu", length = 50)
    private String inscricaoIptu;

    @Column(length = 200)
    private String proprietario;

    @Column(name = "instrumento_cessao", length = 100)
    private String instrumentoCessao;

    @Column(name = "cessao_fim")
    private LocalDate cessaoFim;

    @Column(name = "data_ocupacao")
    private LocalDate dataOcupacao;

    @Column(name = "data_desocupacao")
    private LocalDate dataDesocupacao;

    @Column(name = "valor_imovel", precision = 15, scale = 2)
    private BigDecimal valorImovel;

    @Column(name = "area_terreno", precision = 12, scale = 2)
    private BigDecimal areaTerreno;

    @Column(name = "area_construida", precision = 12, scale = 2)
    private BigDecimal areaConstruida;

    private Short pisos;

    private Short elevadores;

    @Column(name = "vagas_servidores")
    private Short vagasServidores;

    @Column(name = "vagas_visitantes")
    private Short vagasVisitantes;

    @Column(name = "vagas_pcd")
    private Short vagasPcd;

    @Column(name = "acessos_entrada")
    private Short acessosEntrada;

    @Column(length = 2000)
    private String observacao;

    @ElementCollection
    @CollectionTable(schema = "imoveis", name = "imovel_caracteristica", joinColumns = @JoinColumn(name = "imovel_id"))
    @MapKeyColumn(name = "caracteristica_id")
    @Column(name = "valor", nullable = false, length = 200)
    private Map<Long, String> caracteristicas = new HashMap<>();

    /** @param natureza como funciona o tipo escolhido (vem da tabela de tipos de imóvel) */
    public void alterar(Dados d, Ocupacao natureza) {
        this.nome = Textos.obrigatorio(d.nome(), 150, "O nome da Unidade");
        this.sigla = Textos.opcional(d.sigla(), 20, "A sigla");
        this.regionalId = d.regionalId();
        definirUnidades(d.unidades() == null ? Set.of() : d.unidades());
        this.tipoImovelId = Textos.exigir(d.tipoImovelId(), "O tipo do imóvel");
        this.ocupacao = Textos.exigir(natureza, "O tipo do imóvel");
        this.ativo = d.ativo() == null || d.ativo();
        String c = Textos.opcional(d.cep(), 9, "O CEP");
        if (c != null && !CEP.matcher(c).matches()) {
            throw new RegraNegocioException("CEP inválido: use 00000-000.");
        }
        this.cep = c == null ? null : c.replace("-", "").replaceFirst("(\\d{5})(\\d{3})", "$1-$2");
        this.logradouro = Textos.opcional(d.logradouro(), 200, "O logradouro");
        this.numero = Textos.opcional(d.numero(), 20, "O número");
        this.complemento = Textos.opcional(d.complemento(), 100, "O complemento");
        this.bairro = Textos.opcional(d.bairro(), 100, "O bairro");
        this.municipio = Textos.obrigatorio(d.municipio(), 100, "O município");
        String u = d.uf() == null || d.uf().isBlank() ? "SP" : d.uf().trim().toUpperCase();
        if (!UF.matcher(u).matches()) {
            throw new RegraNegocioException("UF inválida.");
        }
        this.uf = u;
        this.matricula = Textos.opcional(d.matricula(), 50, "A matrícula");
        this.cartorio = Textos.opcional(d.cartorio(), 150, "O cartório");
        this.inscricaoIptu = Textos.opcional(d.inscricaoIptu(), 50, "A inscrição do IPTU");
        this.proprietario = ocupacao == Ocupacao.PROPRIO ? null
                : Textos.opcional(d.proprietario(), 200, ocupacao == Ocupacao.ALUGADO ? "O locador" : "O cedente");
        this.instrumentoCessao = ocupacao == Ocupacao.CEDIDO
                ? Textos.opcional(d.instrumentoCessao(), 100, "O termo de cessão") : null;
        this.cessaoFim = ocupacao == Ocupacao.CEDIDO ? d.cessaoFim() : null;
        this.dataOcupacao = d.dataOcupacao();
        this.dataDesocupacao = d.dataDesocupacao();
        if (dataOcupacao != null && dataDesocupacao != null && dataDesocupacao.isBefore(dataOcupacao)) {
            throw new RegraNegocioException("A desocupação não pode ser antes da ocupação.");
        }
        this.valorImovel = Textos.naoNegativo(d.valorImovel(), "O valor do imóvel");
        this.areaTerreno = Textos.naoNegativo(d.areaTerreno(), "A metragem total");
        this.areaConstruida = Textos.naoNegativo(d.areaConstruida(), "A área construída");
        this.pisos = Textos.quantidade(d.pisos(), "A quantidade de pisos");
        this.elevadores = Textos.quantidade(d.elevadores(), "A quantidade de elevadores");
        this.vagasServidores = Textos.quantidade(d.vagasServidores(), "As vagas de servidores/defensores");
        this.vagasVisitantes = Textos.quantidade(d.vagasVisitantes(), "As vagas de visitantes");
        this.vagasPcd = Textos.quantidade(d.vagasPcd(), "As vagas para PCD");
        this.acessosEntrada = Textos.quantidade(d.acessosEntrada(), "Os acessos de entrada");
        this.observacao = Textos.opcional(d.observacao(), 2000, "A observação");
    }

    private void definirUnidades(Set<Long> escolhidas) {
        unidades.retainAll(escolhidas);
        unidades.addAll(escolhidas);
    }

    public Set<Long> getUnidades() {
        return Set.copyOf(unidades);
    }

    /** Troca as características pelas informadas (só as respondidas). */
    public void definirCaracteristicas(Map<Long, String> respostas) {
        caracteristicas.clear();
        caracteristicas.putAll(respostas);
    }

    public Map<Long, String> getCaracteristicas() {
        return Map.copyOf(caracteristicas);
    }

    public String getNome() {
        return nome;
    }

    public String getSigla() {
        return sigla;
    }

    /** A Regional das Unidades do imóvel ou, sem elas (ou com mais de uma), a escolhida na tela. */
    public Long getRegionalId() {
        return regionalDasUnidades != null ? regionalDasUnidades : regionalId;
    }

    public Long getTipoImovelId() {
        return tipoImovelId;
    }

    public Ocupacao getOcupacao() {
        return ocupacao;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public String getCep() {
        return cep;
    }

    public String getLogradouro() {
        return logradouro;
    }

    public String getNumero() {
        return numero;
    }

    public String getComplemento() {
        return complemento;
    }

    public String getBairro() {
        return bairro;
    }

    public String getMunicipio() {
        return municipio;
    }

    public String getUf() {
        return uf;
    }

    public String getMatricula() {
        return matricula;
    }

    public String getCartorio() {
        return cartorio;
    }

    public String getInscricaoIptu() {
        return inscricaoIptu;
    }

    public String getProprietario() {
        return proprietario;
    }

    public String getInstrumentoCessao() {
        return instrumentoCessao;
    }

    public LocalDate getCessaoFim() {
        return cessaoFim;
    }

    public LocalDate getDataOcupacao() {
        return dataOcupacao;
    }

    public LocalDate getDataDesocupacao() {
        return dataDesocupacao;
    }

    public BigDecimal getValorImovel() {
        return valorImovel;
    }

    public BigDecimal getAreaTerreno() {
        return areaTerreno;
    }

    public BigDecimal getAreaConstruida() {
        return areaConstruida;
    }

    public Short getPisos() {
        return pisos;
    }

    public Short getElevadores() {
        return elevadores;
    }

    public Short getVagasServidores() {
        return vagasServidores;
    }

    public Short getVagasVisitantes() {
        return vagasVisitantes;
    }

    public Short getVagasPcd() {
        return vagasPcd;
    }

    public Short getAcessosEntrada() {
        return acessosEntrada;
    }

    public String getObservacao() {
        return observacao;
    }

    /** Endereço numa linha, para listas. */
    public String enderecoResumido() {
        StringBuilder s = new StringBuilder();
        if (logradouro != null) {
            s.append(logradouro);
            if (numero != null) {
                s.append(", ").append(numero);
            }
            s.append(" · ");
        }
        return s.append(municipio).append("/").append(uf).toString();
    }
}

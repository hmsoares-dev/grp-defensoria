package br.gov.sp.defensoria.grp.controleinterno.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Processo do TCE-SP (TC) em que os apontamentos foram feitos: contas anuais, contrato, representação... */
@Entity
@Table(schema = "controle_interno", name = "processo_tce")
public class ProcessoTce extends EntidadeAuditavel {

    /** Processo eletrônico: TC-002036.989.24-2. */
    private static final Pattern ELETRONICO = Pattern.compile("(?:TC-?)?0*(\\d{1,6})\\.(\\d{3})\\.(\\d{2})-(\\d)");
    /** Processo em papel: TC-002066/026/15. */
    private static final Pattern PAPEL = Pattern.compile("(?:TC-?)?0*(\\d{1,6})/(\\d{3})/(\\d{2})");

    @Column(nullable = false, length = 30)
    private String numero;

    @Column(nullable = false, length = 30)
    private String tipo;

    private Integer exercicio;

    @Column(nullable = false, length = 500)
    private String assunto;

    @Column(length = 150)
    private String relator;

    @Column(length = 100)
    private String fiscalizacao;

    @Column(length = 30)
    private String resultado;

    @Column(name = "data_decisao")
    private LocalDate dataDecisao;

    @Column(length = 500)
    private String link;

    @Column(length = 2000)
    private String observacao;

    /** @param fiscalizacao diretoria do Tribunal que fiscaliza, como GDF-6
     *  @param resultado do julgamento; nulo enquanto não houver */
    public record Dados(String numero, String tipo, Integer exercicio, String assunto, String relator, String fiscalizacao,
                        String resultado, LocalDate dataDecisao, String link, String observacao) {
    }

    protected ProcessoTce() {
    }

    public ProcessoTce(Dados d) {
        alterar(d);
    }

    public final void alterar(Dados d) {
        this.numero = normalizarNumero(d.numero());
        this.tipo = d.tipo();
        if (d.exercicio() != null && (d.exercicio() < 1990 || d.exercicio() > 2100)) {
            throw new RegraNegocioException("Informe o exercício com quatro algarismos, como 2024.");
        }
        this.exercicio = d.exercicio();
        this.assunto = Textos.obrigatorio(d.assunto(), 500, "O assunto");
        this.relator = Textos.opcional(d.relator(), 150, "O relator");
        this.fiscalizacao = Textos.opcional(d.fiscalizacao(), 100, "A diretoria de fiscalização");
        this.resultado = Textos.opcional(d.resultado(), 30, "O resultado");
        if (d.dataDecisao() != null && d.dataDecisao().isAfter(LocalDate.now())) {
            throw new RegraNegocioException("A data da decisão não pode ser futura.");
        }
        if (resultado != null && d.dataDecisao() == null) {
            throw new RegraNegocioException("Informe a data da decisão.");
        }
        this.dataDecisao = d.dataDecisao();
        this.link = Textos.opcional(d.link(), 500, "O link");
        if (link != null && !link.matches("(?i)https?://\\S+")) {
            throw new RegraNegocioException("O link precisa começar com https://.");
        }
        this.observacao = Textos.opcional(d.observacao(), 2000, "A observação");
    }

    /** "2036.989.24-2" e "TC-00002036.989.24-2" viram "TC-002036.989.24-2", para o mesmo processo não entrar duas vezes. */
    public static String normalizarNumero(String digitado) {
        String n = digitado == null ? "" : digitado.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        Matcher e = ELETRONICO.matcher(n);
        if (e.matches()) {
            return "TC-%06d.%s.%s-%s".formatted(Integer.parseInt(e.group(1)), e.group(2), e.group(3), e.group(4));
        }
        Matcher p = PAPEL.matcher(n);
        if (p.matches()) {
            return "TC-%06d/%s/%s".formatted(Integer.parseInt(p.group(1)), p.group(2), p.group(3));
        }
        throw new RegraNegocioException("Informe o número do processo como no TCE-SP: TC-002036.989.24-2 ou, nos antigos, TC-002066/026/15.");
    }

    public String getNumero() { return numero; }
    public String getTipo() { return tipo; }
    public Integer getExercicio() { return exercicio; }
    public String getAssunto() { return assunto; }
    public String getRelator() { return relator; }
    public String getFiscalizacao() { return fiscalizacao; }
    public String getResultado() { return resultado; }
    public LocalDate getDataDecisao() { return dataDecisao; }
    public String getLink() { return link; }
    public String getObservacao() { return observacao; }
}

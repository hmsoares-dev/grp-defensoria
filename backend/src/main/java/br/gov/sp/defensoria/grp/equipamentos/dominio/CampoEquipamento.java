package br.gov.sp.defensoria.grp.equipamentos.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.hibernate.annotations.BatchSize;

/** Campo que o Administrador criou para um tipo de equipamento, como "Tamanho da tela" no notebook. */
@Entity
@Table(schema = "equipamentos", name = "campo_equipamento")
public class CampoEquipamento extends EntidadeAuditavel {

    /** Não muda depois de criado: os valores já gravados dependem dele. */
    public enum Formato { TEXTO, NUMERO, DATA, SIM_NAO, LISTA }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tipo_id", nullable = false, updatable = false)
    private TipoEquipamento tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private Formato formato;

    @OneToMany(mappedBy = "campo", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("inicio DESC")
    @BatchSize(size = 100)
    private List<VigenciaCampo> periodos = new ArrayList<>();

    protected CampoEquipamento() {
    }

    CampoEquipamento(TipoEquipamento tipo, Formato formato, VigenciaCampo.Dados d, LocalDate inicio, String motivo) {
        if (formato == null) {
            throw new RegraNegocioException("Escolha o formato do campo.");
        }
        this.tipo = tipo;
        this.formato = formato;
        periodos.add(new VigenciaCampo(this, d, inicio, motivo));
    }

    void mudar(VigenciaCampo.Dados d, LocalDate inicio, String motivo) {
        Periodo.mudar(periodos, new VigenciaCampo(this, d, inicio, motivo));
    }

    public void encerrar(LocalDate aPartirDe, String motivo) {
        Periodo.encerrar(periodos, aPartirDe, motivo);
    }

    public void cancelarMarcada() {
        Periodo.cancelarMarcada(periodos);
    }

    public Optional<VigenciaCampo> em(LocalDate data) {
        return periodos.stream().filter(p -> p.valeEm(data)).findFirst();
    }

    /** O que vale para o termo da data. O campo criado depois da entrega entra; o que já tinha saído de uso, não. */
    public Optional<VigenciaCampo> noTermo(LocalDate data) {
        return Optional.of(Periodo.noDia(periodos, data)).filter(p -> !p.terminaAntesDe(data) && p.isNoTermo());
    }

    /** Confere o que foi digitado e devolve como fica gravado; nulo se está vazio. */
    String normalizar(VigenciaCampo regra, String digitado, String anterior) {
        String v = Textos.opcional(digitado, 500, "O campo " + regra.getNome());
        if (v == null) {
            return null;
        }
        return switch (formato) {
            case TEXTO -> v;
            case NUMERO -> numero(regra, v);
            case DATA -> data(regra, v);
            case SIM_NAO -> {
                if (!v.equals("SIM") && !v.equals("NAO")) {
                    throw new RegraNegocioException("Escolha sim ou não em " + regra.getNome() + ".");
                }
                yield v;
            }
            case LISTA -> {
                if (!regra.getOpcoes().contains(v) && !v.equals(anterior)) {
                    throw new RegraNegocioException("Escolha na lista: " + regra.getNome() + ".");
                }
                yield v;
            }
        };
    }

    /** "1.234,5" vira "1234.5". O ponto só separa os decimais quando não pode ser de milhar: "15.6", mas não "1.500". */
    private static String numero(VigenciaCampo regra, String v) {
        String n = v.contains(",") || v.matches("-?\\d{1,3}(\\.\\d{3})+") ? v.replace(".", "").replace(',', '.') : v;
        if (!n.matches("-?\\d{1,15}(\\.\\d{1,6})?")) {
            throw new RegraNegocioException("Informe só o número em " + regra.getNome() + ".");
        }
        BigDecimal b = new BigDecimal(n).stripTrailingZeros();
        return b.scale() < 0 ? b.setScale(0).toPlainString() : b.toPlainString();
    }

    private static String data(VigenciaCampo regra, String v) {
        try {
            return LocalDate.parse(v).toString();
        } catch (DateTimeParseException e) {
            throw new RegraNegocioException("Informe uma data válida em " + regra.getNome() + ".");
        }
    }

    /** O valor gravado como a pessoa lê. */
    public String exibir(String valor) {
        return switch (formato) {
            case NUMERO -> valor.replace('.', ',');
            case DATA -> Textos.data(LocalDate.parse(valor));
            case SIM_NAO -> valor.equals("SIM") ? "Sim" : "Não";
            default -> valor;
        };
    }

    /** O nome de hoje, ou o último ou o próximo, se não está em uso. */
    public String getNome() {
        return Periodo.noDia(periodos, LocalDate.now()).getNome();
    }

    public TipoEquipamento getTipo() { return tipo; }
    public Formato getFormato() { return formato; }
    public List<VigenciaCampo> getPeriodos() { return periodos; }
}

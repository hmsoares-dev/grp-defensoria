package br.gov.sp.defensoria.grp.equipamentos.dominio;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Nome e regras de um campo em um período. */
@Entity
@Table(schema = "equipamentos", name = "vigencia_campo")
public class VigenciaCampo extends Periodo {

    /** @param unico dois equipamentos do mesmo tipo não podem ter o mesmo valor
     *  @param noTermo se aparece nos termos de recebimento e de devolução
     *  @param opcoes só no formato lista */
    public record Dados(String nome, boolean obrigatorio, boolean unico, boolean noTermo, Integer ordem, List<String> opcoes) {
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "campo_id", nullable = false, updatable = false)
    private CampoEquipamento campo;

    @Column(nullable = false, length = 60)
    private String nome;

    @Column(nullable = false)
    private boolean obrigatorio;

    @Column(nullable = false)
    private boolean unico;

    @Column(name = "no_termo", nullable = false)
    private boolean noTermo;

    @Column(nullable = false)
    private int ordem;

    @Column(length = 4000)
    private String opcoes;

    protected VigenciaCampo() {
    }

    VigenciaCampo(CampoEquipamento campo, Dados d, LocalDate inicio, String motivo) {
        super(inicio, motivo);
        this.campo = campo;
        this.nome = Textos.obrigatorio(d.nome(), 60, "O nome do campo");
        this.obrigatorio = d.obrigatorio();
        this.unico = d.unico();
        this.noTermo = d.noTermo();
        if (d.ordem() == null || d.ordem() < 1 || d.ordem() > 999) {
            throw new RegraNegocioException("Informe a posição na tela: um número de 1 a 999.");
        }
        this.ordem = d.ordem();
        this.opcoes = campo.getFormato() == CampoEquipamento.Formato.LISTA ? opcoes(d.opcoes()) : null;
        if (unico && (campo.getFormato() == CampoEquipamento.Formato.LISTA || campo.getFormato() == CampoEquipamento.Formato.SIM_NAO)) {
            throw new RegraNegocioException("Só texto, número e data podem ser marcados como “não pode repetir”.");
        }
    }

    private static String opcoes(List<String> digitadas) {
        List<String> limpas = (digitadas == null ? List.<String>of() : digitadas).stream().filter(Objects::nonNull).map(String::trim)
                .filter(o -> !o.isEmpty()).distinct().toList();
        if (limpas.size() < 2) {
            throw new RegraNegocioException("Informe pelo menos duas opções, uma em cada linha.");
        }
        if (limpas.stream().anyMatch(o -> o.length() > 100 || o.contains("\n"))) {
            throw new RegraNegocioException("Cada opção tem no máximo 100 caracteres.");
        }
        return Textos.obrigatorio(String.join("\n", limpas), 4000, "O conjunto de opções");
    }

    @Override
    void copiar(Periodo outro) {
        VigenciaCampo o = (VigenciaCampo) outro;
        this.nome = o.nome;
        this.obrigatorio = o.obrigatorio;
        this.unico = o.unico;
        this.noTermo = o.noTermo;
        this.ordem = o.ordem;
        this.opcoes = o.opcoes;
    }

    public String getNome() { return nome; }
    public boolean isObrigatorio() { return obrigatorio; }
    public boolean isUnico() { return unico; }
    public boolean isNoTermo() { return noTermo; }
    public int getOrdem() { return ordem; }
    public List<String> getOpcoes() { return opcoes == null ? List.of() : List.of(opcoes.split("\n")); }
}

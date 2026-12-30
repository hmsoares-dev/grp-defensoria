package br.gov.sp.defensoria.grp.equipamentos.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.BatchSize;

/** Tipo de equipamento (telefone celular, modem, notebook...), que o Administrador mantém em Tabelas, com os campos próprios. */
@Entity
@Table(schema = "equipamentos", name = "tipo_equipamento")
public class TipoEquipamento extends EntidadeAuditavel {

    @OneToMany(mappedBy = "tipo", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("inicio DESC")
    @BatchSize(size = 100)
    private List<VigenciaTipo> periodos = new ArrayList<>();

    @OneToMany(mappedBy = "tipo", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    @BatchSize(size = 100)
    private List<CampoEquipamento> campos = new ArrayList<>();

    protected TipoEquipamento() {
    }

    public TipoEquipamento(VigenciaTipo.Dados d, LocalDate inicio, String motivo) {
        periodos.add(new VigenciaTipo(this, d, inicio, motivo));
    }

    public void mudar(VigenciaTipo.Dados d, LocalDate inicio, String motivo) {
        Periodo.mudar(periodos, new VigenciaTipo(this, d, inicio, motivo));
    }

    public void encerrar(LocalDate aPartirDe, String motivo) {
        Periodo.encerrar(periodos, aPartirDe, motivo);
    }

    public void cancelarMarcada() {
        Periodo.cancelarMarcada(periodos);
    }

    public boolean emUso(LocalDate data) {
        return periodos.stream().anyMatch(p -> p.valeEm(data));
    }

    /** Como o tipo é chamado na data, mesmo que já tenha saído de uso. */
    public VigenciaTipo noDia(LocalDate data) {
        return Periodo.noDia(periodos, data);
    }

    /** Se outro tipo com esse nome confundiria quem escolhe. */
    public boolean temNome(String nome, LocalDate aPartirDe) {
        return periodos.stream().anyMatch(p -> !p.terminaAntesDe(aPartirDe)
                && (p.getNome().equalsIgnoreCase(nome.trim()) || p.getPlural().equalsIgnoreCase(nome.trim())));
    }

    public CampoEquipamento incluirCampo(CampoEquipamento.Formato formato, VigenciaCampo.Dados d, LocalDate inicio, String motivo) {
        CampoEquipamento c = new CampoEquipamento(this, formato, d, inicio, motivo);
        exigirNomeLivre(c, d.nome(), inicio);
        campos.add(c);
        return c;
    }

    public void mudarCampo(CampoEquipamento c, VigenciaCampo.Dados d, LocalDate inicio, String motivo) {
        c.mudar(d, inicio, motivo);
        exigirNomeLivre(c, d.nome(), inicio);
    }

    private void exigirNomeLivre(CampoEquipamento c, String nome, LocalDate inicio) {
        if (campos.stream().filter(o -> o != c).flatMap(o -> o.getPeriodos().stream())
                .anyMatch(p -> !p.terminaAntesDe(inicio) && p.getNome().equalsIgnoreCase(nome.trim()))) {
            throw new RegraNegocioException("Este tipo já tem um campo com esse nome.");
        }
    }

    /** O nome de hoje. */
    public String getNome() {
        return noDia(LocalDate.now()).getNome();
    }

    public List<VigenciaTipo> getPeriodos() { return periodos; }
    public List<CampoEquipamento> getCampos() { return campos; }
}

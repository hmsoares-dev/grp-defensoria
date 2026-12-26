package br.gov.sp.defensoria.grp.contratos.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Imposto ou contribuição que pode ser retido no pagamento ao fornecedor (Tabelas, Retenção de impostos), com os
 * períodos de uso. O valor retido é lançado em cada pagamento: o GRP não calcula imposto.
 */
@Entity
@Table(schema = "contratos", name = "tributo_retencao")
public class TributoRetencao extends EntidadeAuditavel {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Column(nullable = false, length = 100)
    private String nome;

    @Column(length = 500)
    private String descricao;

    @OneToMany(mappedBy = "tributo", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("inicio DESC")
    private List<VigenciaTributo> vigencias = new ArrayList<>();

    protected TributoRetencao() {
    }

    public TributoRetencao(String nome, String descricao, LocalDate inicio, String motivo, LocalDate hoje) {
        descrever(nome, descricao);
        exigirNaoPassado(inicio, hoje);
        vigencias.add(new VigenciaTributo(this, inicio, motivo));
    }

    public void descrever(String nome, String descricao) {
        this.nome = nome.trim();
        this.descricao = Fornecedor.vazioComoNulo(descricao);
    }

    public boolean emUso(LocalDate data) {
        return vigencias.stream().anyMatch(a -> a.valeEm(data));
    }

    /** Volta a ser usado a partir de "inicio", depois de encerrado. */
    public void retomar(LocalDate inicio, String motivo, LocalDate hoje) {
        exigirNaoPassado(inicio, hoje);
        exigirSemMarcada(hoje);
        ultima().ifPresent(a -> {
            if (a.getFim() == null) {
                throw new RegraNegocioException("Este imposto já está em uso.");
            }
            if (!inicio.isAfter(a.getFim())) {
                throw new RegraNegocioException("Escolha uma data depois de " + a.getFim().format(DATA) + ".");
            }
        });
        vigencias.addFirst(new VigenciaTributo(this, inicio, motivo));
    }

    /** Deixa de ser usado em "aPartirDe". */
    public void encerrar(LocalDate aPartirDe, LocalDate hoje) {
        exigirNaoPassado(aPartirDe, hoje);
        exigirSemMarcada(hoje);
        VigenciaTributo a = ultima().filter(x -> x.getFim() == null)
                .orElseThrow(() -> new RegraNegocioException("Este imposto já tem data de fim."));
        if (!aPartirDe.isAfter(a.getInicio())) {
            throw new RegraNegocioException("Escolha uma data depois de " + a.getInicio().format(DATA) + ".");
        }
        a.encerrar(aPartirDe.minusDays(1));
    }

    private Optional<VigenciaTributo> ultima() {
        return vigencias.stream().max(java.util.Comparator.comparing(VigenciaTributo::getInicio));
    }

    private void exigirSemMarcada(LocalDate hoje) {
        ultima().filter(a -> a.getInicio().isAfter(hoje)).ifPresent(a -> {
            throw new RegraNegocioException("Este imposto já tem início marcado para " + a.getInicio().format(DATA)
                    + ". Espere essa data para mudar de novo.");
        });
    }

    private static void exigirNaoPassado(LocalDate data, LocalDate hoje) {
        if (data.isBefore(hoje)) {
            throw new RegraNegocioException("A mudança só pode valer a partir de hoje: o que já foi pago não muda.");
        }
    }

    public String getNome() { return nome; }
    public String getDescricao() { return descricao; }
    /** Da mais nova para a mais antiga. */
    public List<VigenciaTributo> getVigencias() { return List.copyOf(vigencias); }
}

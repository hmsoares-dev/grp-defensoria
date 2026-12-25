package br.gov.sp.defensoria.grp.contratos.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Imposto ou contribuição retido no pagamento ao fornecedor (Tabelas, Retenção de impostos), com a alíquota de cada
 * período. Uma alíquota nova só vale de hoje em diante; a anterior fica no histórico.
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
    private List<AliquotaTributo> aliquotas = new ArrayList<>();

    protected TributoRetencao() {
    }

    public TributoRetencao(String nome, String descricao, BigDecimal aliquota, LocalDate inicio, String motivo, LocalDate hoje) {
        descrever(nome, descricao);
        exigirNaoPassado(inicio, hoje);
        aliquotas.add(new AliquotaTributo(this, aliquota, inicio, motivo));
    }

    public void descrever(String nome, String descricao) {
        this.nome = nome.trim();
        this.descricao = Fornecedor.vazioComoNulo(descricao);
    }

    /** Alíquota em vigor na data; vazio se o tributo não era usado nela. */
    public Optional<AliquotaTributo> em(LocalDate data) {
        return aliquotas.stream().filter(a -> a.valeEm(data)).findFirst();
    }

    /** Nova alíquota a partir de "inicio"; também retoma o uso de um tributo encerrado. */
    public AliquotaTributo mudar(BigDecimal aliquota, LocalDate inicio, String motivo, LocalDate hoje) {
        exigirNaoPassado(inicio, hoje);
        exigirSemMarcada(hoje);
        Optional<AliquotaTributo> atual = ultima();
        if (atual.isPresent()) {
            AliquotaTributo a = atual.get();
            if (!inicio.isAfter(a.getInicio()) || a.getFim() != null && !inicio.isAfter(a.getFim())) {
                throw new RegraNegocioException("Escolha uma data depois de "
                        + (a.getFim() != null ? a.getFim() : a.getInicio()).format(DATA) + ".");
            }
            if (a.getFim() == null) {
                if (a.getAliquota().compareTo(aliquota) == 0) {
                    throw new RegraNegocioException("Esta já é a alíquota atual.");
                }
                a.encerrar(inicio.minusDays(1));
            }
        }
        AliquotaTributo nova = new AliquotaTributo(this, aliquota, inicio, motivo);
        aliquotas.addFirst(nova);
        return nova;
    }

    /** Deixa de ser usado em "aPartirDe". */
    public void encerrar(LocalDate aPartirDe, LocalDate hoje) {
        exigirNaoPassado(aPartirDe, hoje);
        exigirSemMarcada(hoje);
        AliquotaTributo a = ultima().filter(x -> x.getFim() == null)
                .orElseThrow(() -> new RegraNegocioException("Este imposto já tem data de fim."));
        if (!aPartirDe.isAfter(a.getInicio())) {
            throw new RegraNegocioException("Escolha uma data depois de " + a.getInicio().format(DATA) + ".");
        }
        a.encerrar(aPartirDe.minusDays(1));
    }

    private Optional<AliquotaTributo> ultima() {
        return aliquotas.stream().max(java.util.Comparator.comparing(AliquotaTributo::getInicio));
    }

    private void exigirSemMarcada(LocalDate hoje) {
        ultima().filter(a -> a.getInicio().isAfter(hoje)).ifPresent(a -> {
            throw new RegraNegocioException("Já existe uma alíquota marcada para " + a.getInicio().format(DATA)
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
    public List<AliquotaTributo> getAliquotas() { return List.copyOf(aliquotas); }
}

package br.gov.sp.defensoria.grp.unidades.dominio;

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

/**
 * Unidade ou Regional da Defensoria. O que pode mudar com o tempo (nome, endereço, Regional, Unidade superior) fica em
 * {@link PeriodoUnidade}: uma mudança encerra o período aberto e abre outro, e o anterior fica no histórico.
 */
@Entity
@Table(schema = "unidades", name = "unidade")
public class UnidadeDefensoria extends EntidadeAuditavel {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Column(nullable = false, updatable = false, length = 30)
    private String codigo;

    @Column(nullable = false, updatable = false)
    private boolean regional;

    @Column(name = "no_portal", nullable = false)
    private boolean noPortal;

    @OneToMany(mappedBy = "unidade", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("inicio")
    private List<PeriodoUnidade> periodos = new ArrayList<>();

    protected UnidadeDefensoria() {
    }

    public UnidadeDefensoria(String codigo, boolean regional, LocalDate inicio, String motivo, PeriodoUnidade.Dados d) {
        this.codigo = codigo;
        this.regional = regional;
        periodos.add(new PeriodoUnidade(this, inicio, motivo, d));
    }

    /** A Regional não aparece para o fornecedor, que escolhe a Unidade onde o serviço foi prestado. */
    public void definirNoPortal(boolean noPortal) {
        this.noPortal = noPortal && !regional;
    }

    // ---------- Em que período estamos ----------

    public PeriodoUnidade ultimo() {
        return periodos.getLast();
    }

    /** Período para mostrar hoje: o que vale na data ou, se nenhum vale, o último que valeu; antes de começar, o primeiro. */
    public PeriodoUnidade em(LocalDate data) {
        return periodos.stream().filter(p -> !p.getInicio().isAfter(data)).reduce((a, b) -> b).orElseGet(periodos::getFirst);
    }

    public boolean emUso(LocalDate data) {
        return periodos.stream().anyMatch(p -> p.valeEm(data));
    }

    /** Mudança marcada para depois da data; nula se não há. */
    public PeriodoUnidade mudancaMarcada(LocalDate data) {
        return periodos.size() > 1 && ultimo().getInicio().isAfter(data) ? ultimo() : null;
    }

    /** Dia em que deixa de ser usada, quando isso está marcado para depois da data; nulo se não está. */
    public LocalDate encerramentoMarcado(LocalDate data) {
        LocalDate fim = ultimo().getFim();
        return fim == null || fim.isBefore(data) ? null : fim.plusDays(1);
    }

    // ---------- Mudanças ----------

    /**
     * Encerra o período aberto na véspera do início da mudança.
     *
     * @return se havia período aberto: ele precisa ir para o banco antes do novo
     */
    public boolean encerrarParaMudar(LocalDate inicio, LocalDate hoje) {
        exigirSemNadaMarcado(hoje);
        PeriodoUnidade ultimo = ultimo();
        exigirDepois(inicio, ultimo.getFim() == null ? ultimo.getInicio() : ultimo.getFim());
        if (ultimo.getFim() != null) {
            return false;
        }
        ultimo.encerrar(inicio.minusDays(1), null);
        return true;
    }

    public void abrirPeriodo(LocalDate inicio, String motivo, PeriodoUnidade.Dados d) {
        periodos.add(new PeriodoUnidade(this, inicio, motivo, d));
    }

    /** Deixa de ser usada em "aPartirDe". O que já foi gravado com ela não muda. */
    public void encerrar(LocalDate aPartirDe, String motivo, LocalDate hoje) {
        exigirSemNadaMarcado(hoje);
        if (ultimo().getFim() != null) {
            throw new RegraNegocioException("Esta Unidade já não está em uso.");
        }
        exigirDepois(aPartirDe, ultimo().getInicio());
        ultimo().encerrar(aPartirDe.minusDays(1), Textos.obrigatorio(motivo, 500, "O motivo"));
    }

    /**
     * Desfaz a mudança ou o encerramento que ainda não começou a valer.
     *
     * @param gravar leva para o banco a retirada do período antes de reabrir o anterior: só um pode estar aberto
     */
    public void cancelarMarcacao(LocalDate hoje, Runnable gravar) {
        PeriodoUnidade marcada = mudancaMarcada(hoje);
        if (marcada != null) {
            periodos.remove(marcada);
            gravar.run();
            // se a Unidade só mudou (não estava encerrada antes), o período anterior volta a ficar aberto
            if (ultimo().getMotivoFim() == null) {
                ultimo().reabrir();
            }
        } else if (encerramentoMarcado(hoje) != null) {
            ultimo().reabrir();
        } else {
            throw new RegraNegocioException("Não há mudança marcada para cancelar.");
        }
    }

    private void exigirSemNadaMarcado(LocalDate hoje) {
        LocalDate marcada = ultimo().getInicio().isAfter(hoje) ? ultimo().getInicio() : encerramentoMarcado(hoje);
        if (marcada != null) {
            throw new RegraNegocioException("Já há uma mudança marcada para " + marcada.format(DATA)
                    + ". Cancele-a antes de registrar outra.");
        }
    }

    private static void exigirDepois(LocalDate data, LocalDate depoisDe) {
        if (data == null) {
            throw new RegraNegocioException("Informe a data.");
        }
        if (!data.isAfter(depoisDe)) {
            throw new RegraNegocioException("Escolha uma data depois de " + depoisDe.format(DATA) + ".");
        }
    }

    public String getCodigo() { return codigo; }
    public boolean isRegional() { return regional; }
    public boolean isNoPortal() { return noPortal; }
    public List<PeriodoUnidade> getPeriodos() { return List.copyOf(periodos); }
}

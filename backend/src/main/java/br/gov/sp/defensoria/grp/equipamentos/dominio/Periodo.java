package br.gov.sp.defensoria.grp.equipamentos.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import java.time.LocalDate;
import java.util.List;

/**
 * Como um tipo de equipamento, ou um campo dele, foi de uma data até outra. As listas de períodos vão do mais novo para o
 * mais antigo; um período nunca se sobrepõe a outro.
 */
@MappedSuperclass
public abstract class Periodo extends EntidadeAuditavel {

    @Column(nullable = false, updatable = false)
    private LocalDate inicio;

    private LocalDate fim;

    @Column(nullable = false, length = 500)
    private String motivo;

    /** Por que saiu de uso; nulo quando só deu lugar ao período seguinte. */
    @Column(name = "motivo_fim", length = 500)
    private String motivoFim;

    protected Periodo() {
    }

    Periodo(LocalDate inicio, String motivo) {
        this.inicio = exigirNaoPassada(inicio);
        this.motivo = Textos.obrigatorio(motivo, 500, "O motivo");
    }

    private static LocalDate exigirNaoPassada(LocalDate data) {
        if (data == null) {
            throw new RegraNegocioException("Informe a data.");
        }
        if (data.isBefore(LocalDate.now())) {
            throw new RegraNegocioException("A mudança só pode valer a partir de hoje: o que já foi registrado não muda.");
        }
        return data;
    }

    public boolean valeEm(LocalDate data) {
        return !data.isBefore(inicio) && (fim == null || !data.isAfter(fim));
    }

    boolean terminaAntesDe(LocalDate data) {
        return fim != null && fim.isBefore(data);
    }

    /** Muda a partir da data do novo período. A mudança que começa no mesmo dia da última corrige a última. */
    static <P extends Periodo> void mudar(List<P> periodos, P novo) {
        P ultimo = periodos.getFirst();
        if (novo.getInicio().equals(ultimo.getInicio()) && ultimo.getFim() == null) {
            ultimo.copiar(novo);
            ((Periodo) ultimo).motivo = novo.getMotivo();
            return;
        }
        exigirSemMudancaMarcada(ultimo);
        LocalDate depoisDe = ultimo.getFim() == null ? ultimo.getInicio() : ultimo.getFim();
        if (!novo.getInicio().isAfter(depoisDe)) {
            throw new RegraNegocioException("Escolha uma data depois de " + Textos.data(depoisDe) + ".");
        }
        if (ultimo.getFim() == null) {
            ((Periodo) ultimo).fim = novo.getInicio().minusDays(1);
        }
        periodos.addFirst(novo);
    }

    /** Troca os dados pelos do outro período, do mesmo tipo. */
    abstract void copiar(Periodo outro);

    static void encerrar(List<? extends Periodo> periodos, LocalDate aPartirDe, String motivo) {
        Periodo ultimo = periodos.getFirst();
        exigirNaoPassada(aPartirDe);
        exigirSemMudancaMarcada(ultimo);
        if (ultimo.fim != null) {
            throw new RegraNegocioException("Já está fora de uso.");
        }
        if (!aPartirDe.isAfter(ultimo.inicio)) {
            throw new RegraNegocioException("Escolha uma data depois de " + Textos.data(ultimo.inicio) + ".");
        }
        ultimo.motivoFim = Textos.obrigatorio(motivo, 500, "O motivo");
        ultimo.fim = aPartirDe.minusDays(1);
    }

    /** Desiste de uma mudança que ainda não começou. O que já valeu nunca sai do histórico. */
    static void cancelarMarcada(List<? extends Periodo> periodos) {
        LocalDate hoje = LocalDate.now();
        Periodo ultimo = periodos.getFirst();
        if (ultimo.inicio.isAfter(hoje) && periodos.size() > 1) {
            periodos.removeFirst();
            Periodo anterior = periodos.getFirst();
            // o que saiu de uso por outro motivo continua fora
            if (anterior.motivoFim == null) {
                anterior.fim = null;
            }
        } else if (ultimo.fim != null && !ultimo.fim.isBefore(hoje)) {
            ultimo.fim = null;
            ultimo.motivoFim = null;
        } else {
            throw new RecursoNaoEncontradoException("Não há mudança marcada.");
        }
    }

    private static void exigirSemMudancaMarcada(Periodo ultimo) {
        LocalDate hoje = LocalDate.now();
        if (ultimo.inicio.isAfter(hoje) || ultimo.fim != null && !ultimo.fim.isBefore(hoje)) {
            throw new RegraNegocioException("Já há uma mudança marcada. Cancele essa mudança antes de marcar outra.");
        }
    }

    /** O período da data ou, se ela é anterior a todos, o primeiro. Pode ser um que já terminou. */
    static <P extends Periodo> P noDia(List<P> periodos, LocalDate data) {
        return periodos.stream().filter(p -> !p.getInicio().isAfter(data)).findFirst().orElseGet(periodos::getLast);
    }

    public LocalDate getInicio() { return inicio; }
    public LocalDate getFim() { return fim; }
    public String getMotivo() { return motivo; }
    public String getMotivoFim() { return motivoFim; }
}

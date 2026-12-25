package br.gov.sp.defensoria.grp.receita.aplicacao;

import br.gov.sp.defensoria.grp.comum.ConfirmacaoNecessariaException;
import br.gov.sp.defensoria.grp.comum.Liberacao;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Trava;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.UnidadeGestoraRepository;
import br.gov.sp.defensoria.grp.receita.dominio.Arrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.FonteRecurso;
import br.gov.sp.defensoria.grp.receita.dominio.NaturezaReceita;
import br.gov.sp.defensoria.grp.receita.dominio.SituacaoArrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.TipoDocumento;
import br.gov.sp.defensoria.grp.receita.dominio.ValoresMensais;
import br.gov.sp.defensoria.grp.receita.infra.ArrecadacaoRepository;
import br.gov.sp.defensoria.grp.receita.infra.FonteRecursoRepository;
import br.gov.sp.defensoria.grp.receita.infra.MesReceitaRepository;
import br.gov.sp.defensoria.grp.receita.infra.NaturezaFonteRepository;
import br.gov.sp.defensoria.grp.receita.infra.NaturezaReceitaRepository;
import br.gov.sp.defensoria.grp.receita.infra.TravaReceita;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Casos de uso do lançamento de receita arrecadada. */
@Service
@Transactional
public class ArrecadacaoService {

    private final ArrecadacaoRepository arrecadacoes;
    private final UnidadeGestoraRepository unidades;
    private final NaturezaReceitaRepository naturezas;
    private final FonteRecursoRepository fontes;
    private final NaturezaFonteRepository combinacoes;
    private final MesReceitaRepository meses;
    private final TravaReceita trava;
    private final Clock relogio;

    public ArrecadacaoService(ArrecadacaoRepository arrecadacoes, UnidadeGestoraRepository unidades,
                              NaturezaReceitaRepository naturezas, FonteRecursoRepository fontes,
                              NaturezaFonteRepository combinacoes, MesReceitaRepository meses, TravaReceita trava) {
        this.arrecadacoes = arrecadacoes;
        this.unidades = unidades;
        this.naturezas = naturezas;
        this.fontes = fontes;
        this.combinacoes = combinacoes;
        this.meses = meses;
        this.trava = trava;
        this.relogio = Clock.systemDefaultZone();
    }

    public record NovaArrecadacao(Long unidadeGestoraId, LocalDate dataCredito, Integer competencia,
                                  Long naturezaId, Long fonteId, BigDecimal valor,
                                  TipoDocumento tipoDocumento, String numeroDocumento, String historico,
                                  boolean confirmarRepetida) {
    }

    public Arrecadacao registrar(NovaArrecadacao n) {
        return gravar(null, n);
    }

    /** Altera a receita já lançada: só o Administrador Geral, com justificativa. Quem não é estorna e lança de novo. */
    public Arrecadacao alterar(Long id, NovaArrecadacao n) {
        Arrecadacao a = buscar(id);
        Liberacao.exigir(Trava.RECEITA_LANCADA, Trava.RECEITA_LANCADA.area(),
                "Receita já lançada não pode ser alterada. Estorne e lance de novo.",
                "Esta receita já foi lançada. Os totais mudam para o valor, o mês e a classificação novos, e os dados antigos "
                        + "ficam na Auditoria.");
        exigirMesAberto(a.getExercicio(), a.getCompetencia());
        return gravar(a, n);
    }

    /** Confere e grava: inclui quando não há receita atual, altera quando há. O que não mudou pode estar desativado. */
    private Arrecadacao gravar(Arrecadacao atual, NovaArrecadacao n) {
        UnidadeGestora ug = unidades.findById(n.unidadeGestoraId())
                .filter(u -> u.disponivelEm(UnidadeGestora.UsoModulo.RECEITA) || atual != null && u.getId().equals(atual.getUnidadeGestora().getId()))
                .orElseThrow(() -> new RegraNegocioException(
                        "Unidade Gestora inexistente, inativa ou não liberada para o módulo Receita."));
        NaturezaReceita natureza = naturezas.findById(n.naturezaId())
                .orElseThrow(() -> new RegraNegocioException("Natureza de receita inexistente."));
        FonteRecurso fonte = fontes.findById(n.fonteId())
                .filter(f -> f.isAtiva() || atual != null && f.getId().equals(atual.getFonte().getId()))
                .orElseThrow(() -> new RegraNegocioException("Fonte de recurso inexistente ou inativa."));

        if (!natureza.isAnalitica()) {
            throw new RegraNegocioException("A natureza " + natureza.getCodigo() + " é sintética e não aceita lançamentos.");
        }
        if (!natureza.vigenteEm(n.dataCredito())) {
            throw new RegraNegocioException("A natureza " + natureza.getCodigo() + " não está vigente na data do crédito.");
        }
        if (n.dataCredito().isAfter(LocalDate.now(relogio))) {
            throw new RegraNegocioException("A data do crédito não pode ser futura.");
        }

        int ano = n.dataCredito().getYear();
        int competencia = n.competencia() != null ? n.competencia() : n.dataCredito().getMonthValue();

        exigirMesAberto(ano, competencia);

        // Se a UG já tem combinações natureza + fonte cadastradas para o ano, só elas são aceitas
        if (combinacoes.contarCombinacoes(ug.getId(), ano) > 0
                && !combinacoes.combinacaoValida(ug.getId(), ano, natureza.getId(), fonte.getId())) {
            throw new RegraNegocioException("A combinação da natureza " + natureza.getCodigo() + " com a fonte "
                    + fonte.getCodigo() + " não é válida para esta UG em " + ano + ".");
        }

        String numero = n.numeroDocumento() == null || n.numeroDocumento().isBlank() ? null : n.numeroDocumento().trim();
        boolean mesmoDocumento = atual != null && atual.getUnidadeGestora().getId().equals(ug.getId())
                && atual.getExercicio() == ano && atual.getTipoDocumento() == n.tipoDocumento()
                && Objects.equals(atual.getNumeroDocumento(), numero);
        if (numero != null && !mesmoDocumento && arrecadacoes.existsByUnidadeGestoraIdAndExercicioAndTipoDocumentoAndNumeroDocumentoAndSituacaoIn(
                ug.getId(), (short) ano, n.tipoDocumento(), numero, SituacaoArrecadacao.CONTAM_NOS_TOTAIS)) {
            throw new RegraNegocioException("Já existe receita lançada nesta UG com o documento " + numero + " em " + ano + ".");
        }
        if (atual == null && !n.confirmarRepetida()) {
            trava.lancamentosDoDia(ug.getId(), n.dataCredito());
            if (arrecadacoes.existeParecida(ug.getId(), n.dataCredito(), natureza.getId(), fonte.getId(), n.valor(),
                    numero != null, SituacaoArrecadacao.CONTAM_NOS_TOTAIS)) {
                throw new ConfirmacaoNecessariaException("Já existe uma receita com a mesma UG, data, natureza, fonte e "
                        + "valor. Confira se não é o mesmo crédito antes de gravar.");
            }
        }

        String historico = n.historico() == null || n.historico().isBlank() ? null : n.historico().trim();
        if (atual != null) {
            atual.alterar(ug, n.dataCredito(), competencia, natureza, fonte, n.valor(), n.tipoDocumento(), numero, historico);
            return atual;
        }
        return arrecadacoes.save(new Arrecadacao(ug, n.dataCredito(), competencia, natureza, fonte,
                n.valor(), n.tipoDocumento(), numero, historico));
    }

    public Arrecadacao estornar(Long id, String motivo, String usuario) {
        Arrecadacao a = buscar(id);
        exigirMesAberto(a.getExercicio(), a.getCompetencia());
        a.estornar(motivo, usuario, Instant.now(relogio));
        return a;
    }

    /** Exclusão lógica, só em mês aberto (a permissão é conferida na segurança da API). */
    public Arrecadacao excluir(Long id, String motivo, String usuario) {
        Arrecadacao a = buscar(id);
        exigirMesAberto(a.getExercicio(), a.getCompetencia());
        a.excluir(motivo, usuario, Instant.now(relogio));
        return a;
    }

    /** Busca um lançamento ativo; os excluídos só aparecem no histórico de exclusões. */
    @Transactional(readOnly = true)
    public Arrecadacao buscar(Long id) {
        return arrecadacoes.findById(id)
                .filter(a -> !a.isExcluida())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Receita " + id + " não encontrada."));
    }

    /** Mês fechado não recebe lançamento, estorno nem exclusão, a não ser do Administrador Geral. A trava impede que ele seja fechado durante a gravação. */
    private void exigirMesAberto(int exercicio, int competencia) {
        trava.paraGravar(exercicio);
        if (meses.mesesFechados(exercicio).contains(competencia)) {
            String mes = "O mês de " + ValoresMensais.MESES.get(competencia - 1) + " de " + exercicio + " está fechado. ";
            Liberacao.exigir(Trava.MES_FECHADO, Trava.MES_FECHADO.area(),
                    mes + "Para mudar, o mês precisa ser reaberto em Fechamento de meses.",
                    mes + "Os totais dele mudam e o mês continua fechado.");
        }
    }
}

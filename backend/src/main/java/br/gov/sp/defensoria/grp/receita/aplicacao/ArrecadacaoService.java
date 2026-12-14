package br.gov.sp.defensoria.grp.receita.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.UnidadeGestoraRepository;
import br.gov.sp.defensoria.grp.receita.dominio.Arrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.FonteRecurso;
import br.gov.sp.defensoria.grp.receita.dominio.NaturezaReceita;
import br.gov.sp.defensoria.grp.receita.dominio.SituacaoArrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.TipoDocumento;
import br.gov.sp.defensoria.grp.receita.infra.ArrecadacaoRepository;
import br.gov.sp.defensoria.grp.receita.infra.FonteRecursoRepository;
import br.gov.sp.defensoria.grp.receita.infra.NaturezaFonteRepository;
import br.gov.sp.defensoria.grp.receita.infra.NaturezaReceitaRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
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
    private final Clock relogio;

    public ArrecadacaoService(ArrecadacaoRepository arrecadacoes, UnidadeGestoraRepository unidades,
                              NaturezaReceitaRepository naturezas, FonteRecursoRepository fontes,
                              NaturezaFonteRepository combinacoes) {
        this.arrecadacoes = arrecadacoes;
        this.unidades = unidades;
        this.naturezas = naturezas;
        this.fontes = fontes;
        this.combinacoes = combinacoes;
        this.relogio = Clock.systemDefaultZone();
    }

    public record NovaArrecadacao(Long unidadeGestoraId, LocalDate dataCredito, Integer competencia,
                                  Long naturezaId, Long fonteId, BigDecimal valor,
                                  TipoDocumento tipoDocumento, String numeroDocumento, String historico) {
    }

    public Arrecadacao registrar(NovaArrecadacao n) {
        UnidadeGestora ug = unidades.findById(n.unidadeGestoraId())
                .filter(UnidadeGestora::isAtiva)
                .orElseThrow(() -> new RegraNegocioException("Unidade Gestora inexistente ou inativa."));
        NaturezaReceita natureza = naturezas.findById(n.naturezaId())
                .orElseThrow(() -> new RegraNegocioException("Natureza de receita inexistente."));
        FonteRecurso fonte = fontes.findById(n.fonteId())
                .filter(FonteRecurso::isAtiva)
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

        // Se a UG já tem combinações natureza + fonte cadastradas para o ano, só elas são aceitas
        if (combinacoes.contarCombinacoes(ug.getId(), ano) > 0
                && !combinacoes.combinacaoValida(ug.getId(), ano, natureza.getId(), fonte.getId())) {
            throw new RegraNegocioException("A combinação da natureza " + natureza.getCodigo() + " com a fonte "
                    + fonte.getCodigo() + " não é válida para esta UG em " + ano + ".");
        }

        String numero = n.numeroDocumento() == null || n.numeroDocumento().isBlank() ? null : n.numeroDocumento().trim();
        if (numero != null && arrecadacoes.existsByUnidadeGestoraIdAndTipoDocumentoAndNumeroDocumentoAndSituacaoNotIn(
                ug.getId(), n.tipoDocumento(), numero, List.of(SituacaoArrecadacao.ESTORNADA, SituacaoArrecadacao.EXCLUIDA))) {
            throw new RegraNegocioException("Já existe receita lançada nesta UG com o documento " + numero + ".");
        }

        String historico = n.historico() == null || n.historico().isBlank() ? null : n.historico().trim();
        return arrecadacoes.save(new Arrecadacao(ug, n.dataCredito(), competencia, natureza, fonte,
                n.valor(), n.tipoDocumento(), numero, historico));
    }

    public Arrecadacao estornar(Long id, String motivo, String usuario) {
        Arrecadacao a = buscar(id);
        a.estornar(motivo, usuario, Instant.now(relogio));
        return a;
    }

    /** Exclusão lógica pelo Administrador (a permissão é conferida na segurança da API). */
    public Arrecadacao excluir(Long id, String motivo, String usuario) {
        Arrecadacao a = buscar(id);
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
}

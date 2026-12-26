package br.gov.sp.defensoria.grp.receita.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.receita.UsoDaFonte;
import br.gov.sp.defensoria.grp.receita.dominio.FonteRecurso;
import br.gov.sp.defensoria.grp.receita.dominio.NaturezaReceita;
import br.gov.sp.defensoria.grp.receita.infra.ArrecadacaoRepository;
import br.gov.sp.defensoria.grp.receita.infra.FiltroReceitaRepository;
import br.gov.sp.defensoria.grp.receita.infra.FonteRecursoRepository;
import br.gov.sp.defensoria.grp.receita.infra.NaturezaReceitaRepository;
import br.gov.sp.defensoria.grp.receita.infra.PrevisaoReceitaRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inclusão, alteração e exclusão de naturezas de receita e fontes de recurso (módulo Tabelas, só Administrador).
 * O que já foi usado não é excluído, para não alterar lançamentos e orçamentos antigos. Natureza usada também não muda
 * de código; a fonte muda, com data e histórico ({@link NomenclaturaDasFontes}).
 */
@Service
@Transactional
public class CadastroClassificacaoService {

    private final NaturezaReceitaRepository naturezas;
    private final FonteRecursoRepository fontes;
    private final NomenclaturaDasFontes nomenclatura;
    private final FiltroReceitaRepository filtros;
    private final ArrecadacaoRepository arrecadacoes;
    private final PrevisaoReceitaRepository previsoes;
    private final List<UsoDaFonte> usosEmOutrosModulos;

    public CadastroClassificacaoService(NaturezaReceitaRepository naturezas, FonteRecursoRepository fontes,
                                        NomenclaturaDasFontes nomenclatura,
                                        FiltroReceitaRepository filtros, ArrecadacaoRepository arrecadacoes,
                                        PrevisaoReceitaRepository previsoes, List<UsoDaFonte> usosEmOutrosModulos) {
        this.naturezas = naturezas;
        this.fontes = fontes;
        this.nomenclatura = nomenclatura;
        this.filtros = filtros;
        this.arrecadacoes = arrecadacoes;
        this.previsoes = previsoes;
        this.usosEmOutrosModulos = usosEmOutrosModulos;
    }

    public NaturezaReceita incluirNatureza(String codigo, String descricao, boolean analitica,
                                           LocalDate vigenciaInicio, LocalDate vigenciaFim) {
        String cod = codigo.trim();
        if (naturezas.existsByCodigo(cod)) {
            throw new RegraNegocioException("Já existe natureza de receita com o código " + cod + ".");
        }
        exigirVigenciaValida(vigenciaInicio, vigenciaFim);
        return naturezas.save(new NaturezaReceita(cod, descricao.trim(), analitica,
                vigenciaInicio, vigenciaFim));
    }

    public FonteRecurso incluirFonte(String codigo, String descricao) {
        return nomenclatura.incluir(codigo, descricao);
    }

    public NaturezaReceita alterarNatureza(Long id, String codigo, String descricao, boolean analitica,
                                           LocalDate vigenciaInicio, LocalDate vigenciaFim) {
        NaturezaReceita natureza = natureza(id);
        String cod = codigo.trim();
        if (!cod.equals(natureza.getCodigo())) {
            if (naturezas.existsByCodigo(cod)) {
                throw new RegraNegocioException("Já existe natureza de receita com o código " + cod + ".");
            }
            exigirCodigoLivre(natureza.getCodigo(), usosDaNatureza(id));
        }
        exigirVigenciaValida(vigenciaInicio, vigenciaFim);
        natureza.alterar(cod, descricao.trim(), analitica, vigenciaInicio, vigenciaFim);
        return natureza;
    }

    /** O código e a descrição podem mudar mesmo com uso: a mudança tem data e o nome anterior fica no histórico. */
    public FonteRecurso alterarFonte(Long id, String codigo, String descricao, boolean ativa,
                                     LocalDate aPartirDe, String motivo) {
        FonteRecurso fonte = fonte(id);
        String cod = codigo.trim();
        String nome = descricao.trim();
        if (!cod.equals(fonte.getCodigo()) || !nome.equals(fonte.getDescricao())) {
            nomenclatura.mudar(fonte, cod, nome, aPartirDe, motivo);
        }
        fonte.setAtiva(ativa);
        return fonte;
    }

    public FonteRecurso cancelarMudancaDaFonte(Long id) {
        FonteRecurso fonte = fonte(id);
        nomenclatura.cancelarMudanca(fonte);
        return fonte;
    }

    public void excluirNatureza(Long id) {
        NaturezaReceita natureza = natureza(id);
        String saida = "Se ela não deve mais ser usada, altere e informe o fim da vigência.";
        exigirSemUso("natureza", natureza.getCodigo(), usosDaNatureza(id), filtros.nomesComNatureza(id), saida);
        try {
            naturezas.delete(natureza);
            naturezas.flush();
        } catch (DataIntegrityViolationException e) {
            throw emUso("natureza", natureza.getCodigo(), "outros registros do sistema", saida);
        }
    }

    public void excluirFonte(Long id) {
        FonteRecurso fonte = fonte(id);
        String saida = "Se ela não deve mais ser usada, altere e desmarque \"Ativa\".";
        exigirSemUso("fonte", fonte.getCodigo(), usosDaFonte(id), filtros.nomesComFonte(id), saida);
        try {
            fontes.delete(fonte);
            fontes.flush();
        } catch (DataIntegrityViolationException e) {
            throw emUso("fonte", fonte.getCodigo(), "outros registros do sistema", saida);
        }
    }

    private NaturezaReceita natureza(Long id) {
        return naturezas.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Natureza de receita não encontrada."));
    }

    private FonteRecurso fonte(Long id) {
        return fontes.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Fonte de recurso não encontrada."));
    }

    /** Lançamentos estornados ou excluídos também contam: continuam na base e no histórico. */
    private List<String> usosDaNatureza(Long id) {
        List<String> usos = new ArrayList<>();
        if (arrecadacoes.existsByNaturezaId(id)) {
            usos.add("lançamentos de receita");
        }
        if (previsoes.existsByNaturezaId(id)) {
            usos.add("previsão de receita");
        }
        return usos;
    }

    private List<String> usosDaFonte(Long id) {
        List<String> usos = new ArrayList<>();
        if (arrecadacoes.existsByFonteId(id)) {
            usos.add("lançamentos de receita");
        }
        if (previsoes.existsByFonteId(id)) {
            usos.add("previsão de receita");
        }
        usosEmOutrosModulos.forEach(u -> usos.addAll(u.usosDaFonte(id)));
        return usos;
    }

    private static void exigirCodigoLivre(String codigo, List<String> usos) {
        if (!usos.isEmpty()) {
            throw new RegraNegocioException("O código da natureza " + codigo + " não pode mudar, porque ela já é usada em: "
                    + String.join(", ", usos) + ". Os outros campos podem ser alterados.");
        }
    }

    private static void exigirSemUso(String tipo, String codigo, List<String> usos, List<String> nomesFiltros, String saida) {
        if (!usos.isEmpty()) {
            throw emUso(tipo, codigo, String.join(", ", usos), saida);
        }
        if (!nomesFiltros.isEmpty()) {
            throw new RegraNegocioException("A " + tipo + " " + codigo + " não pode ser excluída, porque está em filtro de receita: "
                    + String.join(", ", nomesFiltros) + ". Tire-a do filtro primeiro e exclua depois.");
        }
    }

    private static RegraNegocioException emUso(String tipo, String codigo, String usos, String saida) {
        return new RegraNegocioException("A " + tipo + " " + codigo + " não pode ser excluída, porque já é usada em: "
                + usos + ". " + saida);
    }

    private static void exigirVigenciaValida(LocalDate inicio, LocalDate fim) {
        if (fim != null && fim.isBefore(inicio)) {
            throw new RegraNegocioException("O fim da vigência não pode ser anterior ao início.");
        }
    }
}

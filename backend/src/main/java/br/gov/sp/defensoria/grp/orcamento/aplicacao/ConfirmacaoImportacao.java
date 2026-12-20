package br.gov.sp.defensoria.grp.orcamento.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.ImportacaoLoaService.ClassificacaoConfirmada;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.ImportacaoLoaService.ClassificacaoLida;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.ImportacaoLoaService.FonteConfirmada;
import br.gov.sp.defensoria.grp.orcamento.dominio.ClassificacaoDespesa;
import br.gov.sp.defensoria.grp.orcamento.dominio.TipoClassificacaoDespesa;
import br.gov.sp.defensoria.grp.orcamento.infra.ClassificacaoDespesaRepository;
import br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Parte comum das importações (LOA, POS e PLOA): mostra quais classificações já existem e, ao gravar,
 * cria as que faltam, corrige descrições e resolve as fontes de recurso (a escolhida ou uma nova).
 */
@Component
class ConfirmacaoImportacao {

    private final ClassificacaoDespesaRepository classificacoes;
    private final ReceitaParaOrcamento receita;

    ConfirmacaoImportacao(ClassificacaoDespesaRepository classificacoes, ReceitaParaOrcamento receita) {
        this.classificacoes = classificacoes;
        this.receita = receita;
    }

    record Classificacoes(Map<String, ClassificacaoDespesa> porChave, int criadas, int atualizadas) {
        ClassificacaoDespesa item(TipoClassificacaoDespesa tipo, String codigo) {
            ClassificacaoDespesa c = porChave.get(tipo + ":" + codigo);
            if (c == null) {
                throw new RegraNegocioException("Falta confirmar " + tipo.nome() + " " + codigo + ".");
            }
            return c;
        }
    }

    record Fontes(Map<String, Long> porCodigo, int criadas) {
    }

    /** Para a prévia: cada código lido, se já está cadastrado e com qual descrição. */
    void adicionarLidas(List<ClassificacaoLida> lidas, TipoClassificacaoDespesa tipo, Map<String, String> itens) {
        itens.forEach((codigo, descricao) -> {
            var atual = classificacoes.findByTipoAndCodigo(tipo, codigo);
            lidas.add(new ClassificacaoLida(tipo, codigo, descricao, atual.isPresent(),
                    atual.map(ClassificacaoDespesa::getDescricao).orElse(null)));
        });
    }

    /** Cria as classificações que faltam e corrige as descrições alteradas na conferência. */
    Classificacoes confirmarClassificacoes(List<ClassificacaoConfirmada> confirmadas) {
        int criadas = 0;
        int atualizadas = 0;
        Map<String, ClassificacaoDespesa> porChave = new HashMap<>();
        for (ClassificacaoConfirmada c : confirmadas) {
            String codigo = c.codigo().trim();
            if (!c.tipo().codigoValido(codigo)) {
                throw new RegraNegocioException("Código de " + c.tipo().nome() + " inválido: " + codigo + ".");
            }
            if (c.descricao() == null || c.descricao().isBlank()) {
                throw new RegraNegocioException("Informe a descrição de " + c.tipo().nome() + " " + codigo + ".");
            }
            var existente = classificacoes.findByTipoAndCodigo(c.tipo(), codigo);
            ClassificacaoDespesa item;
            if (existente.isPresent()) {
                item = existente.get();
                if (!item.getDescricao().equals(c.descricao().trim())) {
                    item.alterarDescricao(c.descricao());
                    atualizadas++;
                }
            } else {
                item = classificacoes.save(new ClassificacaoDespesa(c.tipo(), codigo, c.descricao().trim()));
                criadas++;
            }
            porChave.put(c.tipo() + ":" + codigo, item);
        }
        return new Classificacoes(porChave, criadas, atualizadas);
    }

    /** Fonte escolhida na conferência, ou uma nova com o código do arquivo. */
    Fontes confirmarFontes(List<FonteConfirmada> confirmadas) {
        int criadas = 0;
        Map<String, Long> porCodigo = new HashMap<>();
        for (FonteConfirmada f : confirmadas) {
            if (f.fonteId() != null) {
                receita.fonte(f.fonteId())
                        .orElseThrow(() -> new RecursoNaoEncontradoException("Fonte de recurso não encontrada."));
                porCodigo.put(f.codigoLoa(), f.fonteId());
            } else {
                if (f.descricao() == null || f.descricao().isBlank()) {
                    throw new RegraNegocioException("Informe a descrição da fonte " + f.codigoLoa() + ".");
                }
                porCodigo.put(f.codigoLoa(), receita.criarFonte(f.codigoLoa(), f.descricao()).id());
                criadas++;
            }
        }
        return new Fontes(porCodigo, criadas);
    }
}

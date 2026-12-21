package br.gov.sp.defensoria.grp.imoveis.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.imoveis.dominio.ItemApoioImovel;
import br.gov.sp.defensoria.grp.imoveis.dominio.Ocupacao;
import br.gov.sp.defensoria.grp.imoveis.dominio.TipoApoio;
import br.gov.sp.defensoria.grp.imoveis.dominio.TipoResposta;
import br.gov.sp.defensoria.grp.imoveis.infra.ItemApoioImovelRepository;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tabelas de apoio do módulo de Imóveis (regionais, características, categorias de gasto...), mantidas em Tabelas. */
@Service
@Transactional
public class ApoioImoveisService {

    public record DadosItem(String descricao, TipoResposta tipoResposta, String unidadeMedida, Ocupacao natureza,
                            Boolean ativo) {
    }

    /** Onde cada tabela é usada, para não excluir item em uso. */
    private static final Map<TipoApoio, String> USO = Map.of(
            TipoApoio.REGIONAL, "SELECT count(*) FROM imoveis.imovel WHERE regional_id = :id",
            TipoApoio.CARACTERISTICA, "SELECT count(*) FROM imoveis.imovel_caracteristica WHERE caracteristica_id = :id",
            TipoApoio.CATEGORIA_GASTO, "SELECT count(*) FROM imoveis.gasto WHERE categoria_id = :id",
            TipoApoio.TIPO_DOCUMENTO, "SELECT count(*) FROM imoveis.documento WHERE tipo_documento_id = :id",
            TipoApoio.TIPO_SERVICO, "SELECT count(*) FROM imoveis.servico WHERE tipo_servico_id = :id",
            TipoApoio.TIPO_CONTRATO, "SELECT count(*) FROM imoveis.contrato_imovel WHERE tipo_contrato_id = :id",
            TipoApoio.TIPO_IMOVEL, "SELECT count(*) FROM imoveis.imovel WHERE tipo_imovel_id = :id");

    private final ItemApoioImovelRepository itens;
    private final NamedParameterJdbcTemplate jdbc;

    ApoioImoveisService(ItemApoioImovelRepository itens, NamedParameterJdbcTemplate jdbc) {
        this.itens = itens;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<ItemApoioImovel> listar(TipoApoio tipo) {
        return itens.findByTipoOrderByDescricao(tipo);
    }

    @Transactional(readOnly = true)
    public List<ItemApoioImovel> todos() {
        return itens.findAll();
    }

    @Transactional(readOnly = true)
    public ItemApoioImovel item(Long id) {
        return itens.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Item não encontrado."));
    }

    /** Confere se o item existe, é do tipo esperado e está ativo (ou já era o escolhido antes). */
    @Transactional(readOnly = true)
    public ItemApoioImovel exigir(Long id, TipoApoio tipo, Long anterior) {
        if (id == null) {
            return null;
        }
        ItemApoioImovel i = itens.findById(id).filter(x -> x.getTipo() == tipo).orElseThrow(() ->
                new RegraNegocioException(tipo.titulo() + ": item não encontrado."));
        if (!i.isAtivo() && !id.equals(anterior)) {
            throw new RegraNegocioException("“" + i.getDescricao() + "” está desativado.");
        }
        return i;
    }

    public ItemApoioImovel salvar(Long id, TipoApoio tipo, DadosItem d) {
        ItemApoioImovel i = id == null ? new ItemApoioImovel(tipo) : item(id);
        if (id != null && i.getTipo() != tipo) {
            throw new RecursoNaoEncontradoException("Item não encontrado.");
        }
        i.alterar(d.descricao(), d.tipoResposta(), d.unidadeMedida(), d.natureza(), d.ativo() == null || d.ativo());
        itens.findByTipoAndDescricaoIgnoreCase(tipo, i.getDescricao()).filter(o -> !o.getId().equals(i.getId()))
                .ifPresent(o -> {
                    throw new RegraNegocioException("Já existe “" + o.getDescricao() + "” nesta tabela.");
                });
        return itens.save(i);
    }

    public void excluir(Long id) {
        ItemApoioImovel i = item(id);
        if (i.getCodigo() != null) {
            throw new RegraNegocioException("“" + i.getDescricao() + "” é usado pelo sistema e não pode ser excluído.");
        }
        Long uso = jdbc.queryForObject(USO.get(i.getTipo()), new MapSqlParameterSource("id", id), Long.class);
        if (uso != null && uso > 0) {
            throw new RegraNegocioException("“" + i.getDescricao() + "” está em uso em " + uso
                    + (uso == 1 ? " cadastro" : " cadastros") + ". Desative em vez de excluir.");
        }
        itens.delete(i);
    }
}

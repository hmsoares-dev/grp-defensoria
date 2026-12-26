package br.gov.sp.defensoria.grp.contratos.infra;

import br.gov.sp.defensoria.grp.comum.Documento;
import br.gov.sp.defensoria.grp.contratos.dominio.DespesaSemContrato;
import br.gov.sp.defensoria.grp.contratos.dominio.Fornecedor;
import br.gov.sp.defensoria.grp.contratos.dominio.ItemApoio;
import br.gov.sp.defensoria.grp.contratos.dominio.SituacaoDespesa;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;

/** Filtros da pesquisa de despesas sem contrato (os mesmos do sistema atual). Campos nulos não filtram. */
public record DespesaFiltros(Long unidadeGestoraId, String fornecedor, String processo, List<SituacaoDespesa> situacoes,
                             Long classificacaoId, Long centroCustoId) {

    public Specification<DespesaSemContrato> especificacao() {
        return (raiz, consulta, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (unidadeGestoraId != null) {
                p.add(cb.equal(raiz.get("unidadeGestora").get("id"), unidadeGestoraId));
            }
            if (processo != null && !processo.isBlank()) {
                String t = "%" + processo.trim().toLowerCase() + "%";
                p.add(cb.or(cb.like(cb.lower(raiz.get("processoAdministrativo")), t),
                        cb.like(cb.lower(cb.coalesce(raiz.get("processoPagamento"), "")), t)));
            }
            if (situacoes != null && !situacoes.isEmpty()) {
                p.add(raiz.get("situacao").in(situacoes));
            }
            if (classificacaoId != null) {
                p.add(cb.equal(raiz.get("classificacao").get("id"), classificacaoId));
            }
            if (fornecedor != null && !fornecedor.isBlank()) {
                Subquery<Long> sq = consulta.subquery(Long.class);
                var d = sq.from(DespesaSemContrato.class);
                Join<DespesaSemContrato, Fornecedor> f = d.join("fornecedores");
                String t = "%" + fornecedor.trim().toLowerCase() + "%";
                String documento = Documento.somenteAlfanumericos(fornecedor);
                Predicate porNome = cb.or(cb.like(cb.lower(f.get("nome")), t),
                        cb.like(cb.lower(cb.coalesce(f.get("nomeFantasia"), "")), t));
                sq.select(d.get("id")).where(documento.length() >= 3
                        ? cb.or(porNome, cb.like(f.get("documento"), "%" + documento + "%"))
                        : porNome);
                p.add(raiz.get("id").in(sq));
            }
            if (centroCustoId != null) {
                Subquery<Long> sq = consulta.subquery(Long.class);
                var d = sq.from(DespesaSemContrato.class);
                Join<DespesaSemContrato, ItemApoio> cc = d.join("centrosCusto");
                sq.select(d.get("id")).where(cb.equal(cc.get("id"), centroCustoId));
                p.add(raiz.get("id").in(sq));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
    }
}

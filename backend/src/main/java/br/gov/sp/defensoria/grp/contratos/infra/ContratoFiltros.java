package br.gov.sp.defensoria.grp.contratos.infra;

import br.gov.sp.defensoria.grp.contratos.dominio.Contrato;
import br.gov.sp.defensoria.grp.contratos.dominio.Fornecedor;
import br.gov.sp.defensoria.grp.contratos.dominio.ItemApoio;
import br.gov.sp.defensoria.grp.contratos.dominio.SituacaoContrato;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;

/** Filtros da pesquisa de contratos. Campos nulos não filtram. */
public record ContratoFiltros(Long unidadeGestoraId, String fornecedor, Integer numero, Integer ano,
                              String processo, List<SituacaoContrato> situacoes, Long classificacaoId,
                              Long modalidadeId, Long centroCustoId, Long naturezaDespesaId,
                              Integer mesReajuste, Integer vencendoEmDias, Boolean vencidos) {

    public Specification<Contrato> especificacao(LocalDate hoje) {
        return (raiz, consulta, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (unidadeGestoraId != null) {
                p.add(cb.equal(raiz.get("unidadeGestora").get("id"), unidadeGestoraId));
            }
            if (numero != null) {
                p.add(cb.equal(raiz.get("numero"), numero));
            }
            if (ano != null) {
                p.add(cb.equal(raiz.get("ano"), ano.shortValue()));
            }
            if (processo != null && !processo.isBlank()) {
                String t = "%" + processo.trim().toLowerCase() + "%";
                p.add(cb.or(cb.like(cb.lower(raiz.get("processoAdministrativo")), t),
                        cb.like(cb.lower(cb.coalesce(raiz.get("processoPiloto"), "")), t)));
            }
            if (situacoes != null && !situacoes.isEmpty()) {
                p.add(raiz.get("situacao").in(situacoes));
            }
            if (classificacaoId != null) {
                p.add(cb.equal(raiz.get("classificacao").get("id"), classificacaoId));
            }
            if (modalidadeId != null) {
                p.add(cb.equal(raiz.get("modalidade").get("id"), modalidadeId));
            }
            if (naturezaDespesaId != null) {
                p.add(cb.equal(raiz.get("naturezaDespesaId"), naturezaDespesaId));
            }
            if (mesReajuste != null) {
                p.add(cb.equal(raiz.get("mesReajuste"), mesReajuste.shortValue()));
            }
            if (Boolean.TRUE.equals(vencidos)) {
                p.add(cb.lessThan(raiz.get("dataFinalAtual"), hoje));
            } else if (vencendoEmDias != null) {
                p.add(cb.between(raiz.get("dataFinalAtual"), hoje, hoje.plusDays(vencendoEmDias)));
            }
            if (fornecedor != null && !fornecedor.isBlank()) {
                Subquery<Long> sq = consulta.subquery(Long.class);
                var c = sq.from(Contrato.class);
                Join<Contrato, Fornecedor> f = c.join("fornecedores");
                String t = "%" + fornecedor.trim().toLowerCase() + "%";
                String digitos = fornecedor.replaceAll("\\D", "");
                Predicate porNome = cb.or(cb.like(cb.lower(f.get("nome")), t),
                        cb.like(cb.lower(cb.coalesce(f.get("nomeFantasia"), "")), t));
                sq.select(c.get("id")).where(digitos.length() >= 3
                        ? cb.or(porNome, cb.like(f.get("documento"), "%" + digitos + "%"))
                        : porNome);
                p.add(raiz.get("id").in(sq));
            }
            if (centroCustoId != null) {
                Subquery<Long> sq = consulta.subquery(Long.class);
                var c = sq.from(Contrato.class);
                Join<Contrato, ItemApoio> cc = c.join("centrosCusto");
                sq.select(c.get("id")).where(cb.equal(cc.get("id"), centroCustoId));
                p.add(raiz.get("id").in(sq));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
    }
}

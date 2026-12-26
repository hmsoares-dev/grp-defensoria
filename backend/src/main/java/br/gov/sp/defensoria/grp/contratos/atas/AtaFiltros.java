package br.gov.sp.defensoria.grp.contratos.atas;

import br.gov.sp.defensoria.grp.comum.Documento;
import br.gov.sp.defensoria.grp.contratos.dominio.Fornecedor;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;

/** Filtros da pesquisa de ARPs (os mesmos do sistema atual). Campos nulos não filtram. */
record AtaFiltros(Long unidadeGestoraId, String fornecedor, Integer numero, Integer ano, String processo,
                  TipoAta tipo, List<SituacaoAta> situacoes, Long modalidadeId, Integer vencendoEmDias,
                  Boolean vencidos, Boolean vigentes) {

    Specification<AtaRegistroPreco> especificacao(LocalDate hoje) {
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
                p.add(cb.like(cb.lower(raiz.get("processoAdministrativo")), "%" + processo.trim().toLowerCase() + "%"));
            }
            if (tipo != null) {
                p.add(cb.equal(raiz.get("tipo"), tipo));
            }
            if (situacoes != null && !situacoes.isEmpty()) {
                p.add(raiz.get("situacao").in(situacoes));
            }
            if (modalidadeId != null) {
                p.add(cb.equal(raiz.get("modalidade").get("id"), modalidadeId));
            }
            if (Boolean.TRUE.equals(vencidos)) {
                p.add(cb.lessThan(raiz.get("dataFinal"), hoje));
            } else if (vencendoEmDias != null) {
                p.add(cb.between(raiz.get("dataFinal"), hoje, hoje.plusDays(vencendoEmDias)));
            }
            if (Boolean.TRUE.equals(vigentes)) {
                p.add(cb.greaterThanOrEqualTo(raiz.get("dataFinal"), hoje));
            }
            if (fornecedor != null && !fornecedor.isBlank()) {
                Subquery<Long> sq = consulta.subquery(Long.class);
                var a = sq.from(AtaRegistroPreco.class);
                Join<AtaRegistroPreco, Fornecedor> f = a.join("fornecedores");
                String t = "%" + fornecedor.trim().toLowerCase() + "%";
                String documento = Documento.somenteAlfanumericos(fornecedor);
                Predicate porNome = cb.or(cb.like(cb.lower(f.get("nome")), t),
                        cb.like(cb.lower(cb.coalesce(f.get("nomeFantasia"), "")), t));
                sq.select(a.get("id")).where(documento.length() >= 3
                        ? cb.or(porNome, cb.like(f.get("documento"), "%" + documento + "%"))
                        : porNome);
                p.add(raiz.get("id").in(sq));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
    }
}

package br.gov.sp.defensoria.grp.unidades.aplicacao;

import br.gov.sp.defensoria.grp.unidades.dominio.PeriodoUnidade;
import br.gov.sp.defensoria.grp.unidades.dominio.UnidadeDefensoria;
import java.text.Collator;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Fotografia de todas as Unidades em um dia, para responder quem fica dentro de quem e qual é a Regional de cada uma. */
public class Quadro {

    private final Map<Long, UnidadeDefensoria> porId = new LinkedHashMap<>();
    private final LocalDate dia;

    Quadro(List<UnidadeDefensoria> todas, LocalDate dia) {
        this.dia = dia;
        Collator alfabetica = Collator.getInstance(Locale.of("pt", "BR"));
        todas.stream().sorted(Comparator.comparing(u -> u.em(dia).getNome(), alfabetica)).forEach(u -> porId.put(u.getId(), u));
    }

    public LocalDate dia() {
        return dia;
    }

    /** Em ordem alfabética do nome no dia. */
    public Collection<UnidadeDefensoria> todas() {
        return porId.values();
    }

    /** Nula se não existe. */
    public UnidadeDefensoria unidade(Long id) {
        return porId.get(id);
    }

    public String nome(Long id) {
        return id == null || !porId.containsKey(id) ? null : porId.get(id).em(dia).getNome();
    }

    /** A Regional da Unidade ou, se ela fica dentro de outra, a da Unidade superior. */
    public Long regionalDe(Long id) {
        Set<Long> vistas = new HashSet<>();
        PeriodoUnidade p = porId.get(id).em(dia);
        while (p.getSuperiorId() != null && vistas.add(p.getSuperiorId())) {
            p = porId.get(p.getSuperiorId()).em(dia);
        }
        return p.getRegionalId();
    }

    /** Se é a própria ou fica dentro dela, em qualquer nível, hoje ou depois das mudanças já marcadas. */
    boolean ficaDentroDe(Long id, Long superior) {
        return sobeAte(id, superior, new HashSet<>());
    }

    private boolean sobeAte(Long id, Long alvo, Set<Long> vistas) {
        if (id == null || !vistas.add(id)) {
            return false;
        }
        UnidadeDefensoria u = porId.get(id);
        return id.equals(alvo) || sobeAte(u.em(dia).getSuperiorId(), alvo, vistas)
                || sobeAte(u.ultimo().getSuperiorId(), alvo, vistas);
    }
}

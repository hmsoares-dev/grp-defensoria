package br.gov.sp.defensoria.grp.receita.infra;

import br.gov.sp.defensoria.grp.receita.dominio.MesReceita;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MesReceitaRepository extends JpaRepository<MesReceita, Long> {

    List<MesReceita> findByExercicioOrderByMes(short exercicio);

    Optional<MesReceita> findByExercicioAndMes(short exercicio, short mes);

    default Set<Integer> mesesFechados(int exercicio) {
        return findByExercicioOrderByMes((short) exercicio).stream()
                .filter(MesReceita::isFechado).map(m -> (int) m.getMes()).collect(Collectors.toSet());
    }
}

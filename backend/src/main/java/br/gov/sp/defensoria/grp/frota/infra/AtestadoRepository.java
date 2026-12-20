package br.gov.sp.defensoria.grp.frota.infra;

import br.gov.sp.defensoria.grp.frota.dominio.Atestado;
import br.gov.sp.defensoria.grp.frota.dominio.TipoAtestado;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AtestadoRepository extends JpaRepository<Atestado, Long> {

    Optional<Atestado> findByTipoAndUnidadeIdAndAnoAndMesAndQuinzena(TipoAtestado tipo, Long unidadeId, short ano,
                                                                      short mes, short quinzena);

    List<Atestado> findByAnoOrderByMesAscQuinzenaAsc(short ano);

    List<Atestado> findByAnoAndMes(short ano, short mes);

    boolean existsByUnidadeId(Long unidadeId);
}

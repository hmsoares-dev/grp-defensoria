package br.gov.sp.defensoria.grp.comum.regras;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface VigenciaRegraRepository extends JpaRepository<VigenciaRegra, Long> {

    List<VigenciaRegra> findAllByOrderByInicioDesc();

    Optional<VigenciaRegra> findFirstByRegraOrderByInicioDesc(RegraSistema regra);

    List<VigenciaRegra> findByRegraInAndInicioLessThanEqualOrderByInicio(Collection<RegraSistema> regras, LocalDate data);

    Optional<VigenciaRegra> findFirstByRegraAndInicioLessThanEqualOrderByInicioDesc(RegraSistema regra, LocalDate data);
}

package br.gov.sp.defensoria.grp.tabelas.infra;

import br.gov.sp.defensoria.grp.tabelas.dominio.PeriodoVigencia;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PeriodoVigenciaRepository extends JpaRepository<PeriodoVigencia, Long> {
}

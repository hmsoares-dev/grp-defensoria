package br.gov.sp.defensoria.grp.tabelas.infra;

import br.gov.sp.defensoria.grp.tabelas.dominio.AssinanteAr;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssinanteArRepository extends JpaRepository<AssinanteAr, Long> {
}

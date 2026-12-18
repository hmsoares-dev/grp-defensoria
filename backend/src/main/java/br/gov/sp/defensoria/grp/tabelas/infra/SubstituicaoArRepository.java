package br.gov.sp.defensoria.grp.tabelas.infra;

import br.gov.sp.defensoria.grp.tabelas.dominio.SubstituicaoAr;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubstituicaoArRepository extends JpaRepository<SubstituicaoAr, Long> {
}

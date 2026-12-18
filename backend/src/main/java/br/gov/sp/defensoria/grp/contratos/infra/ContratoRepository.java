package br.gov.sp.defensoria.grp.contratos.infra;

import br.gov.sp.defensoria.grp.contratos.dominio.Contrato;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ContratoRepository extends JpaRepository<Contrato, Long>, JpaSpecificationExecutor<Contrato> {

    boolean existsByUnidadeGestoraIdAndNumeroAndAno(Long unidadeGestoraId, int numero, short ano);

    boolean existsByUnidadeGestoraIdAndNumeroAndAnoAndIdNot(Long unidadeGestoraId, int numero, short ano, Long id);
}

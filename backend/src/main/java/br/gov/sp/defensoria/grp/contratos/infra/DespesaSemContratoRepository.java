package br.gov.sp.defensoria.grp.contratos.infra;

import br.gov.sp.defensoria.grp.contratos.dominio.DespesaSemContrato;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface DespesaSemContratoRepository
        extends JpaRepository<DespesaSemContrato, Long>, JpaSpecificationExecutor<DespesaSemContrato> {
}

package br.gov.sp.defensoria.grp.contratos.infra;

import br.gov.sp.defensoria.grp.contratos.dominio.Contrato;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface ContratoRepository extends JpaRepository<Contrato, Long>, JpaSpecificationExecutor<Contrato> {

    @Query("select c from Contrato c join fetch c.unidadeGestora join c.fornecedores f where f.id = ?1 order by c.ano desc, c.numero desc")
    List<Contrato> doFornecedor(Long fornecedorId);

    @Query("select distinct c from Contrato c join fetch c.unidadeGestora join fetch c.fornecedores order by c.ano desc, c.numero desc")
    List<Contrato> comFornecedores();

    boolean existsByUnidadeGestoraIdAndNumeroAndAno(Long unidadeGestoraId, int numero, short ano);

    boolean existsByUnidadeGestoraIdAndNumeroAndAnoAndIdNot(Long unidadeGestoraId, int numero, short ano, Long id);
}

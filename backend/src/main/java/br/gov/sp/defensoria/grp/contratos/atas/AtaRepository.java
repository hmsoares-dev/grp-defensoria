package br.gov.sp.defensoria.grp.contratos.atas;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

interface AtaRepository extends JpaRepository<AtaRegistroPreco, Long>, JpaSpecificationExecutor<AtaRegistroPreco> {

    boolean existsByUnidadeGestoraIdAndNumeroAndAno(Long unidadeGestoraId, int numero, short ano);

    boolean existsByUnidadeGestoraIdAndNumeroAndAnoAndIdNot(Long unidadeGestoraId, int numero, short ano, Long id);

    /** ARP de onde veio o contrato, se houver. */
    @Query("select a from AtaRegistroPreco a join a.contratos c where c.id = :contratoId")
    Optional<AtaRegistroPreco> findByContrato(Long contratoId);
}

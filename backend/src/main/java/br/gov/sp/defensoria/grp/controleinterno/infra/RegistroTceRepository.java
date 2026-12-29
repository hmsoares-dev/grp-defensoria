package br.gov.sp.defensoria.grp.controleinterno.infra;

import br.gov.sp.defensoria.grp.controleinterno.dominio.EspecieRegistro;
import br.gov.sp.defensoria.grp.controleinterno.dominio.RegistroTce;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RegistroTceRepository extends JpaRepository<RegistroTce, Long> {

    @Query("SELECT DISTINCT r FROM RegistroTce r LEFT JOIN FETCH r.processo LEFT JOIN FETCH r.providencias WHERE r.especie = :especie")
    List<RegistroTce> daEspecie(EspecieRegistro especie);

    @Query("SELECT DISTINCT r FROM RegistroTce r LEFT JOIN FETCH r.providencias WHERE r.processo.id = :processoId ORDER BY r.id")
    List<RegistroTce> doProcesso(Long processoId);

    List<RegistroTce> findByAnteriorIdOrderById(Long anteriorId);

    boolean existsByProcessoId(Long processoId);

    boolean existsByAnteriorId(Long anteriorId);
}

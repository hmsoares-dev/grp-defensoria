package br.gov.sp.defensoria.grp.equipamentos.infra;

import br.gov.sp.defensoria.grp.equipamentos.dominio.TipoEquipamento;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface TipoEquipamentoRepository extends JpaRepository<TipoEquipamento, Long> {

    /** Segura o tipo até o fim da gravação, para duas mudanças não criarem períodos sobrepostos. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM TipoEquipamento t WHERE t.id = :id")
    Optional<TipoEquipamento> travar(Long id);

    @Query("SELECT c.tipo.id FROM CampoEquipamento c WHERE c.id = :campoId")
    Optional<Long> doCampo(Long campoId);
}

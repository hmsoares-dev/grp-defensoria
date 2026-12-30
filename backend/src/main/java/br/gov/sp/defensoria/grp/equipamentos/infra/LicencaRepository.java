package br.gov.sp.defensoria.grp.equipamentos.infra;

import br.gov.sp.defensoria.grp.equipamentos.dominio.Licenca;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface LicencaRepository extends JpaRepository<Licenca, Long> {

    @Query("SELECT DISTINCT l FROM Licenca l LEFT JOIN FETCH l.distribuicoes")
    List<Licenca> todas();

    /** Segura a licença até o fim da gravação, para duas entregas simultâneas não usarem o mesmo saldo. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM Licenca l WHERE l.id = :id")
    Optional<Licenca> travar(Long id);

    @Query("SELECT d.licenca.id FROM DistribuicaoLicenca d WHERE d.id = :distribuicaoId")
    Optional<Long> daDistribuicao(Long distribuicaoId);
}

package br.gov.sp.defensoria.grp.equipamentos.infra;

import br.gov.sp.defensoria.grp.equipamentos.dominio.Aparelho;
import br.gov.sp.defensoria.grp.equipamentos.dominio.EntregaAparelho;
import br.gov.sp.defensoria.grp.equipamentos.dominio.EspecieAparelho;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;

public interface AparelhoRepository extends JpaRepository<Aparelho, Long> {

    @Query("SELECT DISTINCT a FROM Aparelho a LEFT JOIN FETCH a.entregas WHERE a.especie = :especie")
    List<Aparelho> daEspecie(EspecieAparelho especie);

    /** Segura o aparelho até o fim da gravação: duas pessoas não entregam o mesmo ao mesmo tempo. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Aparelho a WHERE a.id = :id")
    Optional<Aparelho> travar(Long id);

    @Query("SELECT e.aparelho.id FROM EntregaAparelho e WHERE e.id = :entregaId")
    Optional<Long> daEntrega(Long entregaId);

    @Query("SELECT e FROM EntregaAparelho e JOIN FETCH e.aparelho WHERE e.id = :id")
    Optional<EntregaAparelho> entrega(Long id);

    /** Consulta antes de gravar o que mudou: a repetição vira mensagem, não erro do banco. */
    @QueryHints(@QueryHint(name = "org.hibernate.flushMode", value = "COMMIT"))
    @Query("SELECT a FROM Aparelho a WHERE a.imei IN :imeis OR a.imei2 IN :imeis")
    List<Aparelho> comImei(List<String> imeis);

    @QueryHints(@QueryHint(name = "org.hibernate.flushMode", value = "COMMIT"))
    List<Aparelho> findByLinha(String linha);
}

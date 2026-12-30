package br.gov.sp.defensoria.grp.equipamentos.infra;

import br.gov.sp.defensoria.grp.equipamentos.dominio.Aparelho;
import br.gov.sp.defensoria.grp.equipamentos.dominio.EntregaAparelho;
import br.gov.sp.defensoria.grp.equipamentos.dominio.EnvioTermo;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;

public interface AparelhoRepository extends JpaRepository<Aparelho, Long> {

    @Query("SELECT DISTINCT a FROM Aparelho a LEFT JOIN FETCH a.entregas WHERE a.tipo.id = :tipoId")
    List<Aparelho> doTipo(Long tipoId);

    @Query("SELECT DISTINCT a.tipo.id FROM Aparelho a")
    Set<Long> tiposComEquipamento();

    @Query("SELECT DISTINCT KEY(v).id FROM Aparelho a JOIN a.valores v")
    Set<Long> camposPreenchidos();

    @Query("SELECT e FROM EntregaAparelho e JOIN FETCH e.aparelho a JOIN FETCH a.tipo")
    List<EntregaAparelho> todasEntregas();

    @Query("SELECT x FROM EnvioTermo x JOIN FETCH x.entrega e JOIN FETCH e.aparelho a JOIN FETCH a.tipo WHERE x.login = :login "
            + "AND x.situacao <> br.gov.sp.defensoria.grp.equipamentos.dominio.EnvioTermo.Situacao.CANCELADO ORDER BY x.id DESC")
    List<EnvioTermo> enviosPara(String login);

    @Query("SELECT x FROM EnvioTermo x JOIN FETCH x.entrega e JOIN FETCH e.aparelho a JOIN FETCH a.tipo "
            + "WHERE x.situacao <> br.gov.sp.defensoria.grp.equipamentos.dominio.EnvioTermo.Situacao.CANCELADO ORDER BY x.id DESC")
    List<EnvioTermo> enviosDeTodos();

    @Query("SELECT x FROM EnvioTermo x WHERE x.id = :id")
    Optional<EnvioTermo> envio(Long id);

    @Query("SELECT x.entrega.aparelho.id FROM EnvioTermo x WHERE x.id = :envioId")
    Optional<Long> doEnvio(Long envioId);

    /** Segura o equipamento até o fim da gravação: duas pessoas não entregam o mesmo ao mesmo tempo. */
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

    @QueryHints(@QueryHint(name = "org.hibernate.flushMode", value = "COMMIT"))
    @Query("SELECT a FROM Aparelho a JOIN a.valores v WHERE KEY(v).id = :campoId AND lower(VALUE(v)) = lower(:valor)")
    List<Aparelho> comValor(Long campoId, String valor);
}

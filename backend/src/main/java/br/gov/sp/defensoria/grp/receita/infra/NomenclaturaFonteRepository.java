package br.gov.sp.defensoria.grp.receita.infra;

import br.gov.sp.defensoria.grp.receita.dominio.NomenclaturaFonte;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface NomenclaturaFonteRepository extends JpaRepository<NomenclaturaFonte, Long> {

    List<NomenclaturaFonte> findAllByOrderByInicioDesc();

    List<NomenclaturaFonte> findAllByFonteIdOrderByInicioDesc(Long fonteId);

    /** Fontes que usam o código em "inicio" ou depois. */
    @Query("SELECT n.fonteId FROM NomenclaturaFonte n WHERE n.codigo = :codigo AND (n.fim IS NULL OR n.fim >= :inicio)")
    List<Long> fontesComCodigo(String codigo, LocalDate inicio);
}

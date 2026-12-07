package br.gov.sp.defensoria.grp.receita.infra;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Consulta as combinações válidas de natureza + fonte (tabela receita.natureza_fonte). */
public interface NaturezaFonteRepository extends Repository<br.gov.sp.defensoria.grp.receita.dominio.NaturezaReceita, Long> {

    @Query(value = "SELECT count(*) FROM receita.natureza_fonte WHERE unidade_gestora_id = :ug AND exercicio = :ano",
            nativeQuery = true)
    long contarCombinacoes(@Param("ug") Long ug, @Param("ano") int ano);

    @Query(value = """
            SELECT count(*) > 0 FROM receita.natureza_fonte
            WHERE unidade_gestora_id = :ug AND exercicio = :ano AND natureza_id = :natureza AND fonte_id = :fonte
            """, nativeQuery = true)
    boolean combinacaoValida(@Param("ug") Long ug, @Param("ano") int ano,
                             @Param("natureza") Long natureza, @Param("fonte") Long fonte);
}

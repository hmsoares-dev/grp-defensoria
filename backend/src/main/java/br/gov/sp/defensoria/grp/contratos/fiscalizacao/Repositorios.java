package br.gov.sp.defensoria.grp.contratos.fiscalizacao;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface OcorrenciaRepository extends JpaRepository<Ocorrencia, Long> {

    List<Ocorrencia> findAllByContratoIdOrderByNumeroDesc(Long contratoId);

    List<Ocorrencia> findAllByProcessoSancionatorioIdOrderByNumeroAsc(Long processoId);

    @Query("select coalesce(max(o.numero), 0) from Ocorrencia o where o.contrato.id = :contratoId")
    int ultimoNumero(Long contratoId);
}

interface IndicadorImrRepository extends JpaRepository<IndicadorImr, Long> {

    List<IndicadorImr> findAllByContratoIdOrderByIdAsc(Long contratoId);
}

interface AtesteRepository extends JpaRepository<Ateste, Long> {

    List<Ateste> findAllByContratoIdOrderByCompetenciaDescIdDesc(Long contratoId);

    List<Ateste> findAllByDespesaIdOrderByCompetenciaDescIdDesc(Long despesaId);

    boolean existsByDespesaIdAndTipoDocumentoAndNumeroDocumentoAndIdNot(Long despesaId,
            br.gov.sp.defensoria.grp.contratos.dominio.TipoDocumentoPagamento tipo, String numero, Long id);

    boolean existsByContratoIdAndTipoDocumentoAndNumeroDocumentoAndIdNot(Long contratoId,
            br.gov.sp.defensoria.grp.contratos.dominio.TipoDocumentoPagamento tipo, String numero, Long id);

    @Query("select count(a) > 0 from Ateste a join a.resultados r where r.indicador.id = :indicadorId")
    boolean existsResultadoDoIndicador(Long indicadorId);

    @Query("select coalesce(sum(d.valor), 0) from Ateste a join a.descontosMulta d where d.processo.id = :processoId "
            + "and a.situacao = br.gov.sp.defensoria.grp.contratos.fiscalizacao.Ateste.Situacao.ATESTADO")
    java.math.BigDecimal somaDescontosAtestados(Long processoId);

    @Query("select coalesce(sum(d.valor), 0) from Ateste a join a.descontosMulta d where d.processo.id = :processoId "
            + "and a.id <> :atesteId")
    java.math.BigDecimal somaDescontosOutrosAtestes(Long processoId, Long atesteId);

    @Query("select count(a) > 0 from Ateste a join a.descontosMulta d where d.processo.id = :processoId")
    boolean existsDescontoDoProcesso(Long processoId);
}

interface ProcessoSancionatorioRepository extends JpaRepository<ProcessoSancionatorio, Long> {

    List<ProcessoSancionatorio> findAllByContratoIdOrderByDataAberturaDescIdDesc(Long contratoId);
}

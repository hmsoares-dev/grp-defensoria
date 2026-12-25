package br.gov.sp.defensoria.grp.licitacoes.aplicacao;

import br.gov.sp.defensoria.grp.licitacoes.dominio.ArquivoProcesso;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Demanda;
import br.gov.sp.defensoria.grp.licitacoes.dominio.DocumentoPlanejamento;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.TipoDocumento;
import br.gov.sp.defensoria.grp.licitacoes.dominio.EnvioPncp;
import br.gov.sp.defensoria.grp.licitacoes.dominio.FaseProcesso;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ItemPca;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ItemProcesso;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Pca;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ProcessoContratacao;
import br.gov.sp.defensoria.grp.licitacoes.dominio.SituacaoEnvio;
import br.gov.sp.defensoria.grp.licitacoes.dominio.UnidadePncp;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface DemandaRepository extends JpaRepository<Demanda, Long> {

    @Query("select coalesce(max(d.numero), 0) from Demanda d where d.unidadeGestora.id = :ugId and d.anoDocumento = :ano")
    int ultimoNumero(Long ugId, short ano);

    boolean existsByUnidadeGestoraIdAndAnoDocumentoAndNumero(Long ugId, short ano, int numero);

    @Query("select d from Demanda d join fetch d.unidadeGestora where (:ano is null or d.ano = :ano) "
            + "order by d.ano desc, d.anoDocumento desc, d.numero desc")
    List<Demanda> listar(Short ano);
}

interface PcaRepository extends JpaRepository<Pca, Long> {

    Optional<Pca> findByUnidadeGestoraIdAndAno(Long ugId, short ano);

    @Query("select p from Pca p join fetch p.unidadeGestora order by p.ano desc, p.unidadeGestora.codigo")
    List<Pca> listar();
}

interface ItemPcaRepository extends JpaRepository<ItemPca, Long> {

    List<ItemPca> findAllByPcaIdOrderByNumeroItem(Long pcaId);

    List<ItemPca> findAllByDemandaId(Long demandaId);

    @Query("select coalesce(max(i.numeroItem), 0) from ItemPca i where i.pca.id = :pcaId")
    int ultimoNumero(Long pcaId);
}

interface ProcessoRepository extends JpaRepository<ProcessoContratacao, Long> {

    @Query("select coalesce(max(p.numero), 0) from ProcessoContratacao p where p.unidadeGestora.id = :ugId and p.ano = :ano")
    int ultimoNumero(Long ugId, short ano);

    @Query("select p from ProcessoContratacao p join fetch p.unidadeGestora order by p.ano desc, p.numero desc")
    List<ProcessoContratacao> listar();
}

interface ItemProcessoRepository extends JpaRepository<ItemProcesso, Long> {

    List<ItemProcesso> findAllByProcessoIdOrderByNumeroItem(Long processoId);

    @Query("select coalesce(max(i.numeroItem), 0) from ItemProcesso i where i.processo.id = :processoId")
    int ultimoNumero(Long processoId);

    @Query("select i from ItemProcesso i join fetch i.processo where i.itemPca.id in :ids")
    List<ItemProcesso> doPca(List<Long> ids);

    boolean existsByItemPcaId(Long itemPcaId);
}

interface FaseProcessoRepository extends JpaRepository<FaseProcesso, Long> {

    List<FaseProcesso> findAllByProcessoIdOrderByInicioAscIdAsc(Long processoId);
}

interface DocumentoPlanejamentoRepository extends JpaRepository<DocumentoPlanejamento, Long> {

    Optional<DocumentoPlanejamento> findByProcessoIdAndTipo(Long processoId, TipoDocumento tipo);
}

interface ArquivoProcessoRepository extends JpaRepository<ArquivoProcesso, Long> {

    List<ArquivoProcesso> findAllByProcessoIdOrderById(Long processoId);
}

interface EnvioPncpRepository extends JpaRepository<EnvioPncp, Long> {

    List<EnvioPncp> findAllByOrderByIdDesc(Pageable p);

    Optional<EnvioPncp> findFirstByProcessoIdAndAlvoAndSituacaoOrderByIdDesc(Long processoId, String alvo, SituacaoEnvio situacao);

    List<EnvioPncp> findAllByPcaIdOrderByIdDesc(Long pcaId);

    List<EnvioPncp> findAllByProcessoIdOrderByIdDesc(Long processoId);

    List<EnvioPncp> findAllByPcaIdAndSituacaoIn(Long pcaId, List<SituacaoEnvio> situacoes);

    List<EnvioPncp> findAllByProcessoIdAndSituacaoIn(Long processoId, List<SituacaoEnvio> situacoes);
}

interface UnidadePncpRepository extends JpaRepository<UnidadePncp, Long> {

    Optional<UnidadePncp> findByUnidadeGestoraId(Long ugId);
}

package br.gov.sp.defensoria.grp.controleinterno.infra;

import br.gov.sp.defensoria.grp.controleinterno.dominio.ArquivoTce;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ArquivoTceRepository extends JpaRepository<ArquivoTce, Long> {

    /** Dados do arquivo sem o conteúdo, que só é lido ao baixar. */
    record Resumo(Long id, Long itemId, String titulo, String nomeArquivo, long tamanho, String criadoPor, Instant criadoEm) {
    }

    String RESUMO = "SELECT new br.gov.sp.defensoria.grp.controleinterno.infra.ArquivoTceRepository$Resumo(a.id, a.itemId,"
            + " a.titulo, a.nomeArquivo, a.tamanho, a.criadoPor, a.criadoEm) FROM ArquivoTce a ";

    @Query(RESUMO + "WHERE a.processoId = :id ORDER BY a.id")
    List<Resumo> doProcesso(Long id);

    @Query(RESUMO + "WHERE a.registroId = :id ORDER BY a.id")
    List<Resumo> doRegistro(Long id);

    @Query(RESUMO + "WHERE a.itemId IN (SELECT i.id FROM ItemPrestacao i WHERE i.prestacao.id = :id) ORDER BY a.id")
    List<Resumo> daPrestacao(Long id);
}

package br.gov.sp.defensoria.grp.portal.aplicacao;

import br.gov.sp.defensoria.grp.portal.dominio.AcessoFornecedor;
import br.gov.sp.defensoria.grp.portal.dominio.ArquivoEnvio;
import br.gov.sp.defensoria.grp.portal.dominio.DocumentoContrato;
import br.gov.sp.defensoria.grp.portal.dominio.Envio;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface AcessoFornecedorRepository extends JpaRepository<AcessoFornecedor, Long> {

    /** O e-mail é gravado sempre em minúsculas. */
    Optional<AcessoFornecedor> findByEmail(String email);
}

interface EnvioRepository extends JpaRepository<Envio, Long> {

    List<Envio> findAllByFornecedorIdOrderByIdDesc(Long fornecedorId);

    List<Envio> findAllByOrderByIdDesc();

    @Query(nativeQuery = true, value = """
            SELECT EXISTS (SELECT 1 FROM portal.envio WHERE fornecedor_id = :fornecedor AND situacao <> 'DEVOLVIDA'
               AND comum.chave_documento(numero_nota) = comum.chave_documento(:numero) AND data_emissao = :emissao)
            """)
    boolean jaEnviada(Long fornecedor, String numero, LocalDate emissao);
}

interface DocumentoContratoRepository extends JpaRepository<DocumentoContrato, Long> {

    List<DocumentoContrato> findAllByContratoId(Long contratoId);
}

interface ArquivoEnvioRepository extends JpaRepository<ArquivoEnvio, Long> {

    /** Dados do arquivo sem o conteúdo, para as listas. */
    record Resumo(Long id, Long envioId, ArquivoEnvio.Tipo tipo, String nome, long tamanho) {
    }

    @Query("""
            select new br.gov.sp.defensoria.grp.portal.aplicacao.ArquivoEnvioRepository$Resumo(
                   a.id, a.envioId, a.tipo, a.nomeArquivo, a.tamanho)
              from ArquivoEnvio a where a.envioId in ?1 order by a.id
            """)
    List<Resumo> resumos(Collection<Long> envios);
}

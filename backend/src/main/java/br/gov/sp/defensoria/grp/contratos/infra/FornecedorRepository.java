package br.gov.sp.defensoria.grp.contratos.infra;

import br.gov.sp.defensoria.grp.contratos.dominio.Fornecedor;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FornecedorRepository extends JpaRepository<Fornecedor, Long> {

    boolean existsByDocumento(String documento);

    boolean existsByDocumentoAndIdNot(String documento, Long id);

    /** Pesquisa por nome, nome fantasia ou CPF/CNPJ (só letras e números). Termo vazio traz todos. */
    @Query("""
            select f from Fornecedor f
            where (:termo = ''
                   or lower(f.nome) like lower(concat('%', :termo, '%'))
                   or lower(coalesce(f.nomeFantasia, '')) like lower(concat('%', :termo, '%'))
                   or (:digitos <> '' and f.documento like concat('%', :digitos, '%')))
              and (:somenteAtivos = false or f.ativo = true)
            order by f.nome
            """)
    List<Fornecedor> pesquisar(String termo, String digitos, boolean somenteAtivos);
}

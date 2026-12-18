package br.gov.sp.defensoria.grp.tabelas.infra;

import br.gov.sp.defensoria.grp.tabelas.dominio.Conta;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContaRepository extends JpaRepository<Conta, Long> {

    boolean existsByCodigo(String codigo);

    java.util.List<Conta> findAllByOrderByCodigoAsc();
}

package br.gov.sp.defensoria.grp.imoveis.infra;

import br.gov.sp.defensoria.grp.imoveis.dominio.Imovel;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImovelRepository extends JpaRepository<Imovel, Long> {

    List<Imovel> findAllByOrderByNome();

    Optional<Imovel> findByNomeIgnoreCase(String nome);

    boolean existsByRegionalId(Long regionalId);
}

package br.gov.sp.defensoria.grp.frota.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.frota.dominio.Manutencao;
import br.gov.sp.defensoria.grp.frota.dominio.Manutencao.Situacao;
import br.gov.sp.defensoria.grp.frota.dominio.Manutencao.Tipo;
import br.gov.sp.defensoria.grp.frota.dominio.Veiculo;
import br.gov.sp.defensoria.grp.frota.dominio.Veiculo.Propriedade;
import br.gov.sp.defensoria.grp.frota.infra.ManutencaoRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Acompanhamento de revisões e reparos dos veículos próprios. */
@Service
@Transactional
public class ManutencaoService {

    public record Dados(Long veiculoId, Tipo tipo, Situacao situacao, LocalDate dataEntrada, LocalDate dataSaida,
                        Integer km, String oficina, String descricao, String documento, BigDecimal valor,
                        LocalDate proximaRevisaoData, Integer proximaRevisaoKm) {
    }

    private final ManutencaoRepository manutencoes;
    private final CadastrosFrotaService cadastros;

    ManutencaoService(ManutencaoRepository manutencoes, CadastrosFrotaService cadastros) {
        this.manutencoes = manutencoes;
        this.cadastros = cadastros;
    }

    @Transactional(readOnly = true)
    public List<Manutencao> listar(Long veiculoId) {
        return veiculoId == null ? manutencoes.findAllByOrderByDataEntradaDescIdDesc()
                : manutencoes.findByVeiculoIdOrderByDataEntradaDescIdDesc(veiculoId);
    }

    public Manutencao salvar(Long id, Dados d) {
        Manutencao m = id == null ? new Manutencao()
                : manutencoes.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Manutenção não encontrada."));
        if (d.veiculoId() != null) {
            Veiculo v = cadastros.veiculo(d.veiculoId());
            if (v.getPropriedade() != Propriedade.PROPRIO) {
                throw new RegraNegocioException("Revisões e reparos são acompanhados só para veículos próprios. "
                        + "A manutenção do veículo locado é da locadora.");
            }
            m.alterar(d.veiculoId(), d.tipo(), d.situacao(), d.dataEntrada(), d.dataSaida(), d.km(), d.oficina(),
                    d.descricao(), d.documento(), d.valor(), d.proximaRevisaoData(), d.proximaRevisaoKm());
            if (d.situacao() != Situacao.AGENDADA) {
                v.registrarKm(d.km());
            }
        } else {
            m.alterar(null, d.tipo(), d.situacao(), d.dataEntrada(), d.dataSaida(), d.km(), d.oficina(), d.descricao(),
                    d.documento(), d.valor(), d.proximaRevisaoData(), d.proximaRevisaoKm());
        }
        return manutencoes.save(m);
    }

    public void excluir(Long id) {
        manutencoes.delete(manutencoes.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Manutenção não encontrada.")));
    }
}

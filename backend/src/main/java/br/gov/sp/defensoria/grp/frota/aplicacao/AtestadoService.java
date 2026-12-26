package br.gov.sp.defensoria.grp.frota.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.frota.dominio.Abastecimento;
import br.gov.sp.defensoria.grp.frota.dominio.Atestado;
import br.gov.sp.defensoria.grp.frota.dominio.Atestado.Avaliacao;
import br.gov.sp.defensoria.grp.frota.dominio.Corrida;
import br.gov.sp.defensoria.grp.frota.dominio.Empresa;
import br.gov.sp.defensoria.grp.frota.dominio.TipoAtestado;
import br.gov.sp.defensoria.grp.frota.dominio.TipoAtestado.Competencia;
import br.gov.sp.defensoria.grp.frota.dominio.Unidade;
import br.gov.sp.defensoria.grp.frota.dominio.Veiculo;
import br.gov.sp.defensoria.grp.frota.dominio.Veiculo.Propriedade;
import br.gov.sp.defensoria.grp.frota.dominio.VeiculoAtestado;
import br.gov.sp.defensoria.grp.frota.infra.AtestadoRepository;
import br.gov.sp.defensoria.grp.frota.infra.EmpresaRepository;
import br.gov.sp.defensoria.grp.frota.infra.VeiculoRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Atestados de utilização: criação pela Unidade, preenchimento, envio ao DIM e devolução para correção. */
@Service
@Transactional
public class AtestadoService {

    public static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    public record ItemVeiculo(Long veiculoId, Integer kmInicial, Integer kmFinal, String observacao) {
    }

    public record ItemCorrida(LocalDate data, String numeroChamado, String solicitante, String passageiro,
                              String origem, String destino, String justificativa, BigDecimal km, BigDecimal valor) {
    }

    public record ItemAbastecimento(LocalDate data, String cupom, Long veiculoId, String posto, Integer hodometro,
                                    Abastecimento.Combustivel combustivel, BigDecimal litros, BigDecimal valor) {
    }

    public record Dados(Long empresaId, Boolean houveUtilizacao, Avaliacao avaliacao, String ocorrencias,
                        String responsavelNome, String responsavelCargo, List<ItemVeiculo> veiculos,
                        List<ItemCorrida> corridas, List<ItemAbastecimento> abastecimentos) {
    }

    public record Filtro(Integer ano, Integer mes, TipoAtestado tipo, Long unidadeId, Atestado.Situacao situacao) {
    }

    private final AtestadoRepository atestados;
    private final CadastrosFrotaService cadastros;
    private final EmpresaRepository empresas;
    private final VeiculoRepository veiculos;
    private final RegrasDoSistema regras;

    AtestadoService(AtestadoRepository atestados, CadastrosFrotaService cadastros, EmpresaRepository empresas,
                    VeiculoRepository veiculos, RegrasDoSistema regras) {
        this.regras = regras;
        this.atestados = atestados;
        this.cadastros = cadastros;
        this.empresas = empresas;
        this.veiculos = veiculos;
    }

    static LocalDate hoje() {
        return LocalDate.now(FUSO);
    }

    @Transactional(readOnly = true)
    public List<Atestado> listar(Filtro f) {
        int ano = f.ano() == null ? hoje().getYear() : f.ano();
        return atestados.findByAnoOrderByMesAscQuinzenaAsc((short) ano).stream()
                .filter(a -> f.mes() == null || a.getMes() == f.mes())
                .filter(a -> f.tipo() == null || a.getTipo() == f.tipo())
                .filter(a -> f.unidadeId() == null || a.getUnidadeId().equals(f.unidadeId()))
                .filter(a -> f.situacao() == null || a.getSituacao() == f.situacao())
                .toList();
    }

    @Transactional(readOnly = true)
    public Atestado atestado(Long id) {
        return atestados.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Atestado não encontrado."));
    }

    /** Abre o atestado da unidade no período, já com a empresa e (na locação) os veículos locados da unidade. */
    public Atestado criar(TipoAtestado tipo, Long unidadeId, Integer ano, Integer mes, Integer quinzena) {
        if (tipo == null || unidadeId == null || ano == null || mes == null) {
            throw new RegraNegocioException("Informe o tipo de atestado, a unidade, o mês e o ano.");
        }
        Unidade u = cadastros.unidade(unidadeId);
        if (!u.isAtiva()) {
            throw new RegraNegocioException("A unidade " + u.getNome() + " está inativa.");
        }
        if (!u.dispoe(tipo)) {
            throw new RegraNegocioException("A unidade " + u.getNome() + " não dispõe de "
                    + tipo.servico().descricao().toLowerCase() + ". Ajuste em Frota > Unidades e serviços.");
        }
        Competencia c = tipo.competencia(ano, mes, quinzena, regras::inteiro);
        if (c.inicio().isAfter(hoje())) {
            throw new RegraNegocioException("O período " + c.descricao() + " ainda não começou.");
        }
        atestados.findByTipoAndUnidadeIdAndAnoAndMesAndQuinzena(tipo, unidadeId, (short) c.ano(), (short) c.mes(),
                (short) c.quinzena()).ifPresent(a -> {
                    throw new RegraNegocioException("Já existe o " + tipo.titulo().toLowerCase() + " de " + u.getNome()
                            + " para " + c.descricao() + ".");
                });
        Atestado a = new Atestado(tipo, unidadeId, c);
        List<Empresa> ativas = empresas.findByServicoAndAtivaTrueOrderByNome(tipo.servico());
        a.alterar(ativas.size() == 1 ? ativas.getFirst().getId() : null, tipo == TipoAtestado.LOCACAO, null, null,
                null, null);
        if (tipo == TipoAtestado.LOCACAO) {
            for (Veiculo v : veiculos.findByUnidadeIdAndPropriedadeAndAtivoTrueOrderByPlaca(unidadeId, Propriedade.LOCADO)) {
                a.getVeiculos().add(new VeiculoAtestado(a, v.getId(), null, null, v.getValorMensal(), null));
                if (a.getEmpresaId() == null) {
                    a.alterar(v.getLocadoraId(), true, null, null, null, null);
                }
            }
        }
        return atestados.save(a);
    }

    public Atestado salvar(Long id, Dados d) {
        Atestado a = atestado(id);
        a.exigirRascunho();
        if (d.empresaId() != null && empresas.findById(d.empresaId())
                .filter(e -> e.getServico() == a.getTipo().servico()).isEmpty()) {
            throw new RegraNegocioException("A empresa escolhida não presta " + a.getTipo().servico().descricao().toLowerCase() + ".");
        }
        boolean houve = d.houveUtilizacao() == null || d.houveUtilizacao();
        a.alterar(d.empresaId(), houve, d.avaliacao(), d.ocorrencias(), d.responsavelNome(), d.responsavelCargo());
        switch (a.getTipo()) {
            case LOCACAO -> trocarVeiculos(a, d.veiculos() == null ? List.of() : d.veiculos());
            case APLICATIVO -> {
                a.getCorridas().clear();
                if (a.isHouveUtilizacao() && d.corridas() != null) {
                    for (ItemCorrida c : d.corridas()) {
                        a.getCorridas().add(new Corrida(a, c.data(), c.numeroChamado(), c.solicitante(), c.passageiro(),
                                c.origem(), c.destino(), c.justificativa(), c.km(), c.valor()));
                    }
                }
            }
            case COMBUSTIVEL -> {
                a.getAbastecimentos().clear();
                if (a.isHouveUtilizacao() && d.abastecimentos() != null) {
                    for (ItemAbastecimento i : d.abastecimentos()) {
                        Veiculo v = i.veiculoId() == null ? null : cadastros.veiculo(i.veiculoId());
                        a.getAbastecimentos().add(new Abastecimento(a, i.data(), i.cupom(), i.veiculoId(), i.posto(),
                                i.hodometro(), i.combustivel(), i.litros(), i.valor()));
                        if (v != null) {
                            v.registrarKm(i.hodometro());
                        }
                    }
                }
            }
        }
        return a;
    }

    private void trocarVeiculos(Atestado a, List<ItemVeiculo> itens) {
        Set<Long> vistos = new HashSet<>();
        a.getVeiculos().clear();
        atestados.flush();
        for (ItemVeiculo i : itens) {
            if (i.veiculoId() == null) {
                throw new RegraNegocioException("Informe o veículo.");
            }
            if (!vistos.add(i.veiculoId())) {
                throw new RegraNegocioException("O mesmo veículo foi incluído duas vezes.");
            }
            Veiculo v = cadastros.veiculo(i.veiculoId());
            if (v.getPropriedade() != Propriedade.LOCADO) {
                throw new RegraNegocioException("O veículo " + v.getPlaca() + " não é locado.");
            }
            a.getVeiculos().add(new VeiculoAtestado(a, v.getId(), i.kmInicial(), i.kmFinal(), v.getValorMensal(),
                    i.observacao()));
            v.registrarKm(i.kmFinal());
        }
    }

    public Atestado enviar(Long id, String login) {
        Atestado a = atestado(id);
        a.enviar(login, hoje());
        return a;
    }

    public Atestado devolver(Long id, String motivo) {
        Atestado a = atestado(id);
        a.devolver(motivo);
        return a;
    }

    public void excluir(Long id) {
        Atestado a = atestado(id);
        if (a.getSituacao() != Atestado.Situacao.RASCUNHO) {
            throw new RegraNegocioException("Atestado enviado não pode ser excluído.");
        }
        atestados.delete(a);
    }
}

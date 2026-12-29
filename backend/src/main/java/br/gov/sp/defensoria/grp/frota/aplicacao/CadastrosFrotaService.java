package br.gov.sp.defensoria.grp.frota.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.frota.dominio.Empresa;
import br.gov.sp.defensoria.grp.frota.dominio.Servico;
import br.gov.sp.defensoria.grp.frota.dominio.Unidade;
import br.gov.sp.defensoria.grp.frota.dominio.Veiculo;
import br.gov.sp.defensoria.grp.frota.dominio.Veiculo.Combustivel;
import br.gov.sp.defensoria.grp.frota.dominio.Veiculo.Propriedade;
import br.gov.sp.defensoria.grp.frota.infra.EmpresaRepository;
import br.gov.sp.defensoria.grp.frota.infra.UnidadeRepository;
import br.gov.sp.defensoria.grp.frota.infra.VeiculoRepository;
import br.gov.sp.defensoria.grp.unidades.UnidadesDaDefensoria;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cadastros da frota: unidades (e serviços de que dispõem), empresas contratadas e veículos. */
@Service
@Transactional
public class CadastrosFrotaService {

    /** @param unidadeDefensoriaId Unidade do cadastro da Defensoria; só vale ao incluir */
    public record DadosUnidade(Long unidadeDefensoriaId, Boolean ativa, Boolean usaVeiculoProprio, Boolean usaLocacao,
                               Boolean usaAplicativo, Boolean usaCombustivel) {
    }

    public record DadosEmpresa(Servico servico, String nome, String cnpj, String numeroContrato,
                               LocalDate vigenciaFim, Boolean ativa) {
    }

    public record DadosVeiculo(Propriedade propriedade, String placa, String prefixo, String marcaModelo,
                               Integer anoFabricacao, Integer anoModelo, String cor, Combustivel combustivel,
                               String renavam, Long unidadeId, Long locadoraId, BigDecimal valorMensal,
                               Boolean comMotorista, String cartaoCombustivel, Integer kmAtual, Boolean ativo,
                               String observacao) {
    }

    private final UnidadeRepository unidades;
    private final EmpresaRepository empresas;
    private final VeiculoRepository veiculos;

    private final UnidadesDaDefensoria cadastro;
    private final EntityManager banco;

    CadastrosFrotaService(UnidadeRepository unidades, EmpresaRepository empresas, VeiculoRepository veiculos,
                          UnidadesDaDefensoria cadastro, EntityManager banco) {
        this.cadastro = cadastro;
        this.banco = banco;
        this.unidades = unidades;
        this.empresas = empresas;
        this.veiculos = veiculos;
    }

    private static boolean sim(Boolean b) {
        return Boolean.TRUE.equals(b);
    }

    // ---------- Unidades ----------

    @Transactional(readOnly = true)
    public List<Unidade> unidades() {
        return unidades.findAllByOrderByNome();
    }

    @Transactional(readOnly = true)
    public Unidade unidade(Long id) {
        return unidades.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Unidade não encontrada."));
    }

    public Unidade salvarUnidade(Long id, DadosUnidade d) {
        Unidade u = id == null ? novaUnidade(d.unidadeDefensoriaId()) : unidade(id);
        u.alterar(d.ativa() == null || d.ativa(), sim(d.usaVeiculoProprio()), sim(d.usaLocacao()), sim(d.usaAplicativo()),
                sim(d.usaCombustivel()));
        if (id == null) {
            unidades.saveAndFlush(u);
            // o nome e o endereço vêm do cadastro de Unidades
            banco.refresh(u);
        }
        return u;
    }

    private Unidade novaUnidade(Long unidadeDefensoriaId) {
        if (unidadeDefensoriaId == null) {
            throw new RegraNegocioException("Escolha a Unidade.");
        }
        cadastro.exigirUnidade(unidadeDefensoriaId, null);
        unidades.findByUnidadeDefensoriaId(unidadeDefensoriaId).ifPresent(o -> {
            throw new RegraNegocioException("A " + o.getNome() + " já está na Frota.");
        });
        return new Unidade(unidadeDefensoriaId);
    }

    // ---------- Empresas ----------

    @Transactional(readOnly = true)
    public List<Empresa> empresas() {
        return empresas.findAllByOrderByServicoAscNomeAsc();
    }

    @Transactional(readOnly = true)
    public Empresa empresa(Long id) {
        return empresas.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Empresa não encontrada."));
    }

    public Empresa salvarEmpresa(Long id, DadosEmpresa d) {
        Empresa e = id == null ? new Empresa() : empresa(id);
        e.alterar(d.servico(), d.nome(), d.cnpj(), d.numeroContrato(), d.vigenciaFim(), d.ativa() == null || d.ativa());
        empresas.findByServicoAndNomeIgnoreCase(e.getServico(), e.getNome())
                .filter(o -> !o.getId().equals(e.getId())).ifPresent(o -> {
                    throw new RegraNegocioException("A empresa " + o.getNome() + " já está cadastrada para este serviço.");
                });
        return empresas.save(e);
    }

    // ---------- Veículos ----------

    @Transactional(readOnly = true)
    public List<Veiculo> veiculos() {
        return veiculos.findAllByOrderByPlaca();
    }

    @Transactional(readOnly = true)
    public Veiculo veiculo(Long id) {
        return veiculos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Veículo não encontrado."));
    }

    public Veiculo salvarVeiculo(Long id, DadosVeiculo d) {
        Veiculo v = id == null ? new Veiculo() : veiculo(id);
        if (d.unidadeId() != null) {
            unidade(d.unidadeId());
        }
        if (d.propriedade() == Propriedade.LOCADO && d.locadoraId() != null
                && empresa(d.locadoraId()).getServico() != Servico.LOCACAO) {
            throw new RegraNegocioException("A empresa escolhida não é uma locadora de veículos.");
        }
        v.alterar(d.propriedade(), d.placa(), d.prefixo(), d.marcaModelo(), d.anoFabricacao(), d.anoModelo(),
                d.cor(), d.combustivel(), d.renavam(), d.unidadeId(), d.locadoraId(), d.valorMensal(),
                sim(d.comMotorista()), d.cartaoCombustivel(), d.kmAtual(), d.ativo() == null || d.ativo(),
                d.observacao());
        veiculos.findByPlaca(v.getPlaca()).filter(o -> !o.getId().equals(v.getId())).ifPresent(o -> {
            throw new RegraNegocioException("A placa " + o.getPlaca() + " já está cadastrada.");
        });
        return veiculos.save(v);
    }
}

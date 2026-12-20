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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cadastros da frota: unidades (e serviços de que dispõem), empresas contratadas e veículos. */
@Service
@Transactional
public class CadastrosFrotaService {

    public record DadosUnidade(String nome, String sigla, String regional, String endereco, Boolean ativa,
                               Boolean usaVeiculoProprio, Boolean usaLocacao, Boolean usaAplicativo,
                               Boolean usaCombustivel) {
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

    CadastrosFrotaService(UnidadeRepository unidades, EmpresaRepository empresas, VeiculoRepository veiculos) {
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
        Unidade u = id == null ? new Unidade() : unidade(id);
        u.alterar(d.nome(), d.sigla(), d.regional(), d.endereco(), d.ativa() == null || d.ativa(),
                sim(d.usaVeiculoProprio()), sim(d.usaLocacao()), sim(d.usaAplicativo()), sim(d.usaCombustivel()));
        unidades.findByNomeIgnoreCase(u.getNome()).filter(o -> !o.getId().equals(u.getId())).ifPresent(o -> {
            throw new RegraNegocioException("Já existe a unidade " + o.getNome() + ".");
        });
        return unidades.save(u);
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

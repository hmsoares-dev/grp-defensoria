package br.gov.sp.defensoria.grp.tabelas.api;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.orcamento.OrcamentoParaContratos;
import br.gov.sp.defensoria.grp.orcamento.OrcamentoParaContratos.NaturezaDespesa;
import br.gov.sp.defensoria.grp.tabelas.dominio.Conta;
import br.gov.sp.defensoria.grp.tabelas.dominio.ItemTabela;
import br.gov.sp.defensoria.grp.tabelas.dominio.TipoTabela;
import br.gov.sp.defensoria.grp.tabelas.infra.ContaRepository;
import br.gov.sp.defensoria.grp.tabelas.infra.ItemTabelaRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Plano de contas (tela "Conta" do sistema atual). */
@RestController
@RequestMapping("/api/v1/tabelas/contas")
class ContaController {

    private final ContaRepository contas;
    private final ItemTabelaRepository itens;
    private final OrcamentoParaContratos orcamento;

    ContaController(ContaRepository contas, ItemTabelaRepository itens, OrcamentoParaContratos orcamento) {
        this.contas = contas;
        this.itens = itens;
        this.orcamento = orcamento;
    }

    record ContaDto(Long id, String codigo, String descricao, Long naturezaDespesaId, String naturezaDespesa,
                    Long tipoContaId, String tipoConta, Long contaSubstituidaId, String contaSubstituida,
                    LocalDate inicio, boolean ativa, String observacao, Versao versao) {
    }

    record DadosRequest(
            @NotBlank(message = "Informe a descrição") @Size(max = 300, message = "No máximo 300 caracteres")
            String descricao,
            Long naturezaDespesaId,
            @NotNull(message = "Informe o tipo de conta") Long tipoContaId,
            Long contaSubstituidaId,
            @NotNull(message = "Informe o início") LocalDate inicio,
            Boolean ativa,
            @Size(max = 1000, message = "Observação: no máximo 1000 caracteres") String observacao) {
    }

    record NovaContaRequest(
            @NotBlank(message = "Informe o código")
            @Pattern(regexp = "^[0-9.]{1,30}$", message = "O código tem só números e pontos (ex.: 3.3.90.30)")
            String codigo,
            @NotNull @Valid DadosRequest dados) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    List<ContaDto> listar() {
        List<Conta> lista = contas.findAllByOrderByCodigoAsc();
        return paraDto(lista);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    ContaDto incluir(@Valid @RequestBody NovaContaRequest r) {
        String codigo = r.codigo().trim();
        if (contas.existsByCodigo(codigo)) {
            throw new RegraNegocioException("Já existe uma conta com o código " + codigo + ".");
        }
        Conta c = new Conta(codigo);
        c.alterar(validar(null, r.dados()));
        return paraDto(List.of(contas.save(c))).getFirst();
    }

    @PutMapping("/{id}")
    @Transactional
    ContaDto alterar(@PathVariable Long id, @Valid @RequestBody DadosRequest r) {
        Conta c = contas.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Conta não encontrada."));
        c.alterar(validar(id, r));
        return paraDto(List.of(c)).getFirst();
    }

    private Conta.Dados validar(Long id, DadosRequest r) {
        itens.findById(r.tipoContaId()).orElseThrow(() -> new RegraNegocioException("Tipo de conta não encontrado."))
                .exigirTipo(TipoTabela.TIPO_CONTA);
        if (r.naturezaDespesaId() != null && orcamento.naturezaDespesa(r.naturezaDespesaId()).isEmpty()) {
            throw new RegraNegocioException("Natureza de despesa não encontrada.");
        }
        if (r.contaSubstituidaId() != null) {
            if (Objects.equals(r.contaSubstituidaId(), id)) {
                throw new RegraNegocioException("A conta não pode substituir ela mesma.");
            }
            contas.findById(r.contaSubstituidaId())
                    .orElseThrow(() -> new RegraNegocioException("Conta substituída não encontrada."));
        }
        String obs = r.observacao() == null || r.observacao().isBlank() ? null : r.observacao().trim();
        return new Conta.Dados(r.descricao().trim(), r.naturezaDespesaId(), r.tipoContaId(), r.contaSubstituidaId(),
                r.inicio(), r.ativa() == null || r.ativa(), obs);
    }

    private List<ContaDto> paraDto(List<Conta> lista) {
        Map<Long, NaturezaDespesa> naturezas = orcamento.naturezasDespesa(lista.stream()
                        .map(Conta::getNaturezaDespesaId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(NaturezaDespesa::id, Function.identity()));
        Map<Long, String> tipos = itens.findAllByTipoOrderByDescricaoAsc(TipoTabela.TIPO_CONTA).stream()
                .collect(Collectors.toMap(ItemTabela::getId, ItemTabela::getDescricao));
        Map<Long, String> substituidas = contas.findAllById(lista.stream()
                        .map(Conta::getContaSubstituidaId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Conta::getId, Conta::getCodigo));
        return lista.stream().map(c -> {
            NaturezaDespesa n = c.getNaturezaDespesaId() == null ? null : naturezas.get(c.getNaturezaDespesaId());
            return new ContaDto(c.getId(), c.getCodigo(), c.getDescricao(), c.getNaturezaDespesaId(),
                    n == null ? null : n.codigo() + " - " + n.descricao(), c.getTipoContaId(),
                    tipos.get(c.getTipoContaId()), c.getContaSubstituidaId(),
                    c.getContaSubstituidaId() == null ? null : substituidas.get(c.getContaSubstituidaId()),
                    c.getInicio(), c.isAtiva(), c.getObservacao(), Versao.de(c));
        }).toList();
    }
}

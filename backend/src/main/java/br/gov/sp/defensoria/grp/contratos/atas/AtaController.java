package br.gov.sp.defensoria.grp.contratos.atas;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.contratos.atas.AtasService.DadosAta;
import br.gov.sp.defensoria.grp.contratos.atas.AtasService.DadosItem;
import br.gov.sp.defensoria.grp.contratos.atas.AtasService.DadosPedido;
import br.gov.sp.defensoria.grp.contratos.dominio.AlertaVencimento;
import br.gov.sp.defensoria.grp.contratos.dominio.FaixasVencimento;
import br.gov.sp.defensoria.grp.contratos.dominio.Anexo;
import br.gov.sp.defensoria.grp.contratos.dominio.Contrato;
import br.gov.sp.defensoria.grp.contratos.dominio.FormaContratacao;
import br.gov.sp.defensoria.grp.contratos.dominio.Fornecedor;
import br.gov.sp.defensoria.grp.contratos.dominio.ItemApoio;
import br.gov.sp.defensoria.grp.contratos.dominio.SituacaoContrato;
import br.gov.sp.defensoria.grp.contratos.dominio.UnidadePrazo;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Atas de Registro de Preço: pesquisa, cadastro, itens, consumo (pedidos), contratos e anexos. */
@RestController
@RequestMapping("/api/v1")
class AtaController {

    private final AtasService servico;

    AtaController(AtasService servico) {
        this.servico = servico;
    }

    record Ref(Long id, String descricao) {
        static Ref de(ItemApoio i) {
            return i == null ? null : new Ref(i.getId(), i.getDescricao());
        }
    }

    record UnidadeRef(Long id, String codigo, String nome) {
    }

    record FornecedorRef(Long id, String documento, String nome) {
        static FornecedorRef de(Fornecedor f) {
            return new FornecedorRef(f.getId(), f.getDocumento(), f.getNome());
        }
    }

    private static List<FornecedorRef> fornecedores(Set<Fornecedor> fs) {
        return fs.stream().map(FornecedorRef::de).sorted(Comparator.comparing(FornecedorRef::nome)).toList();
    }

    private static AlertaVencimento alerta(AtaRegistroPreco a, long dias, FaixasVencimento faixas) {
        return faixas.alerta(a.getSituacao() == SituacaoAta.EM_EXECUCAO, dias);
    }

    private static BigDecimal valorRegistrado(List<ItemAta> lista) {
        return lista == null ? BigDecimal.ZERO
                : lista.stream().map(ItemAta::valorTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    // ---------- Pesquisa ----------

    record AtaResumoDto(Long id, UnidadeRef unidadeGestora, String numeroFormatado, int numero, int ano,
                        String processoAdministrativo, List<FornecedorRef> fornecedores, TipoAta tipo,
                        SituacaoAta situacao, String objeto, Ref modalidade, int quantidadeItens,
                        BigDecimal valorRegistrado, BigDecimal valorPedido, LocalDate dataInicioVigencia,
                        LocalDate dataFinal, long diasParaVencimento, AlertaVencimento alerta,
                        Instant alteradoEm, String alteradoPor) {
    }

    @GetMapping("/atas")
    @Transactional(readOnly = true)
    List<AtaResumoDto> pesquisar(@RequestParam(required = false) Long unidadeGestoraId,
                                 @RequestParam(required = false) String fornecedor,
                                 @RequestParam(required = false) Integer numero,
                                 @RequestParam(required = false) Integer ano,
                                 @RequestParam(required = false) String processo,
                                 @RequestParam(required = false) TipoAta tipo,
                                 @RequestParam(required = false) List<SituacaoAta> situacao,
                                 @RequestParam(required = false) Long modalidadeId,
                                 @RequestParam(required = false) Integer vencendoEmDias,
                                 @RequestParam(required = false) Boolean vencidos,
                                 @RequestParam(required = false) Boolean vigentes) {
        LocalDate hoje = servico.hoje();
        List<AtaRegistroPreco> lista = servico.pesquisar(new AtaFiltros(unidadeGestoraId, fornecedor, numero, ano,
                processo, tipo, situacao, modalidadeId, vencendoEmDias, vencidos, vigentes));
        List<Long> ids = lista.stream().map(AtaRegistroPreco::getId).toList();
        Map<Long, List<ItemAta>> itens = servico.itensPorAta(ids);
        Map<Long, BigDecimal> pedido = servico.valorPedido(ids);
        FaixasVencimento faixas = servico.faixasVencimento();
        return lista.stream().map(a -> {
            long dias = a.diasParaVencimento(hoje);
            var ug = a.getUnidadeGestora();
            List<ItemAta> doa = itens.getOrDefault(a.getId(), List.of());
            return new AtaResumoDto(a.getId(), new UnidadeRef(ug.getId(), ug.getCodigo(), ug.getNome()),
                    a.numeroFormatado(), a.getNumero(), a.getAno(), a.getProcessoAdministrativo(),
                    fornecedores(a.getFornecedores()), a.getTipo(), a.getSituacao(), a.getObjeto(),
                    Ref.de(a.getModalidade()), doa.size(), valorRegistrado(doa),
                    pedido.getOrDefault(a.getId(), BigDecimal.ZERO).setScale(2, java.math.RoundingMode.HALF_UP),
                    a.getDataInicioVigencia(), a.getDataFinal(), dias, alerta(a, dias, faixas),
                    a.getAlteradoEm() != null ? a.getAlteradoEm() : a.getCriadoEm(),
                    a.getAlteradoPor() != null ? a.getAlteradoPor() : a.getCriadoPor());
        }).toList();
    }

    /** Resumo para a tela inicial: ARPs em execução por faixa de vencimento. */
    record VencimentosDto(Map<AlertaVencimento, Long> porFaixa) {
    }

    @GetMapping("/atas/vencimentos")
    @Transactional(readOnly = true)
    VencimentosDto vencimentos() {
        LocalDate hoje = servico.hoje();
        List<AtaRegistroPreco> lista = servico.pesquisar(new AtaFiltros(null, null, null, null, null, null,
                List.of(SituacaoAta.EM_EXECUCAO), null, null, null, null));
        FaixasVencimento faixas = servico.faixasVencimento();
        Map<AlertaVencimento, Long> porFaixa = new EnumMap<>(AlertaVencimento.class);
        for (AlertaVencimento f : AlertaVencimento.values()) {
            porFaixa.put(f, 0L);
        }
        lista.forEach(a -> {
            AlertaVencimento f = alerta(a, a.diasParaVencimento(hoje), faixas);
            if (f != null) {
                porFaixa.merge(f, 1L, Long::sum);
            }
        });
        return new VencimentosDto(porFaixa);
    }

    // ---------- Cadastro ----------

    record AtaDto(Long id, UnidadeRef unidadeGestora, String numeroFormatado, int numero, int ano,
                  String processoAdministrativo, TipoAta tipo, SituacaoAta situacao, String estruturaGestora,
                  String objeto, String justificativa, Ref fundamentacao, FormaContratacao formaContratacao,
                  Ref modalidade, String numeroLicitacao, Ref dispositivoLegal, LocalDate dataAssinatura,
                  LocalDate dataPublicacao, LocalDate dataInicioVigencia, int prazoVigencia,
                  UnidadePrazo unidadePrazo, LocalDate dataFinal, long diasParaVencimento, AlertaVencimento alerta,
                  boolean vigenteHoje, List<FornecedorRef> fornecedores, BigDecimal valorRegistrado,
                  BigDecimal valorPedido, Instant criadoEm, String criadoPor, Instant alteradoEm, String alteradoPor, Versao versao) {
    }

    private AtaDto dto(AtaRegistroPreco a) {
        LocalDate hoje = servico.hoje();
        long dias = a.diasParaVencimento(hoje);
        var ug = a.getUnidadeGestora();
        return new AtaDto(a.getId(), new UnidadeRef(ug.getId(), ug.getCodigo(), ug.getNome()), a.numeroFormatado(),
                a.getNumero(), a.getAno(), a.getProcessoAdministrativo(), a.getTipo(), a.getSituacao(),
                a.getEstruturaGestora(), a.getObjeto(), a.getJustificativa(), Ref.de(a.getFundamentacao()),
                a.getFormaContratacao(), Ref.de(a.getModalidade()), a.getNumeroLicitacao(),
                Ref.de(a.getDispositivoLegal()), a.getDataAssinatura(), a.getDataPublicacao(),
                a.getDataInicioVigencia(), a.getPrazoVigencia(), a.getUnidadePrazo(), a.getDataFinal(), dias,
                alerta(a, dias, servico.faixasVencimento()), a.vigente(hoje), fornecedores(a.getFornecedores()),
                a.getId() == null ? BigDecimal.ZERO : valorRegistrado(servico.itensPorAta(List.of(a.getId())).get(a.getId())),
                a.getId() == null ? BigDecimal.ZERO : servico.valorPedido(List.of(a.getId()))
                        .getOrDefault(a.getId(), BigDecimal.ZERO).setScale(2, java.math.RoundingMode.HALF_UP),
                a.getCriadoEm(), a.getCriadoPor(), a.getAlteradoEm(), a.getAlteradoPor(), Versao.de(a));
    }

    record AtaRequest(
            @NotNull(message = "Informe a Unidade Gestora") Long unidadeGestoraId,
            @NotNull(message = "Informe o número") @Min(value = 1, message = "Número inválido") Integer numero,
            @NotNull(message = "Informe o ano") @Min(value = 1990, message = "Ano inválido")
            @Max(value = 2100, message = "Ano inválido") Integer ano,
            @NotBlank(message = "Informe o processo administrativo")
            @Size(max = 30, message = "No máximo 30 caracteres") String processoAdministrativo,
            @NotNull(message = "Informe o tipo da ARP") TipoAta tipo,
            @NotNull(message = "Informe o status") SituacaoAta situacao,
            @Size(max = 200, message = "No máximo 200 caracteres") String estruturaGestora,
            @NotBlank(message = "Informe o objeto") @Size(max = 2000, message = "No máximo 2000 caracteres") String objeto,
            @Size(max = 2000, message = "No máximo 2000 caracteres") String justificativa,
            Long fundamentacaoId,
            @NotNull(message = "Informe a forma de contratação") FormaContratacao formaContratacao,
            Long modalidadeId,
            @Size(max = 30, message = "No máximo 30 caracteres") String numeroLicitacao,
            Long dispositivoLegalId,
            LocalDate dataAssinatura,
            LocalDate dataPublicacao,
            @NotNull(message = "Informe o início da vigência") LocalDate dataInicioVigencia,
            @NotNull(message = "Informe o prazo de vigência") @Min(value = 1, message = "Prazo inválido")
            @Max(value = 36500, message = "Prazo inválido") Integer prazoVigencia,
            @NotNull(message = "Informe se o prazo é em dias ou meses") UnidadePrazo unidadePrazo,
            @NotEmpty(message = "Informe ao menos um fornecedor") List<Long> fornecedorIds) {

        DadosAta dados() {
            return new DadosAta(unidadeGestoraId, numero, ano, processoAdministrativo, tipo, situacao, estruturaGestora,
                    objeto, justificativa, fundamentacaoId, formaContratacao, modalidadeId, numeroLicitacao,
                    dispositivoLegalId, dataAssinatura, dataPublicacao, dataInicioVigencia, prazoVigencia,
                    unidadePrazo, fornecedorIds);
        }
    }

    @GetMapping("/atas/{id}")
    @Transactional(readOnly = true)
    AtaDto consultar(@PathVariable Long id) {
        return dto(servico.ata(id));
    }

    @PostMapping("/atas")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    AtaDto incluir(@Valid @RequestBody AtaRequest r) {
        return dto(servico.incluir(r.dados()));
    }

    @PutMapping("/atas/{id}")
    @Transactional
    AtaDto alterar(@PathVariable Long id, @Valid @RequestBody AtaRequest r) {
        return dto(servico.alterar(id, r.dados()));
    }

    @DeleteMapping("/atas/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluir(@PathVariable Long id) {
        servico.excluir(id);
    }

    // ---------- Itens ----------

    record ItemDto(Long id, FornecedorRef fornecedor, String codigoSiafisico, String descricao, String especificacao,
                   Ref unidadeFornecimento, String marca, BigDecimal quantidade, BigDecimal valorUnitario,
                   BigDecimal valorTotal, BigDecimal quantidadePedida, BigDecimal saldo, Instant alteradoEm,
                   String alteradoPor, Versao versao) {
    }

    private static ItemDto itemDto(ItemAta i, Map<Long, BigDecimal> consumido) {
        BigDecimal pedida = consumido.getOrDefault(i.getId(), BigDecimal.ZERO);
        return new ItemDto(i.getId(), FornecedorRef.de(i.getFornecedor()), i.getCodigoSiafisico(), i.getDescricao(),
                i.getEspecificacao(), Ref.de(i.getUnidadeFornecimento()), i.getMarca(), i.getQuantidade(),
                i.getValorUnitario(), i.valorTotal(), pedida, i.getQuantidade().subtract(pedida),
                i.getAlteradoEm() != null ? i.getAlteradoEm() : i.getCriadoEm(),
                i.getAlteradoPor() != null ? i.getAlteradoPor() : i.getCriadoPor(), Versao.de(i));
    }

    record ItemRequest(
            @NotNull(message = "Informe o fornecedor") Long fornecedorId,
            @NotBlank(message = "Informe o código Siafisico") @Size(max = 20, message = "No máximo 20 caracteres")
            String codigoSiafisico,
            @NotBlank(message = "Informe a descrição") @Size(max = 300, message = "No máximo 300 caracteres") String descricao,
            @NotBlank(message = "Informe a especificação") @Size(max = 4000, message = "No máximo 4000 caracteres")
            String especificacao,
            @NotNull(message = "Informe a unidade de fornecimento") Long unidadeFornecimentoId,
            @Size(max = 200, message = "No máximo 200 caracteres") String marca,
            @NotNull(message = "Informe a quantidade") @DecimalMin(value = "0.001", message = "A quantidade precisa ser maior que zero")
            @Digits(integer = 12, fraction = 3, message = "Quantidade com no máximo 3 casas decimais") BigDecimal quantidade,
            @NotNull(message = "Informe o valor unitário") @DecimalMin(value = "0.0001", message = "O valor precisa ser maior que zero")
            @Digits(integer = 11, fraction = 4, message = "Valor com no máximo 4 casas decimais") BigDecimal valorUnitario) {

        DadosItem dados() {
            return new DadosItem(fornecedorId, codigoSiafisico, descricao, especificacao, unidadeFornecimentoId, marca,
                    quantidade, valorUnitario);
        }
    }

    @GetMapping("/atas/{id}/itens")
    @Transactional(readOnly = true)
    List<ItemDto> itens(@PathVariable Long id) {
        List<ItemAta> lista = servico.itens(id);
        Map<Long, BigDecimal> consumido = servico.consumido(lista);
        return lista.stream().map(i -> itemDto(i, consumido)).toList();
    }

    @PostMapping("/atas/{id}/itens")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    ItemDto incluirItem(@PathVariable Long id, @Valid @RequestBody ItemRequest r) {
        return itemDto(servico.incluirItem(id, r.dados()), Map.of());
    }

    @PutMapping("/itens-ata/{id}")
    @Transactional
    ItemDto alterarItem(@PathVariable Long id, @Valid @RequestBody ItemRequest r) {
        ItemAta i = servico.alterarItem(id, r.dados());
        return itemDto(i, servico.consumido(List.of(i)));
    }

    @DeleteMapping("/itens-ata/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirItem(@PathVariable Long id) {
        servico.excluirItem(id);
    }

    // ---------- Pedidos (consumo) ----------

    record LinhaPedidoDto(Long itemId, String codigoSiafisico, String descricao, String marca, String unidade,
                          BigDecimal quantidade, BigDecimal valorUnitario, BigDecimal valorTotal) {
    }

    record PedidoDto(Long id, LocalDate dataPedido, String notaEmpenho, String observacao, FornecedorRef fornecedor,
                     List<LinhaPedidoDto> itens, BigDecimal valorTotal, Instant criadoEm, String criadoPor) {
        static PedidoDto de(PedidoAta p) {
            return new PedidoDto(p.getId(), p.getDataPedido(), p.getNotaEmpenho(), p.getObservacao(),
                    FornecedorRef.de(p.getFornecedor()),
                    p.getItens().stream().map(l -> new LinhaPedidoDto(l.getItem().getId(),
                            l.getItem().getCodigoSiafisico(), l.getItem().getDescricao(), l.getItem().getMarca(),
                            l.getItem().getUnidadeFornecimento().getDescricao(), l.getQuantidade(),
                            l.getValorUnitario(), l.valorTotal())).toList(),
                    p.valorTotal(), p.getCriadoEm(), p.getCriadoPor());
        }
    }

    record QuantidadeItem(@NotNull(message = "Informe o item") Long itemId,
                          @NotNull(message = "Informe a quantidade")
                          @DecimalMin(value = "0.001", message = "A quantidade precisa ser maior que zero")
                          @Digits(integer = 12, fraction = 3, message = "Quantidade com no máximo 3 casas decimais")
                          BigDecimal quantidade) {
    }

    record PedidoRequest(
            @NotNull(message = "Informe a data do pedido") LocalDate dataPedido,
            @Size(max = 30, message = "No máximo 30 caracteres") String notaEmpenho,
            @Size(max = 2000, message = "No máximo 2000 caracteres") String observacao,
            @NotEmpty(message = "Escolha ao menos um item") List<@Valid QuantidadeItem> itens) {
    }

    @GetMapping("/atas/{id}/pedidos")
    @Transactional(readOnly = true)
    List<PedidoDto> pedidos(@PathVariable Long id) {
        return servico.pedidos(id).stream().map(PedidoDto::de).toList();
    }

    @PostMapping("/atas/{id}/pedidos")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    PedidoDto incluirPedido(@PathVariable Long id, @Valid @RequestBody PedidoRequest r) {
        Map<Long, BigDecimal> qtd = new java.util.LinkedHashMap<>();
        for (QuantidadeItem q : r.itens()) {
            if (qtd.put(q.itemId(), q.quantidade()) != null) {
                throw new RegraNegocioException("O mesmo item aparece duas vezes no pedido.");
            }
        }
        return PedidoDto.de(servico.incluirPedido(id, new DadosPedido(r.dataPedido(), r.notaEmpenho(), r.observacao(), qtd)));
    }

    @DeleteMapping("/pedidos-ata/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirPedido(@PathVariable Long id) {
        servico.excluirPedido(id);
    }

    // ---------- Contratos da ARP ----------

    record ContratoDaAtaDto(Long id, String numeroFormatado, String processoAdministrativo, SituacaoContrato situacao,
                            List<FornecedorRef> fornecedores, BigDecimal valorAtual, LocalDate dataInicioVigencia,
                            LocalDate dataFinalAtual) {
        static ContratoDaAtaDto de(Contrato c) {
            return new ContratoDaAtaDto(c.getId(), c.numeroFormatado(), c.getProcessoAdministrativo(), c.getSituacao(),
                    AtaController.fornecedores(c.getFornecedores()), c.getValorAtual(), c.getDataInicioVigencia(),
                    c.getDataFinalAtual());
        }
    }

    private static List<ContratoDaAtaDto> contratosDto(AtaRegistroPreco a) {
        return a.getContratos().stream().sorted(Comparator.comparing(Contrato::getAno).thenComparing(Contrato::getNumero))
                .map(ContratoDaAtaDto::de).toList();
    }

    record VinculoRequest(@NotNull(message = "Informe o contrato") Long contratoId) {
    }

    @GetMapping("/atas/{id}/contratos")
    @Transactional(readOnly = true)
    List<ContratoDaAtaDto> contratos(@PathVariable Long id) {
        return contratosDto(servico.ata(id));
    }

    @PostMapping("/atas/{id}/contratos")
    @Transactional
    List<ContratoDaAtaDto> vincular(@PathVariable Long id, @Valid @RequestBody VinculoRequest r) {
        return contratosDto(servico.vincularContrato(id, r.contratoId()));
    }

    @DeleteMapping("/atas/{id}/contratos/{contratoId}")
    @Transactional
    List<ContratoDaAtaDto> desvincular(@PathVariable Long id, @PathVariable Long contratoId) {
        return contratosDto(servico.desvincularContrato(id, contratoId));
    }

    // ---------- Anexos ----------

    record AnexoDto(Long id, String titulo, Ref tipoAnexo, String nomeArquivo, String tipoConteudo, long tamanho,
                    boolean ativo, Instant criadoEm, String criadoPor, Instant desativadoEm, String desativadoPor) {
        static AnexoDto de(Anexo a) {
            return new AnexoDto(a.getId(), a.getTitulo(), Ref.de(a.getTipoAnexo()), a.getNomeArquivo(),
                    a.getTipoConteudo(), a.getTamanho(), a.isAtivo(), a.getCriadoEm(), a.getCriadoPor(),
                    a.getDesativadoEm(), a.getDesativadoPor());
        }
    }

    @GetMapping("/atas/{id}/anexos")
    @Transactional(readOnly = true)
    List<AnexoDto> anexos(@PathVariable Long id) {
        return servico.anexos(id).stream().map(AnexoDto::de).toList();
    }

    @PostMapping(path = "/atas/{id}/anexos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    AnexoDto incluirAnexo(@PathVariable Long id, @RequestParam String titulo, @RequestParam Long tipoAnexoId,
                          @RequestPart("arquivo") MultipartFile arquivo) throws IOException {
        if (titulo.isBlank()) {
            throw new RegraNegocioException("Informe o título do anexo.");
        }
        if (titulo.length() > 200) {
            throw new RegraNegocioException("O título tem no máximo 200 caracteres.");
        }
        return AnexoDto.de(servico.incluirAnexo(id, titulo, tipoAnexoId, arquivo.getOriginalFilename(), arquivo.getBytes()));
    }
}

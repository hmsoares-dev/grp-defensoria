package br.gov.sp.defensoria.grp.contratos.atas;

import br.gov.sp.defensoria.grp.comum.ArquivoRecebido;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.TravaDeSaldo;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.UnidadeGestoraRepository;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.contratos.aplicacao.ContratosService;
import br.gov.sp.defensoria.grp.contratos.dominio.Anexo;
import br.gov.sp.defensoria.grp.contratos.dominio.Contrato;
import br.gov.sp.defensoria.grp.contratos.dominio.FaixasVencimento;
import br.gov.sp.defensoria.grp.contratos.dominio.FormaContratacao;
import br.gov.sp.defensoria.grp.contratos.dominio.Fornecedor;
import br.gov.sp.defensoria.grp.contratos.dominio.ItemApoio;
import br.gov.sp.defensoria.grp.contratos.dominio.UnidadePrazo;
import br.gov.sp.defensoria.grp.contratos.infra.AnexoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.ContratoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.FornecedorRepository;
import br.gov.sp.defensoria.grp.contratos.infra.ItemApoioRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Atas de Registro de Preço: cadastro, itens, pedidos (consumo), contratos vinculados e anexos. */
@Service
@Transactional
class AtasService {

    private static final String TABELA = "contratos.ata_registro_preco";

    private final AtaRepository atas;
    private final ItemAtaRepository itens;
    private final PedidoAtaRepository pedidos;
    private final FornecedorRepository fornecedores;
    private final ItemApoioRepository apoio;
    private final ContratoRepository contratos;
    private final AnexoRepository anexos;
    private final UnidadeGestoraRepository unidades;
    private final TravaDeSaldo trava;
    private final RegrasDoSistema regras;
    private final Clock relogio;

    AtasService(AtaRepository atas, ItemAtaRepository itens, PedidoAtaRepository pedidos,
                FornecedorRepository fornecedores, ItemApoioRepository apoio, ContratoRepository contratos,
                AnexoRepository anexos, UnidadeGestoraRepository unidades, TravaDeSaldo trava,
                RegrasDoSistema regras, Optional<Clock> relogio) {
        this.regras = regras;
        this.atas = atas;
        this.itens = itens;
        this.pedidos = pedidos;
        this.fornecedores = fornecedores;
        this.apoio = apoio;
        this.contratos = contratos;
        this.anexos = anexos;
        this.unidades = unidades;
        this.trava = trava;
        this.relogio = relogio.orElse(Clock.systemDefaultZone());
    }

    LocalDate hoje() {
        return LocalDate.now(relogio);
    }

    /** Faixas do aviso de vencimento que valem hoje. */
    @Transactional(readOnly = true)
    FaixasVencimento faixasVencimento() {
        return FaixasVencimento.deAtas(r -> regras.inteiro(r, hoje()));
    }

    // ---------- ARP ----------

    record DadosAta(Long unidadeGestoraId, int numero, int ano, String processoAdministrativo, TipoAta tipo,
                    SituacaoAta situacao, String estruturaGestora, String objeto, String justificativa,
                    Long fundamentacaoId, FormaContratacao formaContratacao, Long modalidadeId,
                    String numeroLicitacao, Long dispositivoLegalId, LocalDate dataAssinatura,
                    LocalDate dataPublicacao, LocalDate dataInicioVigencia, int prazoVigencia,
                    UnidadePrazo unidadePrazo, List<Long> fornecedorIds) {
    }

    @Transactional(readOnly = true)
    List<AtaRegistroPreco> pesquisar(AtaFiltros filtros) {
        return atas.findAll(filtros.especificacao(hoje()), Sort.by("dataFinal").ascending().and(Sort.by("ano", "numero")));
    }

    @Transactional(readOnly = true)
    AtaRegistroPreco ata(Long id) {
        return atas.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Ata de Registro de Preço não encontrada."));
    }

    AtaRegistroPreco incluir(DadosAta d) {
        AtaRegistroPreco.Dados dados = resolver(d);
        exigirUgDeContratos(dados.unidadeGestora());
        if (atas.existsByUnidadeGestoraIdAndNumeroAndAno(d.unidadeGestoraId(), d.numero(), (short) d.ano())) {
            throw new RegraNegocioException("Já existe a ARP " + d.numero() + "/" + d.ano() + " nessa Unidade Gestora.");
        }
        return atas.save(new AtaRegistroPreco(dados));
    }

    AtaRegistroPreco alterar(Long id, DadosAta d) {
        trava.travar(TABELA, id);
        AtaRegistroPreco a = ata(id);
        AtaRegistroPreco.Dados dados = resolver(d);
        if (!a.getUnidadeGestora().getId().equals(d.unidadeGestoraId())) {
            exigirUgDeContratos(dados.unidadeGestora());
        }
        if (atas.existsByUnidadeGestoraIdAndNumeroAndAnoAndIdNot(d.unidadeGestoraId(), d.numero(), (short) d.ano(), id)) {
            throw new RegraNegocioException("Já existe a ARP " + d.numero() + "/" + d.ano() + " nessa Unidade Gestora.");
        }
        for (ItemAta item : itens.findAllByAtaIdOrderByIdAsc(id)) {
            if (dados.fornecedores().stream().noneMatch(f -> f.getId().equals(item.getFornecedor().getId()))) {
                throw new RegraNegocioException("O fornecedor " + item.getFornecedor().getNome()
                        + " tem itens nesta ARP e não pode ser retirado.");
            }
        }
        a.alterar(dados);
        return a;
    }

    /** ARP só pode ser excluída enquanto não tiver itens, pedidos, contratos nem anexos. */
    void excluir(Long id) {
        AtaRegistroPreco a = ata(id);
        if (!itens.findAllByAtaIdOrderByIdAsc(id).isEmpty() || !a.getContratos().isEmpty()
                || !anexos.findAllByAtaIdOrderByCriadoEmDesc(id).isEmpty()) {
            throw new RegraNegocioException("A ARP tem itens, contratos ou anexos e não pode ser excluída. "
                    + "Para tirá-la de uso, mude o status para Encerrada.");
        }
        atas.delete(a);
    }

    private static void exigirUgDeContratos(UnidadeGestora ug) {
        if (!ug.disponivelEm(UnidadeGestora.UsoModulo.CONTRATOS)) {
            throw new RegraNegocioException("A Unidade Gestora " + ug.getCodigo() + " não está liberada para Contratos.");
        }
    }

    private AtaRegistroPreco.Dados resolver(DadosAta d) {
        UnidadeGestora ug = unidades.findById(d.unidadeGestoraId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade Gestora não encontrada."));
        List<Fornecedor> fs = d.fornecedorIds() == null ? List.of() : fornecedores.findAllById(d.fornecedorIds());
        if (d.fornecedorIds() != null && fs.size() != d.fornecedorIds().stream().distinct().count()) {
            throw new RecursoNaoEncontradoException("Fornecedor não encontrado.");
        }
        return new AtaRegistroPreco.Dados(ug, d.numero(), d.ano(), d.processoAdministrativo(), d.tipo(), d.situacao(),
                d.estruturaGestora(), d.objeto(), d.justificativa(), itemOuNulo(d.fundamentacaoId()),
                d.formaContratacao(), itemOuNulo(d.modalidadeId()), d.numeroLicitacao(),
                itemOuNulo(d.dispositivoLegalId()), d.dataAssinatura(), d.dataPublicacao(), d.dataInicioVigencia(),
                d.prazoVigencia(), d.unidadePrazo(), fs);
    }

    private ItemApoio itemApoio(Long id) {
        return apoio.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Item não encontrado."));
    }

    private ItemApoio itemOuNulo(Long id) {
        return id == null ? null : itemApoio(id);
    }

    private Fornecedor fornecedor(Long id) {
        return fornecedores.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Fornecedor não encontrado."));
    }

    // ---------- Itens ----------

    record DadosItem(Long fornecedorId, String codigoSiafisico, String descricao, String especificacao,
                     Long unidadeFornecimentoId, String marca, BigDecimal quantidade, BigDecimal valorUnitario) {
    }

    @Transactional(readOnly = true)
    List<ItemAta> itens(Long ataId) {
        ata(ataId);
        return itens.findAllByAtaIdOrderByIdAsc(ataId);
    }

    @Transactional(readOnly = true)
    Map<Long, List<ItemAta>> itensPorAta(Collection<Long> ataIds) {
        Map<Long, List<ItemAta>> m = new HashMap<>();
        if (!ataIds.isEmpty()) {
            for (ItemAta i : itens.findAllByAtaIdIn(ataIds)) {
                m.computeIfAbsent(i.getAta().getId(), k -> new ArrayList<>()).add(i);
            }
        }
        return m;
    }

    /** Quantidade já pedida de cada item (o saldo é a quantidade registrada menos isso). */
    @Transactional(readOnly = true)
    Map<Long, BigDecimal> consumido(Collection<ItemAta> lista) {
        if (lista.isEmpty()) {
            return Map.of();
        }
        return PedidoAtaRepository.mapa(pedidos.consumidoPorItem(lista.stream().map(ItemAta::getId).toList()));
    }

    @Transactional(readOnly = true)
    Map<Long, BigDecimal> valorPedido(Collection<Long> ataIds) {
        return ataIds.isEmpty() ? Map.of() : PedidoAtaRepository.mapa(pedidos.valorPedidoPorAta(ataIds));
    }

    ItemAta incluirItem(Long ataId, DadosItem d) {
        trava.travar(TABELA, ataId);
        AtaRegistroPreco a = ata(ataId);
        return itens.save(new ItemAta(a, dadosItem(d)));
    }

    ItemAta alterarItem(Long id, DadosItem d) {
        travarAtaDoItem(id);
        ItemAta item = item(id);
        ItemAta.Dados dados = dadosItem(d);
        BigDecimal jaPedido = consumido(List.of(item)).getOrDefault(id, BigDecimal.ZERO);
        if (jaPedido.signum() > 0) {
            if (!item.getFornecedor().getId().equals(dados.fornecedor().getId())) {
                throw new RegraNegocioException("O item já tem pedidos: o fornecedor não pode ser trocado.");
            }
            if (dados.quantidade().compareTo(jaPedido) < 0) {
                throw new RegraNegocioException("A quantidade não pode ficar menor que a já pedida ("
                        + jaPedido.stripTrailingZeros().toPlainString() + ").");
            }
        }
        item.alterar(dados);
        return item;
    }

    void excluirItem(Long id) {
        travarAtaDoItem(id);
        ItemAta item = item(id);
        if (pedidos.existsPedidoDoItem(id)) {
            throw new RegraNegocioException("O item já tem pedidos e não pode ser excluído.");
        }
        itens.delete(item);
    }

    /** Pedidos e mudanças nos itens da mesma ARP entram em fila, para o saldo de cada item valer. */
    private void travarAtaDoItem(Long itemId) {
        trava.travar(TABELA, itens.ataDoItem(itemId).orElse(null));
    }

    private ItemAta item(Long id) {
        return itens.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Item não encontrado."));
    }

    private ItemAta.Dados dadosItem(DadosItem d) {
        return new ItemAta.Dados(fornecedor(d.fornecedorId()), d.codigoSiafisico(), d.descricao(), d.especificacao(),
                itemApoio(d.unidadeFornecimentoId()), d.marca(), d.quantidade(), d.valorUnitario());
    }

    // ---------- Pedidos (consumo) ----------

    record DadosPedido(LocalDate dataPedido, String notaEmpenho, String observacao, Map<Long, BigDecimal> quantidades) {
    }

    @Transactional(readOnly = true)
    List<PedidoAta> pedidos(Long ataId) {
        ata(ataId);
        return pedidos.findAllByAtaIdOrderByDataPedidoDescIdDesc(ataId);
    }

    /**
     * Pedido de uma ARP em execução, dentro da vigência, com itens de um só fornecedor e sem passar do saldo.
     */
    PedidoAta incluirPedido(Long ataId, DadosPedido d) {
        trava.travar(TABELA, ataId);
        AtaRegistroPreco a = ata(ataId);
        if (a.getSituacao() != SituacaoAta.EM_EXECUCAO) {
            throw new RegraNegocioException("A ARP está encerrada e não recebe pedidos.");
        }
        if (d.dataPedido().isBefore(a.getDataInicioVigencia()) || d.dataPedido().isAfter(a.getDataFinal())) {
            throw new RegraNegocioException("A data do pedido precisa estar dentro da vigência da ARP.");
        }
        Map<Long, BigDecimal> qtd = new LinkedHashMap<>();
        d.quantidades().forEach((id, q) -> {
            if (q != null && q.signum() > 0) {
                qtd.put(id, q);
            }
        });
        if (qtd.isEmpty()) {
            throw new RegraNegocioException("Informe a quantidade de ao menos um item.");
        }
        List<ItemAta> escolhidos = itens.findAllById(qtd.keySet());
        if (escolhidos.size() != qtd.size() || escolhidos.stream().anyMatch(i -> !i.getAta().getId().equals(ataId))) {
            throw new RecursoNaoEncontradoException("Item não encontrado nesta ARP.");
        }
        Fornecedor f = escolhidos.get(0).getFornecedor();
        if (escolhidos.stream().anyMatch(i -> !i.getFornecedor().getId().equals(f.getId()))) {
            throw new RegraNegocioException("Um pedido só pode ter itens de um mesmo fornecedor.");
        }
        Map<Long, BigDecimal> jaPedido = consumido(escolhidos);
        List<PedidoAta.Linha> linhas = new ArrayList<>();
        for (ItemAta i : escolhidos) {
            BigDecimal saldo = i.getQuantidade().subtract(jaPedido.getOrDefault(i.getId(), BigDecimal.ZERO));
            if (qtd.get(i.getId()).compareTo(saldo) > 0) {
                throw new RegraNegocioException("A quantidade pedida de “" + i.getDescricao() + "” passa do saldo ("
                        + saldo.stripTrailingZeros().toPlainString() + ").");
            }
            linhas.add(new PedidoAta.Linha(i, qtd.get(i.getId())));
        }
        return pedidos.save(new PedidoAta(a, f, d.dataPedido(), d.notaEmpenho(), d.observacao(), linhas));
    }

    void excluirPedido(Long id) {
        pedidos.delete(pedidos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Pedido não encontrado.")));
    }

    // ---------- Contratos da ARP ----------

    AtaRegistroPreco vincularContrato(Long ataId, Long contratoId) {
        AtaRegistroPreco a = ata(ataId);
        Contrato c = contratos.findById(contratoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Contrato não encontrado."));
        atas.findByContrato(contratoId).ifPresent(outra -> {
            if (!outra.getId().equals(ataId)) {
                throw new RegraNegocioException("O contrato " + c.numeroFormatado() + " já está vinculado à ARP "
                        + outra.numeroFormatado() + ".");
            }
        });
        if (c.getFornecedores().stream().noneMatch(a::temFornecedor)) {
            throw new RegraNegocioException("O contrato precisa ter ao menos um dos fornecedores da ARP.");
        }
        a.getContratos().add(c);
        return a;
    }

    AtaRegistroPreco desvincularContrato(Long ataId, Long contratoId) {
        AtaRegistroPreco a = ata(ataId);
        a.getContratos().removeIf(c -> c.getId().equals(contratoId));
        return a;
    }

    // ---------- Anexos ----------

    @Transactional(readOnly = true)
    List<Anexo> anexos(Long ataId) {
        ata(ataId);
        return anexos.findAllByAtaIdOrderByCriadoEmDesc(ataId);
    }

    Anexo incluirAnexo(Long ataId, String titulo, Long tipoAnexoId, String nomeArquivo, byte[] conteudo) {
        ata(ataId);
        if (conteudo != null && conteudo.length > ContratosService.TAMANHO_MAXIMO_ANEXO) {
            throw new RegraNegocioException("O arquivo passa de 20 MB.");
        }
        ArquivoRecebido a = ArquivoRecebido.conferir(nomeArquivo, conteudo);
        return anexos.save(Anexo.daAta(ataId, titulo, itemApoio(tipoAnexoId), a.nome(), a.tipoConteudo(), a.conteudo()));
    }
}

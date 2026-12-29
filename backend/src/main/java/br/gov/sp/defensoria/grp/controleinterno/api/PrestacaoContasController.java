package br.gov.sp.defensoria.grp.controleinterno.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.controleinterno.aplicacao.PrestacaoContasService;
import br.gov.sp.defensoria.grp.controleinterno.aplicacao.SituacaoPrazo;
import br.gov.sp.defensoria.grp.controleinterno.dominio.ItemPrestacao;
import br.gov.sp.defensoria.grp.controleinterno.dominio.PrestacaoContas;
import br.gov.sp.defensoria.grp.controleinterno.infra.ArquivoTceRepository;
import br.gov.sp.defensoria.grp.controleinterno.infra.PrestacaoContasRepository;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Prestação de contas anual ao TCE-SP. */
@RestController
@RequestMapping("/api/v1/controle-interno/prestacoes")
@Transactional
class PrestacaoContasController {

    /** @param resolvidos documentos prontos ou que não se aplicam */
    record PrestacaoDto(Long id, int exercicio, Long unidadeGestoraId, String unidadeGestora, LocalDate prazo,
                        SituacaoPrazo situacaoPrazo, Long processoId, String processoNumero, String responsavel,
                        String observacao, LocalDate enviadaEm, String protocolo, String motivoReabertura, int documentos,
                        long resolvidos) {
    }

    record ItemDto(Long id, String nome, boolean daLista, ItemPrestacao.Situacao situacao, String responsavel, LocalDate prazo,
                   SituacaoPrazo situacaoPrazo, String observacao, List<ArquivoTceRepository.Resumo> arquivos, Versao versao) {
    }

    record DetalheDto(PrestacaoDto prestacao, List<ItemDto> itens, Versao versao) {
    }

    record Inicio(Integer exercicio, Long unidadeGestoraId) {
    }

    record DadosPrestacao(LocalDate prazo, Long processoId, String responsavel, String observacao) {
    }

    record Envio(LocalDate data, String protocolo) {
    }

    record Motivo(String motivo) {
    }

    record NovoItem(String nome) {
    }

    private final PrestacaoContasService servico;
    private final PrestacaoContasRepository prestacoes;
    private final ArquivoTceRepository arquivos;
    private final RegrasDoSistema regras;

    PrestacaoContasController(PrestacaoContasService servico, PrestacaoContasRepository prestacoes, ArquivoTceRepository arquivos,
                              RegrasDoSistema regras) {
        this.servico = servico;
        this.prestacoes = prestacoes;
        this.arquivos = arquivos;
        this.regras = regras;
    }

    private static PrestacaoDto dto(PrestacaoContas p, int aviso, LocalDate hoje) {
        return new PrestacaoDto(p.getId(), p.getExercicio(), p.getUnidadeGestora().getId(),
                p.getUnidadeGestora().getCodigo() + " - " + p.getUnidadeGestora().getNome(), p.getPrazo(),
                SituacaoPrazo.de(p.getPrazo(), p.getEnviadaEm() == null, aviso, hoje),
                p.getProcesso() == null ? null : p.getProcesso().getId(), p.getProcesso() == null ? null : p.getProcesso().getNumero(),
                p.getResponsavel(), p.getObservacao(), p.getEnviadaEm(), p.getProtocolo(), p.getMotivoReabertura(),
                p.getItens().size(), p.getItens().stream().filter(i -> i.getSituacao().resolvido()).count());
    }

    private DetalheDto detalhe(PrestacaoContas p) {
        LocalDate hoje = LocalDate.now();
        // cada documento usa o mesmo aviso dos apontamentos; a entrega ao Tribunal tem aviso próprio, mais longo
        int avisoItem = regras.inteiro(RegraSistema.TCE_AVISO_PRAZO, hoje);
        List<ArquivoTceRepository.Resumo> todos = arquivos.daPrestacao(p.getId());
        return new DetalheDto(dto(p, regras.inteiro(RegraSistema.TCE_PRESTACAO_AVISO, hoje), hoje),
                p.getItens().stream().map(i -> new ItemDto(i.getId(), i.getNome(), i.getCodigo() != null, i.getSituacao(),
                        i.getResponsavel(), i.getPrazo(),
                        SituacaoPrazo.de(i.getPrazo(), p.getEnviadaEm() == null && !i.getSituacao().resolvido(), avisoItem, hoje),
                        i.getObservacao(), todos.stream().filter(a -> i.getId().equals(a.itemId())).toList(), Versao.de(i))).toList(),
                Versao.de(p));
    }

    @GetMapping
    @Transactional(readOnly = true)
    List<PrestacaoDto> listar() {
        LocalDate hoje = LocalDate.now();
        int aviso = regras.inteiro(RegraSistema.TCE_PRESTACAO_AVISO, hoje);
        return prestacoes.todas().stream().map(p -> dto(p, aviso, hoje)).toList();
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    DetalheDto obter(@PathVariable Long id) {
        return detalhe(servico.prestacao(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    DetalheDto iniciar(@RequestBody Inicio i) {
        return detalhe(servico.iniciar(i.exercicio(), i.unidadeGestoraId()));
    }

    @PutMapping("/{id}")
    DetalheDto alterar(@PathVariable Long id, @RequestBody DadosPrestacao d) {
        return detalhe(servico.alterar(id, d.processoId(), new PrestacaoContas.Dados(d.prazo(), d.responsavel(), d.observacao())));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(@PathVariable Long id) {
        servico.excluir(id);
    }

    @PutMapping("/{id}/envio")
    DetalheDto enviar(@PathVariable Long id, @RequestBody Envio e) {
        return detalhe(servico.enviar(id, e.data(), e.protocolo()));
    }

    @PutMapping("/{id}/reabertura")
    DetalheDto reabrir(@PathVariable Long id, @RequestBody Motivo m) {
        return detalhe(servico.reabrir(id, m.motivo()));
    }

    @PostMapping("/{id}/itens")
    @ResponseStatus(HttpStatus.CREATED)
    DetalheDto incluirItem(@PathVariable Long id, @RequestBody NovoItem i) {
        return detalhe(servico.incluirItem(id, i.nome()));
    }

    @PutMapping("/{id}/itens/{itemId}")
    DetalheDto alterarItem(@PathVariable Long id, @PathVariable Long itemId, @RequestBody ItemPrestacao.Dados d) {
        return detalhe(servico.alterarItem(id, itemId, d));
    }

    @DeleteMapping("/{id}/itens/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirItem(@PathVariable Long id, @PathVariable Long itemId) {
        servico.excluirItem(id, itemId);
    }
}

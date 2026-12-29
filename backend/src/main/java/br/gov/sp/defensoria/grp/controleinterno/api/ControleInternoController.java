package br.gov.sp.defensoria.grp.controleinterno.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.comum.api.ArquivoGuardado;
import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.controleinterno.aplicacao.ControleInternoService;
import br.gov.sp.defensoria.grp.controleinterno.aplicacao.SituacaoPrazo;
import br.gov.sp.defensoria.grp.controleinterno.dominio.ArquivoTce;
import br.gov.sp.defensoria.grp.controleinterno.dominio.EspecieRegistro;
import br.gov.sp.defensoria.grp.controleinterno.dominio.HistoricoRegistro;
import br.gov.sp.defensoria.grp.controleinterno.dominio.ProcessoTce;
import br.gov.sp.defensoria.grp.controleinterno.dominio.Providencia;
import br.gov.sp.defensoria.grp.controleinterno.dominio.RegistroTce;
import br.gov.sp.defensoria.grp.controleinterno.dominio.SituacaoRegistro;
import br.gov.sp.defensoria.grp.controleinterno.infra.ArquivoTceRepository;
import br.gov.sp.defensoria.grp.controleinterno.infra.ProcessoTceRepository;
import br.gov.sp.defensoria.grp.controleinterno.infra.RegistroTceRepository;
import br.gov.sp.defensoria.grp.unidades.UnidadesDaDefensoria;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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

/** Processos do TCE-SP, apontamentos, pedidos extraordinários e arquivos do Controle Interno. */
@RestController
@RequestMapping("/api/v1/controle-interno")
@Transactional
class ControleInternoController {

    /** @param emAberto apontamentos e pedidos ainda não encerrados */
    record ProcessoDto(Long id, String numero, String tipo, String tipoNome, Integer exercicio, String assunto, String relator,
                       String fiscalizacao, String resultado, String resultadoNome, LocalDate dataDecisao, String link,
                       String observacao, long registros, long emAberto) {
    }

    record ProcessoDetalheDto(ProcessoDto processo, List<RegistroDto> registros, List<ArquivoTceRepository.Resumo> arquivos,
                              Versao versao) {
    }

    record RegistroDto(Long id, EspecieRegistro especie, Long processoId, String processoNumero, Integer exercicio, String orgao,
                       String orgaoNome, String titulo, String descricao, String tipo, String tipoNome, String assunto,
                       String assuntoNome, String documento, String documentoNome, String numeroDocumento,
                       LocalDate dataDocumento, LocalDate dataCiencia, LocalDate prazo, SituacaoPrazo situacaoPrazo,
                       Long unidadeId, String unidadeNome, String responsavel, String processoInterno, Long anteriorId,
                       SituacaoRegistro situacao, int providencias, long providenciasConcluidas) {
    }

    record ProvidenciaDto(Long id, String descricao, String responsavel, LocalDate prazo, LocalDate concluidaEm,
                          SituacaoPrazo situacaoPrazo, Versao versao) {
    }

    record HistoricoDto(Long id, SituacaoRegistro situacao, LocalDate data, String observacao, String criadoPor, Instant criadoEm) {
        static HistoricoDto de(HistoricoRegistro h) {
            return new HistoricoDto(h.getId(), h.getSituacao(), h.getData(), h.getObservacao(), h.getCriadoPor(), h.getCriadoEm());
        }
    }

    /** @param repete o apontamento anterior; @param repetidoPor os que vieram depois e repetem este */
    record RegistroDetalheDto(RegistroDto registro, RegistroDto repete, List<RegistroDto> repetidoPor,
                              List<ProvidenciaDto> providencias, List<HistoricoDto> historico,
                              List<ArquivoTceRepository.Resumo> arquivos, Versao versao) {
    }

    record DadosRegistro(EspecieRegistro especie, Long processoId, String orgao, String titulo, String descricao, String tipo,
                         String assunto, String documento, String numeroDocumento, LocalDate dataDocumento,
                         LocalDate dataCiencia, LocalDate prazo, Long unidadeId, String responsavel,
                         String processoInterno, Long anteriorId) {
        RegistroTce.Dados dados() {
            return new RegistroTce.Dados(processoId, orgao, titulo, descricao, tipo, assunto, documento, numeroDocumento,
                    dataDocumento, dataCiencia, prazo, unidadeId, responsavel, processoInterno, anteriorId);
        }
    }

    record MudancaSituacao(SituacaoRegistro situacao, LocalDate data, String observacao) {
    }

    record PrazoSugerido(LocalDate prazo) {
    }

    private final ControleInternoService servico;
    private final ProcessoTceRepository processos;
    private final RegistroTceRepository registros;
    private final ArquivoTceRepository arquivos;
    private final UnidadesDaDefensoria unidades;
    private final ListasDoSistema listas;
    private final RegrasDoSistema regras;

    ControleInternoController(ControleInternoService servico, ProcessoTceRepository processos, RegistroTceRepository registros,
                              ArquivoTceRepository arquivos, UnidadesDaDefensoria unidades, ListasDoSistema listas,
                              RegrasDoSistema regras) {
        this.servico = servico;
        this.processos = processos;
        this.registros = registros;
        this.arquivos = arquivos;
        this.unidades = unidades;
        this.listas = listas;
        this.regras = regras;
    }

    /** Nomes das listas e a regra de aviso, lidos uma vez por resposta. */
    private final class Montagem {
        private final Map<ListaSistema, Map<String, String>> nomes = new EnumMap<>(ListaSistema.class);
        private final Map<Long, String> nomesUnidades = unidades.nomes();
        private final LocalDate hoje = LocalDate.now();
        private final int aviso = regras.inteiro(RegraSistema.TCE_AVISO_PRAZO, hoje);

        private String nome(ListaSistema lista, String codigo) {
            return codigo == null ? null : nomes.computeIfAbsent(lista, listas::nomes).getOrDefault(codigo, codigo);
        }

        private RegistroDto registro(RegistroTce r) {
            ProcessoTce p = r.getProcesso();
            return new RegistroDto(r.getId(), r.getEspecie(), p == null ? null : p.getId(), p == null ? null : p.getNumero(),
                    p == null ? null : p.getExercicio(), r.getOrgao(), nome(ListaSistema.TCE_ORGAO, r.getOrgao()), r.getTitulo(),
                    r.getDescricao(), r.getTipo(),
                    nome(r.apontamento() ? ListaSistema.TCE_TIPO_APONTAMENTO : ListaSistema.TCE_TIPO_PEDIDO, r.getTipo()),
                    r.getAssunto(), nome(ListaSistema.TCE_ASSUNTO, r.getAssunto()), r.getDocumento(),
                    nome(ListaSistema.TCE_ORIGEM, r.getDocumento()), r.getNumeroDocumento(), r.getDataDocumento(),
                    r.getDataCiencia(), r.getPrazo(), SituacaoPrazo.de(r.getPrazo(), r.getSituacao().prazoCorre(), aviso, hoje),
                    r.getUnidadeId(), nomesUnidades.get(r.getUnidadeId()), r.getResponsavel(), r.getProcessoInterno(),
                    r.getAnteriorId(), r.getSituacao(), r.getProvidencias().size(),
                    r.getProvidencias().stream().filter(x -> x.getConcluidaEm() != null).count());
        }

        private ProvidenciaDto providencia(Providencia p, boolean aberto) {
            return new ProvidenciaDto(p.getId(), p.getDescricao(), p.getResponsavel(), p.getPrazo(), p.getConcluidaEm(),
                    SituacaoPrazo.de(p.getPrazo(), aberto && p.getConcluidaEm() == null, aviso, hoje), Versao.de(p));
        }

        private ProcessoDto processo(ProcessoTce p, List<RegistroTce> dele) {
            return new ProcessoDto(p.getId(), p.getNumero(), p.getTipo(), nome(ListaSistema.TCE_TIPO_PROCESSO, p.getTipo()),
                    p.getExercicio(), p.getAssunto(), p.getRelator(), p.getFiscalizacao(), p.getResultado(),
                    nome(ListaSistema.TCE_RESULTADO, p.getResultado()), p.getDataDecisao(), p.getLink(), p.getObservacao(),
                    dele.size(), dele.stream().filter(r -> !r.getSituacao().encerra()).count());
        }
    }

    // ---------- Processos ----------

    @GetMapping("/processos")
    @Transactional(readOnly = true)
    List<ProcessoDto> listarProcessos() {
        Montagem m = new Montagem();
        Map<Long, List<RegistroTce>> porProcesso = registros.findAll().stream().filter(r -> r.getProcesso() != null)
                .collect(Collectors.groupingBy(r -> r.getProcesso().getId()));
        return processos.findAll().stream()
                .sorted(Comparator.comparing(ProcessoTce::getExercicio, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(ProcessoTce::getNumero))
                .map(p -> m.processo(p, porProcesso.getOrDefault(p.getId(), List.of()))).toList();
    }

    @GetMapping("/processos/{id}")
    @Transactional(readOnly = true)
    ProcessoDetalheDto obterProcesso(@PathVariable Long id) {
        return detalhe(servico.processo(id));
    }

    private ProcessoDetalheDto detalhe(ProcessoTce p) {
        Montagem m = new Montagem();
        List<RegistroTce> dele = registros.doProcesso(p.getId());
        return new ProcessoDetalheDto(m.processo(p, dele), dele.stream().map(m::registro).toList(), arquivos.doProcesso(p.getId()),
                Versao.de(p));
    }

    @PostMapping("/processos")
    @ResponseStatus(HttpStatus.CREATED)
    ProcessoDetalheDto incluirProcesso(@RequestBody ProcessoTce.Dados d) {
        return detalhe(servico.incluirProcesso(d));
    }

    @PutMapping("/processos/{id}")
    ProcessoDetalheDto alterarProcesso(@PathVariable Long id, @RequestBody ProcessoTce.Dados d) {
        return detalhe(servico.alterarProcesso(id, d));
    }

    @DeleteMapping("/processos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirProcesso(@PathVariable Long id) {
        servico.excluirProcesso(id);
    }

    // ---------- Apontamentos e pedidos ----------

    @GetMapping("/registros")
    @Transactional(readOnly = true)
    List<RegistroDto> listar(@RequestParam EspecieRegistro especie) {
        Montagem m = new Montagem();
        return registros.daEspecie(especie).stream()
                .sorted(Comparator.comparing(RegistroTce::getDataDocumento).thenComparing(RegistroTce::getId).reversed())
                .map(m::registro).toList();
    }

    @GetMapping("/registros/{id}")
    @Transactional(readOnly = true)
    RegistroDetalheDto obter(@PathVariable Long id) {
        return detalhe(servico.registro(id));
    }

    private RegistroDetalheDto detalhe(RegistroTce r) {
        Montagem m = new Montagem();
        boolean aberto = !r.getSituacao().encerra();
        return new RegistroDetalheDto(m.registro(r), r.getAnteriorId() == null ? null : m.registro(servico.registro(r.getAnteriorId())),
                registros.findByAnteriorIdOrderById(r.getId()).stream().map(m::registro).toList(),
                r.getProvidencias().stream().map(p -> m.providencia(p, aberto)).toList(),
                r.getHistorico().reversed().stream().map(HistoricoDto::de).toList(), arquivos.doRegistro(r.getId()), Versao.de(r));
    }

    @GetMapping("/prazo-sugerido")
    @Transactional(readOnly = true)
    PrazoSugerido prazoSugerido(@RequestParam LocalDate ciencia) {
        return new PrazoSugerido(servico.prazoSugerido(ciencia));
    }

    @PostMapping("/registros")
    @ResponseStatus(HttpStatus.CREATED)
    RegistroDetalheDto incluir(@RequestBody DadosRegistro d) {
        return detalhe(servico.incluir(d.especie(), d.dados()));
    }

    @PutMapping("/registros/{id}")
    RegistroDetalheDto alterar(@PathVariable Long id, @RequestBody DadosRegistro d) {
        servico.alterar(id, d.dados());
        // a linha do histórico precisa do autor e da data, que só existem depois de gravar
        registros.flush();
        return detalhe(servico.registro(id));
    }

    @PutMapping("/registros/{id}/situacao")
    RegistroDetalheDto mudarSituacao(@PathVariable Long id, @RequestBody MudancaSituacao s) {
        servico.mudarSituacao(id, s.situacao(), s.data(), s.observacao());
        registros.flush();
        return detalhe(servico.registro(id));
    }

    @DeleteMapping("/registros/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(@PathVariable Long id) {
        servico.excluir(id);
    }

    @PostMapping("/registros/{id}/providencias")
    @ResponseStatus(HttpStatus.CREATED)
    RegistroDetalheDto incluirProvidencia(@PathVariable Long id, @RequestBody Providencia.Dados d) {
        return detalhe(servico.incluirProvidencia(id, d));
    }

    @PutMapping("/registros/{id}/providencias/{providenciaId}")
    RegistroDetalheDto alterarProvidencia(@PathVariable Long id, @PathVariable Long providenciaId, @RequestBody Providencia.Dados d) {
        return detalhe(servico.alterarProvidencia(id, providenciaId, d));
    }

    @DeleteMapping("/registros/{id}/providencias/{providenciaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirProvidencia(@PathVariable Long id, @PathVariable Long providenciaId) {
        servico.excluirProvidencia(id, providenciaId);
    }

    // ---------- Arquivos ----------

    @PostMapping(path = "/arquivos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    void incluirArquivo(@RequestParam ArquivoTce.Dono dono, @RequestParam Long donoId,
                        @RequestParam(required = false) String titulo, @RequestPart("arquivo") MultipartFile arquivo) throws IOException {
        servico.incluirArquivo(dono, donoId, titulo, arquivo.getOriginalFilename(), arquivo.getBytes());
    }

    @GetMapping("/arquivos/{id}")
    @Transactional(readOnly = true)
    ResponseEntity<byte[]> baixarArquivo(@PathVariable Long id) {
        ArquivoTce a = servico.arquivo(id);
        return ArquivoGuardado.baixar(a.getNomeArquivo(), a.getTipoConteudo(), a.getConteudo());
    }

    @DeleteMapping("/arquivos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirArquivo(@PathVariable Long id) {
        servico.excluirArquivo(id);
    }
}

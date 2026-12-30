package br.gov.sp.defensoria.grp.equipamentos.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.comum.acesso.AcessoUsuario;
import br.gov.sp.defensoria.grp.comum.acesso.UsuariosDoGrp;
import br.gov.sp.defensoria.grp.comum.api.ArquivoGuardado;
import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.equipamentos.aplicacao.AparelhosService;
import br.gov.sp.defensoria.grp.equipamentos.aplicacao.Termos;
import br.gov.sp.defensoria.grp.equipamentos.dominio.Aparelho;
import br.gov.sp.defensoria.grp.equipamentos.dominio.EntregaAparelho;
import br.gov.sp.defensoria.grp.equipamentos.dominio.EnvioTermo;
import br.gov.sp.defensoria.grp.equipamentos.dominio.SituacaoAparelho;
import br.gov.sp.defensoria.grp.equipamentos.infra.AparelhoRepository;
import br.gov.sp.defensoria.grp.unidades.UnidadesDaDefensoria;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Equipamentos institucionais de cada tipo, com as entregas, os termos e o envio para assinatura. */
@RestController
@RequestMapping("/api/v1/equipamentos")
@Transactional
class AparelhosController {

    /** Termo que ainda falta assinar. ATRASADO: passou dos dias definidos em Tabelas. */
    enum FaltaTermo { PENDENTE, ATRASADO }

    static final String TIPO_DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    /** @param assinatura o que vai no fim do termo assinado
     *  @param identidadeConfirmada falso quando quem respondeu estava em um GRP sem login */
    record EnvioDto(Long id, EnvioTermo.Termo termo, String nome, String login, EnvioTermo.Situacao situacao, Instant enviadoEm,
                    String enviadoPor, Instant respondidoEm, String motivo, String assinatura, Boolean identidadeConfirmada) {
        static EnvioDto de(EnvioTermo x) {
            return new EnvioDto(x.getId(), x.getTermo(), x.getNome(), x.getLogin(), x.getSituacao(), x.getCriadoEm(), x.getCriadoPor(),
                    x.getRespondidoEm(), x.getMotivo(), x.getSituacao() == EnvioTermo.Situacao.ASSINADO ? x.textoDaAssinatura() : null,
                    x.getIdentidadeConfirmada());
        }
    }

    /** @param falta nulo quando o termo já está assinado
     *  @param envio o que vale agora; os cancelados estão só no histórico da entrega
     *  @param podeEnviar se a regra da data do termo deixa assinar no GRP e ele ainda não está assinado nem esperando */
    record EstadoTermo(Termos.Situacao situacao, FaltaTermo falta, EnvioDto envio, boolean podeEnviar) {
    }

    /** @param termoDevolucaoEstado nulo sem devolução ou no extravio, que não tem termo
     *  @param envios todos, do mais novo para o mais antigo */
    record EntregaDto(Long id, String responsavel, String matricula, String cargo, Long unidadeId, String unidadeNome,
                      LocalDate dataEntrega, String linha, String acessorios, String estado, String sei, String observacao,
                      String termoRecebimento, EstadoTermo termoRecebimentoEstado, EntregaAparelho.Desfecho desfecho,
                      LocalDate dataDevolucao, String recebedor, String acessoriosDevolvidos, String estadoDevolucao, String seiDevolucao,
                      String observacaoDevolucao, String termoDevolucao, EstadoTermo termoDevolucaoEstado, List<EnvioDto> envios,
                      String registradoPor, Versao versao) {
    }

    /** @param valores campos próprios do tipo, pelo número do campo
     *  @param atual com quem o equipamento está; nulo se não está com ninguém
     *  @param faltaTermo o pior caso entre os termos de todas as entregas dele */
    record AparelhoDto(Long id, Long tipoId, String modelo, String imei, String imei2, String linha, String operadora,
                       String operadoraNome, String patrimonio, String contrato, String observacao, Map<Long, String> valores,
                       SituacaoAparelho situacao, String motivoSituacao, EntregaDto atual, FaltaTermo faltaTermo) {
    }

    /** Linha da tela Termos.
     *  @param data da entrega ou da devolução */
    record TermoDto(Long entregaId, EnvioTermo.Termo termo, Long aparelhoId, Long tipoId, String tipoNome, String modelo,
                    String responsavel, String recebedor, String unidadeNome, LocalDate data, String sei, String texto, EstadoTermo estado) {
    }

    record PessoaDto(String login, String nome) {
    }

    record EnvioRequest(String login) {
    }

    record CancelamentoRequest(String motivo) {
    }

    /** @param entregas da mais nova para a mais antiga */
    record AparelhoDetalheDto(AparelhoDto aparelho, List<EntregaDto> entregas, Versao versao) {
    }

    record DadosDevolucao(EntregaAparelho.Desfecho desfecho, LocalDate data, String recebedor, String acessorios, String estado,
                          String sei, String observacao, SituacaoAparelho destino) {
        EntregaAparelho.Devolucao dados() {
            return new EntregaAparelho.Devolucao(desfecho, data, recebedor, acessorios, estado, sei, observacao);
        }
    }

    record MudancaSituacao(SituacaoAparelho situacao, String motivo) {
    }

    private final AparelhosService servico;
    private final AparelhoRepository aparelhos;
    private final UnidadesDaDefensoria unidades;
    private final ListasDoSistema listas;
    private final RegrasDoSistema regras;
    private final UsuariosDoGrp usuarios;

    AparelhosController(AparelhosService servico, AparelhoRepository aparelhos, UnidadesDaDefensoria unidades, ListasDoSistema listas,
                        RegrasDoSistema regras, UsuariosDoGrp usuarios) {
        this.servico = servico;
        this.aparelhos = aparelhos;
        this.unidades = unidades;
        this.listas = listas;
        this.regras = regras;
        this.usuarios = usuarios;
    }

    /** Nomes e a regra de aviso, lidos uma vez por resposta. */
    private final class Montagem {
        private final Map<Long, String> nomesUnidades = unidades.nomes();
        private final Map<String, String> operadoras = listas.nomes(ListaSistema.EQUIPAMENTO_OPERADORA);
        /** Termo desta data para trás já está atrasado. */
        private final LocalDate limite = LocalDate.now().minusDays(regras.inteiro(RegraSistema.EQUIPAMENTO_AVISO_SEI, LocalDate.now()));

        /** Onde o termo é assinado, em cada data. */
        private final Map<LocalDate, String> ondeAssinar = new HashMap<>();

        private EstadoTermo estado(EntregaAparelho e, EnvioTermo.Termo termo) {
            if (termo == EnvioTermo.Termo.DEVOLUCAO && e.getDesfecho() != EntregaAparelho.Desfecho.DEVOLVIDO) {
                return null;
            }
            Termos.Situacao s = Termos.situacao(e, termo, ondeAssinar.computeIfAbsent(e.dataDo(termo),
                    d -> regras.valor(RegraSistema.EQUIPAMENTO_ASSINATURA, d)));
            return new EstadoTermo(s, !s.falta() ? null : e.dataDo(termo).isBefore(limite) ? FaltaTermo.ATRASADO : FaltaTermo.PENDENTE,
                    e.envio(termo).map(EnvioDto::de).orElse(null), s == Termos.Situacao.A_ENVIAR || s == Termos.Situacao.RECUSADO);
        }

        private EntregaDto entrega(EntregaAparelho e) {
            return new EntregaDto(e.getId(), e.getResponsavel(), e.getMatricula(), e.getCargo(), e.getUnidadeId(),
                    nomesUnidades.get(e.getUnidadeId()), e.getDataEntrega(), e.getLinha(), e.getAcessorios(), e.getEstado(), e.getSei(),
                    e.getObservacao(), e.getTermoRecebimento(), estado(e, EnvioTermo.Termo.RECEBIMENTO), e.getDesfecho(),
                    e.getDataDevolucao(), e.getRecebedor(), e.getAcessoriosDevolvidos(), e.getEstadoDevolucao(), e.getSeiDevolucao(),
                    e.getObservacaoDevolucao(), e.getTermoDevolucao(), estado(e, EnvioTermo.Termo.DEVOLUCAO),
                    e.getEnvios().reversed().stream().map(EnvioDto::de).toList(), e.getCriadoPor(), Versao.de(e));
        }

        private AparelhoDto aparelho(Aparelho a) {
            FaltaTermo pior = a.getEntregas().stream()
                    .flatMap(e -> Arrays.stream(EnvioTermo.Termo.values()).map(t -> estado(e, t)))
                    .filter(Objects::nonNull).map(EstadoTermo::falta).filter(Objects::nonNull)
                    .max(Comparator.naturalOrder()).orElse(null);
            return new AparelhoDto(a.getId(), a.getTipo().getId(), a.getModelo(), a.getImei(), a.getImei2(), a.getLinha(), a.getOperadora(),
                    a.getOperadora() == null ? null : operadoras.getOrDefault(a.getOperadora(), a.getOperadora()), a.getPatrimonio(),
                    a.getContrato(), a.getObservacao(),
                    a.getValores().entrySet().stream().collect(Collectors.toMap(v -> v.getKey().getId(), Map.Entry::getValue)),
                    a.getSituacao(), a.getMotivoSituacao(), a.entregaAberta().map(this::entrega).orElse(null), pior);
        }

        private Stream<TermoDto> termos(EntregaAparelho e) {
            Aparelho a = e.getAparelho();
            return Arrays.stream(EnvioTermo.Termo.values()).flatMap(t -> Stream.ofNullable(estado(e, t))
                    .map(situacao -> new TermoDto(e.getId(), t, a.getId(), a.getTipo().getId(), a.getTipo().getNome(), a.getModelo(),
                            e.getResponsavel(), e.getRecebedor(), nomesUnidades.get(e.getUnidadeId()), e.dataDo(t), e.sei(t), e.texto(t),
                            situacao)));
        }

        private AparelhoDetalheDto detalhe(Aparelho a) {
            return new AparelhoDetalheDto(aparelho(a), a.getEntregas().reversed().stream().map(this::entrega).toList(), Versao.de(a));
        }
    }

    private AparelhoDetalheDto detalhe(Aparelho a) {
        return new Montagem().detalhe(a);
    }

    @GetMapping("/aparelhos")
    @Transactional(readOnly = true)
    List<AparelhoDto> listar(@RequestParam Long tipo) {
        Montagem m = new Montagem();
        return aparelhos.doTipo(tipo).stream()
                .sorted(Comparator.comparing(Aparelho::getModelo, String.CASE_INSENSITIVE_ORDER).thenComparing(Aparelho::getId))
                .map(m::aparelho).toList();
    }

    @GetMapping("/aparelhos/{id}")
    @Transactional(readOnly = true)
    AparelhoDetalheDto obter(@PathVariable Long id) {
        return detalhe(servico.aparelho(id));
    }

    @PostMapping("/aparelhos")
    @ResponseStatus(HttpStatus.CREATED)
    AparelhoDetalheDto incluir(@RequestBody Aparelho.Dados d) {
        return detalhe(servico.incluir(d));
    }

    @PutMapping("/aparelhos/{id}")
    AparelhoDetalheDto alterar(@PathVariable Long id, @RequestBody Aparelho.Dados d) {
        return detalhe(servico.alterar(id, d));
    }

    @PutMapping("/aparelhos/{id}/situacao")
    AparelhoDetalheDto mudarSituacao(@PathVariable Long id, @RequestBody MudancaSituacao s) {
        return detalhe(servico.mudarSituacao(id, s.situacao(), s.motivo()));
    }

    @DeleteMapping("/aparelhos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(@PathVariable Long id) {
        servico.excluir(id);
    }

    @PostMapping("/aparelhos/{id}/entregas")
    @ResponseStatus(HttpStatus.CREATED)
    AparelhoDetalheDto entregar(@PathVariable Long id, @RequestBody EntregaAparelho.Dados d) {
        return detalhe(servico.entregar(id, d));
    }

    @PutMapping("/entregas/{id}")
    AparelhoDetalheDto alterarEntrega(@PathVariable Long id, @RequestBody EntregaAparelho.Dados d) {
        return detalhe(servico.alterarEntrega(id, d));
    }

    @DeleteMapping("/entregas/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirEntrega(@PathVariable Long id) {
        servico.excluirEntrega(id);
    }

    @PostMapping("/entregas/{id}/devolucao")
    @ResponseStatus(HttpStatus.CREATED)
    AparelhoDetalheDto devolver(@PathVariable Long id, @RequestBody DadosDevolucao d) {
        return detalhe(servico.devolver(id, d.dados(), d.destino()));
    }

    @PutMapping("/entregas/{id}/devolucao")
    AparelhoDetalheDto alterarDevolucao(@PathVariable Long id, @RequestBody DadosDevolucao d) {
        return detalhe(servico.alterarDevolucao(id, d.dados()));
    }

    @DeleteMapping("/entregas/{id}/devolucao")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelarDevolucao(@PathVariable Long id) {
        servico.cancelarDevolucao(id);
    }

    // ---------- Termos ----------

    @GetMapping("/termos")
    @Transactional(readOnly = true)
    List<TermoDto> termos() {
        Montagem m = new Montagem();
        return aparelhos.todasEntregas().stream().flatMap(m::termos)
                .sorted(Comparator.comparing(TermoDto::data).thenComparing(TermoDto::entregaId).reversed()).toList();
    }

    /** Quem pode receber um termo para assinar: os usuários ativos do GRP. */
    @GetMapping("/destinatarios")
    @Transactional(readOnly = true)
    List<PessoaDto> destinatarios() {
        return usuarios.ativos().stream().map(u -> new PessoaDto(u.getLogin(), u.getNome())).toList();
    }

    @PostMapping("/entregas/{id}/termos/{termo}/envio")
    @ResponseStatus(HttpStatus.CREATED)
    AparelhoDetalheDto enviar(@PathVariable Long id, @PathVariable EnvioTermo.Termo termo, @RequestBody EnvioRequest r) {
        return detalhe(servico.enviar(id, termo, r.login()));
    }

    @PostMapping("/entregas/{id}/termos/{termo}/cancelamento")
    AparelhoDetalheDto cancelarEnvio(@PathVariable Long id, @PathVariable EnvioTermo.Termo termo, @RequestBody CancelamentoRequest r,
                                     HttpServletRequest requisicao) {
        String quem = requisicao.getAttribute(AcessoUsuario.class.getName()) instanceof AcessoUsuario a ? a.login() : null;
        return detalhe(servico.cancelarEnvio(id, termo, quem, r.motivo()));
    }

    /** O termo em Word; depois de assinado no GRP, com a assinatura no fim. */
    @GetMapping("/entregas/{id}/termos/{termo}/word")
    @Transactional(readOnly = true)
    ResponseEntity<byte[]> word(@PathVariable Long id, @PathVariable EnvioTermo.Termo termo) {
        return baixar(servico.termo(id, termo));
    }

    static ResponseEntity<byte[]> baixar(AparelhosService.Termo t) {
        return ArquivoGuardado.baixar(t.nome(), TIPO_DOCX, t.conteudo());
    }
}

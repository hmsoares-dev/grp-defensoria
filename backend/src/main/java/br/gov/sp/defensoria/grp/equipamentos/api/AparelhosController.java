package br.gov.sp.defensoria.grp.equipamentos.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.comum.api.ArquivoGuardado;
import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.equipamentos.aplicacao.AparelhosService;
import br.gov.sp.defensoria.grp.equipamentos.dominio.Aparelho;
import br.gov.sp.defensoria.grp.equipamentos.dominio.EntregaAparelho;
import br.gov.sp.defensoria.grp.equipamentos.dominio.EspecieAparelho;
import br.gov.sp.defensoria.grp.equipamentos.dominio.SituacaoAparelho;
import br.gov.sp.defensoria.grp.equipamentos.infra.AparelhoRepository;
import br.gov.sp.defensoria.grp.unidades.UnidadesDaDefensoria;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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

/** Celulares e modems institucionais. */
@RestController
@RequestMapping("/api/v1/equipamentos")
@Transactional
class AparelhosController {

    /** Termo ainda sem o número do SEI. ATRASADO: passou dos dias definidos em Tabelas. */
    enum FaltaSei { PENDENTE, ATRASADO }

    static final String TIPO_DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    /** @param faltaSei nulo quando o termo já tem número do SEI */
    record EntregaDto(Long id, String responsavel, String matricula, String cargo, Long unidadeId, String unidadeNome,
                      LocalDate dataEntrega, String linha, String acessorios, String estado, String sei, FaltaSei faltaSei,
                      String observacao, String termoRecebimento, EntregaAparelho.Desfecho desfecho, LocalDate dataDevolucao,
                      String recebedor, String acessoriosDevolvidos, String estadoDevolucao, String seiDevolucao,
                      FaltaSei faltaSeiDevolucao, String observacaoDevolucao, String termoDevolucao, String registradoPor,
                      Versao versao) {
    }

    /** @param atual com quem o aparelho está; nulo se não está com ninguém
     *  @param faltaSei o pior caso entre os termos de todas as entregas dele */
    record AparelhoDto(Long id, EspecieAparelho especie, String modelo, String imei, String imei2, String linha, String operadora,
                       String operadoraNome, String patrimonio, String contrato, String observacao, SituacaoAparelho situacao,
                       String motivoSituacao, EntregaDto atual, FaltaSei faltaSei) {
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

    AparelhosController(AparelhosService servico, AparelhoRepository aparelhos, UnidadesDaDefensoria unidades, ListasDoSistema listas,
                        RegrasDoSistema regras) {
        this.servico = servico;
        this.aparelhos = aparelhos;
        this.unidades = unidades;
        this.listas = listas;
        this.regras = regras;
    }

    /** Nomes e a regra de aviso, lidos uma vez por resposta. */
    private final class Montagem {
        private final Map<Long, String> nomesUnidades = unidades.nomes();
        private final Map<String, String> operadoras = listas.nomes(ListaSistema.EQUIPAMENTO_OPERADORA);
        /** Termo desta data para trás já está atrasado. */
        private final LocalDate limite = LocalDate.now().minusDays(regras.inteiro(RegraSistema.EQUIPAMENTO_AVISO_SEI, LocalDate.now()));

        private FaltaSei falta(String sei, LocalDate data) {
            return sei != null ? null : data.isBefore(limite) ? FaltaSei.ATRASADO : FaltaSei.PENDENTE;
        }

        private FaltaSei faltaDevolucao(EntregaAparelho e) {
            return e.getDesfecho() == EntregaAparelho.Desfecho.DEVOLVIDO ? falta(e.getSeiDevolucao(), e.getDataDevolucao()) : null;
        }

        private EntregaDto entrega(EntregaAparelho e) {
            return new EntregaDto(e.getId(), e.getResponsavel(), e.getMatricula(), e.getCargo(), e.getUnidadeId(),
                    nomesUnidades.get(e.getUnidadeId()), e.getDataEntrega(), e.getLinha(), e.getAcessorios(), e.getEstado(), e.getSei(),
                    falta(e.getSei(), e.getDataEntrega()), e.getObservacao(), e.getTermoRecebimento(), e.getDesfecho(),
                    e.getDataDevolucao(), e.getRecebedor(), e.getAcessoriosDevolvidos(), e.getEstadoDevolucao(), e.getSeiDevolucao(),
                    faltaDevolucao(e), e.getObservacaoDevolucao(), e.getTermoDevolucao(), e.getCriadoPor(), Versao.de(e));
        }

        private AparelhoDto aparelho(Aparelho a) {
            FaltaSei pior = a.getEntregas().stream()
                    .flatMap(e -> Stream.of(falta(e.getSei(), e.getDataEntrega()), faltaDevolucao(e))
                            .filter(Objects::nonNull))
                    .max(Comparator.naturalOrder()).orElse(null);
            return new AparelhoDto(a.getId(), a.getEspecie(), a.getModelo(), a.getImei(), a.getImei2(), a.getLinha(), a.getOperadora(),
                    a.getOperadora() == null ? null : operadoras.getOrDefault(a.getOperadora(), a.getOperadora()), a.getPatrimonio(),
                    a.getContrato(), a.getObservacao(), a.getSituacao(), a.getMotivoSituacao(),
                    a.entregaAberta().map(this::entrega).orElse(null), pior);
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
    List<AparelhoDto> listar(@RequestParam EspecieAparelho especie) {
        Montagem m = new Montagem();
        return aparelhos.daEspecie(especie).stream()
                .sorted(Comparator.comparing(Aparelho::getModelo, String.CASE_INSENSITIVE_ORDER).thenComparing(Aparelho::getImei))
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

    @GetMapping("/entregas/{id}/termo-recebimento")
    @Transactional(readOnly = true)
    ResponseEntity<byte[]> termoRecebimento(@PathVariable Long id) {
        return baixar(servico.termo(id, false));
    }

    @GetMapping("/entregas/{id}/termo-devolucao")
    @Transactional(readOnly = true)
    ResponseEntity<byte[]> termoDevolucao(@PathVariable Long id) {
        return baixar(servico.termo(id, true));
    }

    private static ResponseEntity<byte[]> baixar(AparelhosService.Termo t) {
        return ArquivoGuardado.baixar(t.nome(), TIPO_DOCX, t.conteudo());
    }
}

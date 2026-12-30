package br.gov.sp.defensoria.grp.equipamentos.api;

import br.gov.sp.defensoria.grp.comum.acesso.AcessoUsuario;
import br.gov.sp.defensoria.grp.equipamentos.aplicacao.TiposService;
import br.gov.sp.defensoria.grp.equipamentos.dominio.CampoEquipamento;
import br.gov.sp.defensoria.grp.equipamentos.dominio.TipoEquipamento;
import br.gov.sp.defensoria.grp.equipamentos.dominio.VigenciaCampo;
import br.gov.sp.defensoria.grp.equipamentos.dominio.VigenciaTipo;
import br.gov.sp.defensoria.grp.equipamentos.infra.AparelhoRepository;
import br.gov.sp.defensoria.grp.equipamentos.infra.TipoEquipamentoRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Tipos de equipamento e os campos de cada um (Tabelas). Todos consultam, para montar as telas; só Administrador muda. */
@RestController
@RequestMapping("/api/v1/tipos-equipamento")
@Transactional
class TiposEquipamentoController {

    record PeriodoTipoDto(Long id, String nome, String plural, boolean usaImei, boolean usaLinha, LocalDate inicio, LocalDate fim,
                          String motivo, String motivoFim, String registradoPor) {
    }

    record PeriodoCampoDto(Long id, String nome, boolean obrigatorio, boolean unico, boolean noTermo, int ordem, List<String> opcoes,
                           LocalDate inicio, LocalDate fim, String motivo, String motivoFim, String registradoPor) {
    }

    /** @param usado se algum equipamento tem valor nele; então não dá para excluir, só encerrar
     *  @param periodos do mais novo para o mais antigo */
    record CampoDto(Long id, CampoEquipamento.Formato formato, boolean usado, List<PeriodoCampoDto> periodos) {
    }

    record TipoDto(Long id, boolean usado, List<PeriodoTipoDto> periodos, List<CampoDto> campos) {
    }

    record TiposDto(boolean podeAlterar, List<TipoDto> tipos) {
    }

    record TipoRequest(String nome, String plural, boolean usaImei, boolean usaLinha,
                       @NotNull(message = "Informe a data") LocalDate inicio, String motivo) {
        VigenciaTipo.Dados dados() {
            return new VigenciaTipo.Dados(nome, plural, usaImei, usaLinha);
        }
    }

    /** @param formato só ao incluir */
    record CampoRequest(CampoEquipamento.Formato formato, String nome, boolean obrigatorio, boolean unico, boolean noTermo, Integer ordem,
                        List<String> opcoes, @NotNull(message = "Informe a data") LocalDate inicio, String motivo) {
        VigenciaCampo.Dados dados() {
            return new VigenciaCampo.Dados(nome, obrigatorio, unico, noTermo, ordem, opcoes);
        }
    }

    record FimRequest(@NotNull(message = "Informe a data") LocalDate aPartirDe, String motivo) {
    }

    private final TiposService servico;
    private final TipoEquipamentoRepository tipos;
    private final AparelhoRepository aparelhos;

    TiposEquipamentoController(TiposService servico, TipoEquipamentoRepository tipos, AparelhoRepository aparelhos) {
        this.servico = servico;
        this.tipos = tipos;
        this.aparelhos = aparelhos;
    }

    private static TipoDto dto(TipoEquipamento t, Set<Long> tiposUsados, Set<Long> camposUsados) {
        return new TipoDto(t.getId(), tiposUsados.contains(t.getId()),
                t.getPeriodos().stream().map(p -> new PeriodoTipoDto(p.getId(), p.getNome(), p.getPlural(), p.isUsaImei(), p.isUsaLinha(),
                        p.getInicio(), p.getFim(), p.getMotivo(), p.getMotivoFim(), p.getCriadoPor())).toList(),
                t.getCampos().stream().map(c -> new CampoDto(c.getId(), c.getFormato(), camposUsados.contains(c.getId()),
                        c.getPeriodos().stream().map(p -> new PeriodoCampoDto(p.getId(), p.getNome(), p.isObrigatorio(), p.isUnico(),
                                p.isNoTermo(), p.getOrdem(), p.getOpcoes(), p.getInicio(), p.getFim(), p.getMotivo(), p.getMotivoFim(),
                                p.getCriadoPor())).toList())).toList());
    }

    private TipoDto dto(TipoEquipamento t) {
        return dto(t, aparelhos.tiposComEquipamento(), aparelhos.camposPreenchidos());
    }

    @GetMapping
    @Transactional(readOnly = true)
    TiposDto listar(HttpServletRequest requisicao) {
        Set<Long> tiposUsados = aparelhos.tiposComEquipamento();
        Set<Long> camposUsados = aparelhos.camposPreenchidos();
        return new TiposDto(requisicao.getAttribute(AcessoUsuario.class.getName()) instanceof AcessoUsuario a && a.administrador(),
                tipos.findAll(Sort.by("id")).stream().map(t -> dto(t, tiposUsados, camposUsados)).toList());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    TipoDto incluir(@Valid @RequestBody TipoRequest r) {
        return dto(servico.incluir(r.dados(), r.inicio(), r.motivo()));
    }

    @PostMapping("/{id}/periodos")
    @ResponseStatus(HttpStatus.CREATED)
    TipoDto mudar(@PathVariable Long id, @Valid @RequestBody TipoRequest r) {
        return dto(servico.mudar(id, r.dados(), r.inicio(), r.motivo()));
    }

    @PostMapping("/{id}/fim")
    TipoDto encerrar(@PathVariable Long id, @Valid @RequestBody FimRequest r) {
        return dto(servico.encerrar(id, r.aPartirDe(), r.motivo()));
    }

    @DeleteMapping("/{id}/marcada")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelar(@PathVariable Long id) {
        servico.cancelarMarcada(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(@PathVariable Long id) {
        servico.excluir(id);
    }

    @PostMapping("/{id}/campos")
    @ResponseStatus(HttpStatus.CREATED)
    TipoDto incluirCampo(@PathVariable Long id, @Valid @RequestBody CampoRequest r) {
        return dto(servico.incluirCampo(id, r.formato(), r.dados(), r.inicio(), r.motivo()));
    }

    @PostMapping("/campos/{id}/periodos")
    @ResponseStatus(HttpStatus.CREATED)
    TipoDto mudarCampo(@PathVariable Long id, @Valid @RequestBody CampoRequest r) {
        return dto(servico.mudarCampo(id, r.dados(), r.inicio(), r.motivo()));
    }

    @PostMapping("/campos/{id}/fim")
    TipoDto encerrarCampo(@PathVariable Long id, @Valid @RequestBody FimRequest r) {
        return dto(servico.encerrarCampo(id, r.aPartirDe(), r.motivo()));
    }

    @DeleteMapping("/campos/{id}/marcada")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelarCampo(@PathVariable Long id) {
        servico.cancelarCampoMarcado(id);
    }

    @DeleteMapping("/campos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirCampo(@PathVariable Long id) {
        servico.excluirCampo(id);
    }
}

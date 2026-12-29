package br.gov.sp.defensoria.grp.unidades.api;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.comum.acesso.AcessoUsuario;
import br.gov.sp.defensoria.grp.comum.acesso.Area;
import br.gov.sp.defensoria.grp.comum.acesso.Nivel;
import br.gov.sp.defensoria.grp.comum.acesso.ServicoAcesso;
import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.unidades.aplicacao.Quadro;
import br.gov.sp.defensoria.grp.unidades.aplicacao.UnidadesService;
import br.gov.sp.defensoria.grp.unidades.aplicacao.UsosDaUnidade;
import br.gov.sp.defensoria.grp.unidades.dominio.Endereco;
import br.gov.sp.defensoria.grp.unidades.dominio.PeriodoUnidade;
import br.gov.sp.defensoria.grp.unidades.dominio.UnidadeDefensoria;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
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

/** Unidades e Regionais da Defensoria. A lista é lida por todos os módulos; o resto é do módulo Unidades. */
@RestController
@RequestMapping("/api/v1/unidades")
@Transactional
class UnidadesController {

    enum Situacao { EM_USO, ENCERRADA, FUTURA }

    /** @param regionalId a Regional que vale: a da Unidade ou, quando ela fica dentro de outra, a da superior */
    record UnidadeDto(Long id, String codigo, boolean regional, String nome, String sigla, String tipo, String tipoNome,
                      Long regionalId, String regionalNome, Long superiorId, String superiorNome, String cep,
                      String logradouro, String numero, String complemento, String bairro, String municipio, String uf,
                      String endereco, boolean enderecoCompleto, String observacao, Situacao situacao, boolean noPortal,
                      LocalDate mudancaMarcada) {
    }

    record PeriodoDto(Long id, LocalDate inicio, LocalDate fim, String motivo, String motivoFim, String nome, String sigla,
                      String tipoNome, String regionalNome, String superiorNome, String endereco, String observacao,
                      String criadoPor, Instant criadoEm) {
    }

    /** Cada parte só vai para quem tem acesso ao módulo de onde ela vem. */
    record UsosDto(List<UsosDaUnidade.Imovel> imoveis, List<UsosDaUnidade.Responsavel> responsaveis, boolean verFrota,
                   UsosDaUnidade.Frota frota) {
    }

    record DetalheDto(UnidadeDto unidade, LocalDate inicio, LocalDate fim, List<PeriodoDto> periodos, UsosDto usos,
                      Versao versao) {
    }

    /** @param regional se o cadastro é de uma Regional; só vale ao incluir */
    record DadosUnidade(Boolean regional, String nome, String sigla, String tipo, Long regionalId, Long superiorId,
                        String cep, String logradouro, String numero, String complemento, String bairro,
                        String municipio, String uf, String observacao, Boolean noPortal, LocalDate inicio, String motivo) {
        PeriodoUnidade.Dados dados() {
            return new PeriodoUnidade.Dados(nome, sigla, tipo, regionalId, superiorId,
                    new Endereco(cep, logradouro, numero, complemento, bairro, municipio, uf), observacao);
        }

        boolean apareceNoPortal() {
            return noPortal == null || noPortal;
        }
    }

    record Encerramento(LocalDate aPartirDe, String motivo) {
    }

    record RegionalDeVarias(List<Long> ids, Long regionalId) {
    }

    private final UnidadesService servico;
    private final UsosDaUnidade usos;
    private final ListasDoSistema listas;
    private final ServicoAcesso acessos;

    UnidadesController(UnidadesService servico, UsosDaUnidade usos, ListasDoSistema listas, ServicoAcesso acessos) {
        this.servico = servico;
        this.usos = usos;
        this.listas = listas;
        this.acessos = acessos;
    }

    private static UnidadeDto dto(UnidadeDefensoria u, Quadro q, Map<String, String> tipos) {
        LocalDate hoje = q.dia();
        PeriodoUnidade p = u.em(hoje);
        Endereco e = p.getEndereco();
        Situacao situacao = u.emUso(hoje) ? Situacao.EM_USO : p.getInicio().isAfter(hoje) ? Situacao.FUTURA : Situacao.ENCERRADA;
        Long regional = u.isRegional() ? null : q.regionalDe(u.getId());
        PeriodoUnidade marcada = u.mudancaMarcada(hoje);
        return new UnidadeDto(u.getId(), u.getCodigo(), u.isRegional(), p.getNome(), p.getSigla(), p.getTipo(),
                p.getTipo() == null ? null : tipos.getOrDefault(p.getTipo(), p.getTipo()), regional, q.nome(regional),
                p.getSuperiorId(), q.nome(p.getSuperiorId()), e.cep(), e.logradouro(), e.numero(), e.complemento(),
                e.bairro(), e.municipio(), e.uf(), e.resumido(), e.completo(), p.getObservacao(), situacao, u.isNoPortal(),
                marcada != null ? marcada.getInicio() : u.encerramentoMarcado(hoje));
    }

    private static PeriodoDto periodo(PeriodoUnidade p, Quadro q, Map<String, String> tipos) {
        return new PeriodoDto(p.getId(), p.getInicio(), p.getFim(), p.getMotivo(), p.getMotivoFim(), p.getNome(), p.getSigla(),
                p.getTipo() == null ? null : tipos.getOrDefault(p.getTipo(), p.getTipo()), q.nome(p.getRegionalId()),
                q.nome(p.getSuperiorId()), p.getEndereco().resumido(), p.getObservacao(), p.getCriadoPor(), p.getCriadoEm());
    }

    private DetalheDto detalhe(Long id, UsosDto usos) {
        Quadro q = servico.quadro();
        UnidadeDefensoria u = q.unidade(id);
        if (u == null) {
            throw new RecursoNaoEncontradoException("Unidade não encontrada.");
        }
        Map<String, String> tipos = listas.nomes(ListaSistema.TIPO_UNIDADE);
        PeriodoUnidade p = u.em(q.dia());
        return new DetalheDto(dto(u, q, tipos), p.getInicio(), p.getFim(),
                u.getPeriodos().reversed().stream().map(x -> periodo(x, q, tipos)).toList(), usos, Versao.de(u));
    }

    @GetMapping
    @Transactional(readOnly = true)
    List<UnidadeDto> listar() {
        Quadro q = servico.quadro();
        Map<String, String> tipos = listas.nomes(ListaSistema.TIPO_UNIDADE);
        return q.todas().stream().map(u -> dto(u, q, tipos)).toList();
    }

    @GetMapping("/{id:\\d+}")
    @Transactional(readOnly = true)
    DetalheDto obter(@PathVariable Long id, Authentication autenticacao, HttpServletRequest requisicao) {
        AcessoUsuario acesso = acessos.acessoDe(autenticacao, requisicao);
        boolean verFrota = acesso.pode(Area.FROTA, Nivel.CONSULTA);
        return detalhe(id, new UsosDto(acesso.pode(Area.IMOVEIS, Nivel.CONSULTA) ? usos.imoveis(id) : null,
                acesso.pode(Area.CONTRATOS, Nivel.CONSULTA) ? usos.responsaveis(id) : null, verFrota,
                verFrota ? usos.frota(id) : null));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, Long> incluir(@RequestBody DadosUnidade d) {
        return Map.of("id", servico.incluir(Boolean.TRUE.equals(d.regional()), d.inicio(), d.motivo(), d.apareceNoPortal(), d.dados()));
    }

    @PostMapping("/regional")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void definirRegional(@RequestBody RegionalDeVarias d) {
        servico.definirRegional(d.ids(), d.regionalId());
    }

    @PutMapping("/{id:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void corrigir(@PathVariable Long id, @RequestBody DadosUnidade d) {
        servico.corrigir(id, d.apareceNoPortal(), d.dados());
    }

    @PutMapping("/{id:\\d+}/mudanca")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void mudar(@PathVariable Long id, @RequestBody DadosUnidade d) {
        servico.mudar(id, d.inicio(), d.motivo(), d.dados());
    }

    @PutMapping("/{id:\\d+}/encerramento")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void encerrar(@PathVariable Long id, @RequestBody Encerramento e) {
        servico.encerrar(id, e.aPartirDe(), e.motivo());
    }

    @PostMapping("/{id:\\d+}/cancelamento-mudanca")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelarMudanca(@PathVariable Long id) {
        servico.cancelarMarcacao(id);
    }

    @DeleteMapping("/{id:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(@PathVariable Long id) {
        servico.excluir(id);
    }
}

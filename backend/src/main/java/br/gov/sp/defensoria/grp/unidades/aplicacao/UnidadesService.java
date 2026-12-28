package br.gov.sp.defensoria.grp.unidades.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.unidades.dominio.PeriodoUnidade;
import br.gov.sp.defensoria.grp.unidades.dominio.PeriodoUnidade.Dados;
import br.gov.sp.defensoria.grp.unidades.dominio.UnidadeDefensoria;
import br.gov.sp.defensoria.grp.unidades.infra.UnidadeDefensoriaRepository;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cadastro das Unidades e Regionais: incluir, corrigir, registrar mudança com data, encerrar e excluir. */
@Service
@Transactional
public class UnidadesService {

    private static final int TAMANHO_CODIGO = 30;

    private final UnidadeDefensoriaRepository unidades;
    private final ListasDoSistema listas;
    private final RegrasDoSistema regras;
    private final JdbcClient jdbc;

    UnidadesService(UnidadeDefensoriaRepository unidades, ListasDoSistema listas, RegrasDoSistema regras, JdbcClient jdbc) {
        this.unidades = unidades;
        this.listas = listas;
        this.regras = regras;
        this.jdbc = jdbc;
    }

    /** Todas as Unidades e Regionais, também as que já não estão em uso. */
    @Transactional(readOnly = true)
    public Quadro quadro() {
        return new Quadro(unidades.todasComPeriodos(), LocalDate.now());
    }

    private UnidadeDefensoria unidade(Long id) {
        return unidades.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Unidade não encontrada."));
    }

    public Long incluir(boolean regional, LocalDate inicio, String motivo, boolean noPortal, Dados digitados) {
        Dados d = digitados.normalizados(regional);
        conferir(null, regional, d, null, inicio);
        UnidadeDefensoria u = new UnidadeDefensoria(codigoDoNome(d.nome()), regional, inicio, motivo, d);
        u.definirNoPortal(noPortal);
        return unidades.save(u).getId();
    }

    /** Corrige ou completa os dados do período que aparece hoje; as datas e o histórico não mudam. */
    public void corrigir(Long id, boolean noPortal, Dados digitados) {
        UnidadeDefensoria u = unidade(id);
        PeriodoUnidade p = u.em(LocalDate.now());
        Dados d = digitados.normalizados(u.isRegional());
        conferir(u, u.isRegional(), d, p.dados(), p.getInicio());
        p.corrigir(d);
        u.definirNoPortal(noPortal);
    }

    /** Preenche a Regional que falta em várias Unidades. A que já tem Regional muda uma a uma, com data e histórico. */
    public void definirRegional(List<Long> ids, Long regionalId) {
        if (ids == null || ids.isEmpty() || regionalId == null) {
            throw new RegraNegocioException("Marque as Unidades e escolha a Regional.");
        }
        Quadro quadro = quadro();
        exigirLigacao(quadro, regionalId, true, null, quadro.dia());
        for (Long id : ids) {
            UnidadeDefensoria u = unidade(id);
            PeriodoUnidade p = u.em(quadro.dia());
            if (u.isRegional() || p.getSuperiorId() != null || p.getRegionalId() != null) {
                throw new RegraNegocioException("“" + p.getNome() + "” já tem Regional. Atualize a tela e tente de novo.");
            }
            Dados d = p.dados();
            p.corrigir(new Dados(d.nome(), d.sigla(), d.tipo(), regionalId, null, d.endereco(), d.observacao()));
        }
    }

    /** A Unidade mudou (de endereço, de nome, de Regional) ou volta a ser usada a partir de "inicio". */
    public void mudar(Long id, LocalDate inicio, String motivo, Dados digitados) {
        UnidadeDefensoria u = unidade(id);
        Dados d = digitados.normalizados(u.isRegional());
        Dados anteriores = u.ultimo().dados();
        if (u.ultimo().getFim() == null && anteriores.equals(d)) {
            throw new RegraNegocioException("Nada mudou nos dados da Unidade.");
        }
        conferir(u, u.isRegional(), d, anteriores, inicio);
        if (u.encerrarParaMudar(inicio, LocalDate.now())) {
            // grava o fim antes do período novo: o banco só aceita um em aberto por Unidade
            unidades.flush();
        }
        u.abrirPeriodo(inicio, motivo, d);
    }

    public void encerrar(Long id, LocalDate aPartirDe, String motivo) {
        UnidadeDefensoria u = unidade(id);
        u.encerrar(aPartirDe, motivo, LocalDate.now());
        long dependentes = unidades.todasComPeriodos().stream().filter(o -> o.ultimo().getFim() == null)
                .filter(o -> id.equals(o.ultimo().getRegionalId()) || id.equals(o.ultimo().getSuperiorId())).count();
        if (dependentes > 0) {
            throw new RegraNegocioException("Há " + dependentes + (dependentes == 1 ? " Unidade ligada" : " Unidades ligadas")
                    + " a esta. Mude " + (dependentes == 1 ? "a Regional ou a Unidade superior dela" : "a Regional ou a Unidade superior delas")
                    + " antes de encerrar.");
        }
    }

    public void cancelarMarcacao(Long id) {
        unidade(id).cancelarMarcacao(LocalDate.now(), unidades::flush);
    }

    /** Só para cadastro feito por engano: a que já foi usada em algum lugar é encerrada, para manter o histórico. */
    public void excluir(Long id) {
        UnidadeDefensoria u = unidade(id);
        RegraNegocioException emUso = new RegraNegocioException("“" + u.em(LocalDate.now()).getNome()
                + "” já foi usada no GRP e não pode ser excluída. Use “Deixar de usar” para manter o histórico.");
        // a nota do portal guarda só o código e o nome, sem ligação no banco
        if (jdbc.sql("SELECT count(*) FROM portal.envio_unidade WHERE codigo = ?").param(u.getCodigo())
                .query(Long.class).single() > 0) {
            throw emUso;
        }
        try {
            unidades.delete(u);
            unidades.flush();
        } catch (DataIntegrityViolationException e) {
            throw emUso;
        }
    }

    // ---------- Conferências ----------

    /** @param anteriores dados que já estavam gravados: o que não mudou continua aceito */
    private void conferir(UnidadeDefensoria u, boolean regional, Dados d, Dados anteriores, LocalDate inicio) {
        LocalDate hoje = LocalDate.now();
        // Vale o que está em uso hoje ou, se a mudança é futura, no dia em que ela começa
        LocalDate dia = inicio == null || inicio.isBefore(hoje) ? hoje : inicio;
        Quadro quadro = quadro();
        quadro.todas().stream().filter(o -> u == null || !o.getId().equals(u.getId()))
                .filter(o -> o.isRegional() == regional && o.ultimo().getFim() == null)
                .filter(o -> o.ultimo().getNome().equalsIgnoreCase(d.nome())).findFirst().ifPresent(o -> {
                    throw new RegraNegocioException("Já existe " + (regional ? "a Regional" : "a Unidade") + " “"
                            + o.ultimo().getNome() + "”.");
                });
        if (regional) {
            return;
        }
        listas.exigir(ListaSistema.TIPO_UNIDADE, d.tipo(), anteriores == null ? null : anteriores.tipo(), inicio,
                "Escolha o tipo na lista.");
        exigirLigacao(quadro, d.regionalId(), true, anterior(anteriores, Dados::regionalId), dia);
        exigirLigacao(quadro, d.superiorId(), false, anterior(anteriores, Dados::superiorId), dia);
        if (u != null && d.superiorId() != null && quadro.ficaDentroDe(d.superiorId(), u.getId())) {
            throw new RegraNegocioException("A Unidade superior escolhida é a própria Unidade ou fica dentro dela.");
        }
        Long daRegional = d.superiorId() == null ? d.regionalId() : quadro.regionalDe(d.superiorId());
        if (daRegional == null && exige(RegraSistema.UNIDADE_REGIONAL, hoje)) {
            throw new RegraNegocioException(d.superiorId() == null ? "Informe a Regional da Unidade."
                    : "A Unidade superior ainda não tem Regional. Informe a Regional dela primeiro.");
        }
        if (!d.endereco().completo() && exige(RegraSistema.UNIDADE_ENDERECO, hoje)) {
            throw new RegraNegocioException("Informe o endereço completo: CEP, logradouro, número, bairro e município.");
        }
    }

    private boolean exige(RegraSistema regra, LocalDate hoje) {
        return RegraSistema.EXIGE.equals(regras.valor(regra, hoje));
    }

    private static Long anterior(Dados anteriores, Function<Dados, Long> campo) {
        return anteriores == null ? null : campo.apply(anteriores);
    }

    private static void exigirLigacao(Quadro quadro, Long id, boolean regional, Long anterior, LocalDate dia) {
        if (id == null) {
            return;
        }
        UnidadeDefensoria o = quadro.unidade(id);
        if (o == null || o.isRegional() != regional) {
            throw new RegraNegocioException(regional ? "Escolha a Regional na lista." : "Escolha a Unidade superior na lista.");
        }
        if (!o.emUso(dia) && !Objects.equals(id, anterior)) {
            throw new RegraNegocioException("“" + o.em(dia).getNome() + "” não está em uso.");
        }
    }

    private String codigoDoNome(String nome) {
        String base = Normalizer.normalize(nome, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9]+", "_").replaceAll("^_|_$", "");
        String curto = base.isEmpty() ? "UNIDADE" : base.substring(0, Math.min(base.length(), TAMANHO_CODIGO - 5));
        String c = curto;
        for (int n = 2; unidades.existsByCodigo(c); n++) {
            c = curto + "_" + n;
        }
        return c;
    }
}

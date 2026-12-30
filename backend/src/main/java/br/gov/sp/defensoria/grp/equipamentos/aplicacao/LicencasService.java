package br.gov.sp.defensoria.grp.equipamentos.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.equipamentos.dominio.DistribuicaoLicenca;
import br.gov.sp.defensoria.grp.equipamentos.dominio.Licenca;
import br.gov.sp.defensoria.grp.equipamentos.infra.LicencaRepository;
import br.gov.sp.defensoria.grp.unidades.UnidadesDaDefensoria;
import java.time.LocalDate;
import java.util.function.BiConsumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Licenças de software contratadas e com quem está cada uma. */
@Service
@Transactional
public class LicencasService {

    private final LicencaRepository licencas;
    private final UnidadesDaDefensoria unidades;
    private final ListasDoSistema listas;
    private final RegrasDoSistema regras;

    LicencasService(LicencaRepository licencas, UnidadesDaDefensoria unidades, ListasDoSistema listas, RegrasDoSistema regras) {
        this.licencas = licencas;
        this.unidades = unidades;
        this.listas = listas;
        this.regras = regras;
    }

    @Transactional(readOnly = true)
    public Licenca licenca(Long id) {
        return licencas.findById(id).orElseThrow(LicencasService::naoEncontrada);
    }

    private Licenca travar(Long id) {
        return licencas.travar(id).orElseThrow(LicencasService::naoEncontrada);
    }

    public Licenca incluir(Licenca.Dados d) {
        exigirTipo(d, null);
        return licencas.save(new Licenca(d, aceitaAcimaDoSaldo()));
    }

    public Licenca alterar(Long id, Licenca.Dados d) {
        Licenca l = travar(id);
        exigirTipo(d, l.getTipo());
        l.alterar(d, aceitaAcimaDoSaldo());
        return l;
    }

    private void exigirTipo(Licenca.Dados d, String anterior) {
        listas.exigir(ListaSistema.LICENCA_TIPO, d.tipo(), anterior, d.inicio(), "Escolha o tipo da licença na lista.");
    }

    private boolean aceitaAcimaDoSaldo() {
        return RegraSistema.ACEITA.equals(regras.valor(RegraSistema.LICENCA_ACIMA_DO_SALDO, LocalDate.now()));
    }

    public void excluir(Long id) {
        Licenca l = travar(id);
        if (!l.getDistribuicoes().isEmpty()) {
            throw new RegraNegocioException("A licença já foi distribuída e tem histórico. Exclua as entregas feitas por engano antes.");
        }
        licencas.delete(l);
    }

    public Licenca distribuir(Long id, DistribuicaoLicenca.Dados d) {
        Licenca l = travar(id);
        unidades.exigirUnidade(d.unidadeId(), null);
        l.distribuir(d, aceitaAcimaDoSaldo());
        licencas.flush();
        return l;
    }

    public Licenca alterarDistribuicao(Long distribuicaoId, DistribuicaoLicenca.Dados d) {
        return na(distribuicaoId, (l, x) -> {
            unidades.exigirUnidade(d.unidadeId(), x.getUnidadeId());
            l.alterarDistribuicao(x, d, aceitaAcimaDoSaldo());
        });
    }

    public Licenca retirar(Long distribuicaoId, DistribuicaoLicenca.Retirada r) {
        return na(distribuicaoId, (l, x) -> x.retirar(r));
    }

    public Licenca cancelarRetirada(Long distribuicaoId) {
        return na(distribuicaoId, (l, x) -> l.cancelarRetirada(x, aceitaAcimaDoSaldo()));
    }

    /** Só para entrega registrada por engano; a que terminou é retirada, para manter o histórico. */
    public Licenca excluirDistribuicao(Long distribuicaoId) {
        return na(distribuicaoId, (l, x) -> l.getDistribuicoes().remove(x));
    }

    private Licenca na(Long distribuicaoId, BiConsumer<Licenca, DistribuicaoLicenca> acao) {
        Licenca l = travar(licencas.daDistribuicao(distribuicaoId).orElseThrow(LicencasService::entregaNaoEncontrada));
        acao.accept(l, l.getDistribuicoes().stream().filter(x -> x.getId().equals(distribuicaoId)).findFirst()
                .orElseThrow(LicencasService::entregaNaoEncontrada));
        licencas.flush();
        return l;
    }

    private static RecursoNaoEncontradoException naoEncontrada() {
        return new RecursoNaoEncontradoException("Licença não encontrada.");
    }

    private static RecursoNaoEncontradoException entregaNaoEncontrada() {
        return new RecursoNaoEncontradoException("Entrega não encontrada.");
    }
}

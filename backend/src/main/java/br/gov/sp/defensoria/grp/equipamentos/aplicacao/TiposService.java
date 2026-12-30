package br.gov.sp.defensoria.grp.equipamentos.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.equipamentos.dominio.CampoEquipamento;
import br.gov.sp.defensoria.grp.equipamentos.dominio.TipoEquipamento;
import br.gov.sp.defensoria.grp.equipamentos.dominio.VigenciaCampo;
import br.gov.sp.defensoria.grp.equipamentos.dominio.VigenciaTipo;
import br.gov.sp.defensoria.grp.equipamentos.infra.AparelhoRepository;
import br.gov.sp.defensoria.grp.equipamentos.infra.TipoEquipamentoRepository;
import java.time.LocalDate;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tipos de equipamento e os campos de cada um (Tabelas), com início, fim e histórico das mudanças. */
@Service
@Transactional
public class TiposService {

    private final TipoEquipamentoRepository tipos;
    private final AparelhoRepository aparelhos;

    TiposService(TipoEquipamentoRepository tipos, AparelhoRepository aparelhos) {
        this.tipos = tipos;
        this.aparelhos = aparelhos;
    }

    public TipoEquipamento incluir(VigenciaTipo.Dados d, LocalDate inicio, String motivo) {
        TipoEquipamento t = new TipoEquipamento(d, inicio, motivo);
        exigirNomeLivre(null, d, inicio);
        return tipos.saveAndFlush(t);
    }

    public TipoEquipamento mudar(Long id, VigenciaTipo.Dados d, LocalDate inicio, String motivo) {
        return noTipo(id, t -> {
            t.mudar(d, inicio, motivo);
            exigirNomeLivre(id, d, inicio);
        });
    }

    private void exigirNomeLivre(Long id, VigenciaTipo.Dados d, LocalDate inicio) {
        if (tipos.findAll().stream().filter(o -> !Objects.equals(o.getId(), id))
                .anyMatch(o -> Stream.of(d.nome(), d.plural()).anyMatch(n -> o.temNome(n, inicio)))) {
            throw new RegraNegocioException("Já existe um tipo de equipamento com esse nome.");
        }
    }

    public TipoEquipamento encerrar(Long id, LocalDate aPartirDe, String motivo) {
        return noTipo(id, t -> t.encerrar(aPartirDe, motivo));
    }

    public TipoEquipamento cancelarMarcada(Long id) {
        return noTipo(id, TipoEquipamento::cancelarMarcada);
    }

    /** Só para tipo criado por engano. */
    public void excluir(Long id) {
        TipoEquipamento t = travar(id);
        if (aparelhos.tiposComEquipamento().contains(id)) {
            throw new RegraNegocioException("Já há equipamentos deste tipo. Para ele sair do menu, encerre o uso.");
        }
        tipos.delete(t);
    }

    // ---------- Campos ----------

    public TipoEquipamento incluirCampo(Long tipoId, CampoEquipamento.Formato formato, VigenciaCampo.Dados d, LocalDate inicio, String motivo) {
        return noTipo(tipoId, t -> t.incluirCampo(formato, d, inicio, motivo));
    }

    public TipoEquipamento mudarCampo(Long campoId, VigenciaCampo.Dados d, LocalDate inicio, String motivo) {
        return noCampo(campoId, (t, c) -> t.mudarCampo(c, d, inicio, motivo));
    }

    public TipoEquipamento encerrarCampo(Long campoId, LocalDate aPartirDe, String motivo) {
        return noCampo(campoId, (t, c) -> c.encerrar(aPartirDe, motivo));
    }

    public TipoEquipamento cancelarCampoMarcado(Long campoId) {
        return noCampo(campoId, (t, c) -> c.cancelarMarcada());
    }

    /** Só para campo criado por engano. */
    public void excluirCampo(Long campoId) {
        noCampo(campoId, (t, c) -> {
            if (aparelhos.camposPreenchidos().contains(campoId)) {
                throw new RegraNegocioException("Este campo já foi preenchido em algum equipamento. Para ele sair da tela, encerre o uso.");
            }
            t.getCampos().remove(c);
        });
    }

    private TipoEquipamento noTipo(Long id, Consumer<TipoEquipamento> acao) {
        TipoEquipamento t = travar(id);
        acao.accept(t);
        // os períodos novos já saem na resposta com quem registrou
        tipos.flush();
        return t;
    }

    private TipoEquipamento noCampo(Long campoId, BiConsumer<TipoEquipamento, CampoEquipamento> acao) {
        Long tipoId = tipos.doCampo(campoId).orElseThrow(() -> new RecursoNaoEncontradoException("Campo não encontrado."));
        return noTipo(tipoId, t -> acao.accept(t, t.getCampos().stream().filter(c -> campoId.equals(c.getId())).findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Campo não encontrado."))));
    }

    private TipoEquipamento travar(Long id) {
        return tipos.travar(id).orElseThrow(() -> new RecursoNaoEncontradoException("Tipo de equipamento não encontrado."));
    }
}

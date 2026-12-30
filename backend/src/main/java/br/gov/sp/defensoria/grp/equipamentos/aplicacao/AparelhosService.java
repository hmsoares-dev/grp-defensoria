package br.gov.sp.defensoria.grp.equipamentos.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.acesso.Usuario;
import br.gov.sp.defensoria.grp.comum.acesso.UsuariosDoGrp;
import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.equipamentos.dominio.Aparelho;
import br.gov.sp.defensoria.grp.equipamentos.dominio.EntregaAparelho;
import br.gov.sp.defensoria.grp.equipamentos.dominio.EnvioTermo;
import br.gov.sp.defensoria.grp.equipamentos.dominio.SituacaoAparelho;
import br.gov.sp.defensoria.grp.equipamentos.dominio.TipoEquipamento;
import br.gov.sp.defensoria.grp.equipamentos.dominio.VigenciaCampo;
import br.gov.sp.defensoria.grp.equipamentos.infra.AparelhoRepository;
import br.gov.sp.defensoria.grp.equipamentos.infra.TipoEquipamentoRepository;
import br.gov.sp.defensoria.grp.unidades.UnidadesDaDefensoria;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Equipamentos: cadastro, entregas, devoluções, termos e envio para assinatura. */
@Service
@Transactional
public class AparelhosService {

    /** Termo pronto para baixar. */
    public record Termo(String nome, byte[] conteudo) {
    }

    private final AparelhoRepository aparelhos;
    private final UnidadesDaDefensoria unidades;
    private final ListasDoSistema listas;
    private final RegrasDoSistema regras;
    private final Termos termos;
    private final TipoEquipamentoRepository tipos;
    private final UsuariosDoGrp usuarios;

    AparelhosService(AparelhoRepository aparelhos, UnidadesDaDefensoria unidades, ListasDoSistema listas, RegrasDoSistema regras,
                     Termos termos, TipoEquipamentoRepository tipos, UsuariosDoGrp usuarios) {
        this.aparelhos = aparelhos;
        this.unidades = unidades;
        this.listas = listas;
        this.regras = regras;
        this.termos = termos;
        this.tipos = tipos;
        this.usuarios = usuarios;
    }

    @Transactional(readOnly = true)
    public Aparelho aparelho(Long id) {
        return aparelhos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Equipamento não encontrado."));
    }

    private Aparelho travar(Long id) {
        return aparelhos.travar(id).orElseThrow(() -> new RecursoNaoEncontradoException("Equipamento não encontrado."));
    }

    public Aparelho incluir(Aparelho.Dados d) {
        exigirOperadora(d, null);
        TipoEquipamento tipo = (d.tipoId() == null ? Optional.<TipoEquipamento>empty() : tipos.findById(d.tipoId()))
                .orElseThrow(() -> new RegraNegocioException("Informe o tipo de equipamento."));
        Aparelho a = new Aparelho(tipo, d, confereImei());
        conferirRepetidos(a);
        return aparelhos.save(a);
    }

    public Aparelho alterar(Long id, Aparelho.Dados d) {
        Aparelho a = travar(id);
        exigirOperadora(d, a.getOperadora());
        a.alterar(d, confereImei());
        conferirRepetidos(a);
        a.entregaAberta().ifPresent(e -> refazerNaoAssinados(e, e.getSei(), e.getSeiDevolucao()));
        return a;
    }

    private boolean confereImei() {
        return RegraSistema.EXIGE.equals(regras.valor(RegraSistema.EQUIPAMENTO_CONFERE_IMEI, LocalDate.now()));
    }

    private void exigirOperadora(Aparelho.Dados d, String anterior) {
        if (d.operadora() != null && !d.operadora().isBlank()) {
            listas.exigir(ListaSistema.EQUIPAMENTO_OPERADORA, d.operadora(), anterior, null, "Escolha a operadora na lista.");
        }
    }

    /** IMEI de outro equipamento, valor que não pode repetir no tipo ou linha que ainda está em outro. */
    private void conferirRepetidos(Aparelho a) {
        aparelhos.comImei(Stream.of(a.getImei(), a.getImei2()).filter(Objects::nonNull).toList()).stream()
                .filter(o -> !Objects.equals(o.getId(), a.getId())).findFirst().ifPresent(o -> {
                    throw new RegraNegocioException("Já existe um equipamento com esse IMEI: " + o.nomeCompleto() + ".");
                });
        a.getValores().forEach((campo, valor) -> campo.em(LocalDate.now()).filter(VigenciaCampo::isUnico).ifPresent(r ->
                aparelhos.comValor(campo.getId(), valor).stream().filter(o -> !Objects.equals(o.getId(), a.getId())).findFirst().ifPresent(o -> {
                    throw new RegraNegocioException(r.getNome() + " " + campo.exibir(valor) + " já está em outro equipamento: " + o.nomeCompleto() + ".");
                })));
        if (a.getLinha() != null && a.getSituacao().ocupaLinha()) {
            aparelhos.findByLinha(a.getLinha()).stream()
                    .filter(o -> !Objects.equals(o.getId(), a.getId()) && o.getSituacao().ocupaLinha()).findFirst().ifPresent(o -> {
                        throw new RegraNegocioException("A linha " + Termos.linha(a.getLinha()) + " está em outro equipamento: "
                                + o.nomeCompleto() + ". Tire a linha de lá antes.");
                    });
        }
    }

    public Aparelho mudarSituacao(Long id, SituacaoAparelho nova, String motivo) {
        Aparelho a = travar(id);
        a.mudarSituacao(nova, motivo);
        conferirRepetidos(a);
        return a;
    }

    public void excluir(Long id) {
        Aparelho a = travar(id);
        if (!a.getEntregas().isEmpty()) {
            throw new RegraNegocioException("O equipamento já foi entregue e tem histórico. Para tirá-lo de uso, mude a situação para baixado.");
        }
        aparelhos.delete(a);
    }

    // ---------- Entregas ----------

    public Aparelho entregar(Long id, EntregaAparelho.Dados d) {
        Aparelho a = travar(id);
        unidades.exigirUnidade(d.unidadeId(), null);
        termos.refazerRecebimento(a.entregar(d));
        // a entrega já entra na resposta com o número e com quem registrou
        aparelhos.flush();
        return a;
    }

    public Aparelho alterarEntrega(Long entregaId, EntregaAparelho.Dados d) {
        return naEntrega(entregaId, (a, e) -> {
            unidades.exigirUnidade(d.unidadeId(), e.getUnidadeId());
            String sei = e.getSei();
            String seiDevolucao = e.getSeiDevolucao();
            a.alterarEntrega(e, d);
            refazerNaoAssinados(e, sei, seiDevolucao);
        });
    }

    /** O termo assinado, no GRP ou com número do SEI, fica como estava antes desta gravação. */
    private void refazerNaoAssinados(EntregaAparelho e, String seiAntes, String seiDevolucaoAntes) {
        if (seiAntes == null) {
            refazer(e, EnvioTermo.Termo.RECEBIMENTO);
        }
        if (seiDevolucaoAntes == null) {
            refazer(e, EnvioTermo.Termo.DEVOLUCAO);
        }
    }

    private void refazer(EntregaAparelho e, EnvioTermo.Termo termo) {
        EnvioTermo envio = e.envio(termo).orElse(null);
        if (envio != null && envio.getSituacao() == EnvioTermo.Situacao.ASSINADO) {
            return;
        }
        if (termo == EnvioTermo.Termo.RECEBIMENTO) {
            termos.refazerRecebimento(e);
        } else {
            termos.refazerDevolucao(e);
        }
        if (envio != null && envio.getSituacao() == EnvioTermo.Situacao.AGUARDANDO && !envio.getTexto().equals(e.texto(termo))) {
            throw new RegraNegocioException("O " + termo.nome().toLowerCase() + " está com " + envio.getNome()
                    + " para assinar, e esta mudança altera o texto. Cancele o envio antes.");
        }
    }

    public Aparelho devolver(Long entregaId, EntregaAparelho.Devolucao d, SituacaoAparelho destino) {
        return naEntrega(entregaId, (a, e) -> {
            a.encerrarEntrega(e, d, destino);
            termos.refazerDevolucao(e);
        });
    }

    public Aparelho alterarDevolucao(Long entregaId, EntregaAparelho.Devolucao d) {
        return naEntrega(entregaId, (a, e) -> {
            String sei = e.getSeiDevolucao();
            a.alterarDevolucao(e, d);
            if (sei == null) {
                refazer(e, EnvioTermo.Termo.DEVOLUCAO);
            }
        });
    }

    public Aparelho cancelarDevolucao(Long entregaId) {
        return naEntrega(entregaId, (a, e) -> {
            a.cancelarDevolucao(e);
            conferirRepetidos(a);
        });
    }

    public Aparelho excluirEntrega(Long entregaId) {
        return naEntrega(entregaId, Aparelho::excluirEntrega);
    }

    private Aparelho naEntrega(Long entregaId, BiConsumer<Aparelho, EntregaAparelho> acao) {
        Aparelho a = travar(aparelhos.daEntrega(entregaId).orElseThrow(AparelhosService::entregaNaoEncontrada));
        acao.accept(a, a.getEntregas().stream().filter(e -> e.getId().equals(entregaId)).findFirst()
                .orElseThrow(AparelhosService::entregaNaoEncontrada));
        aparelhos.flush();
        return a;
    }

    private static RecursoNaoEncontradoException entregaNaoEncontrada() {
        return new RecursoNaoEncontradoException("Entrega não encontrada.");
    }

    // ---------- Assinatura ----------

    /** Manda o termo para a pessoa assinar no GRP. Quem ainda não está em Perfis > Usuários também pode receber. */
    public Aparelho enviar(Long entregaId, EnvioTermo.Termo termo, String login) {
        return naEntrega(entregaId, (a, e) -> {
            LocalDate data = e.dataDo(termo);
            if (data != null && RegraSistema.ASSINATURA_SEI.equals(regras.valor(RegraSistema.EQUIPAMENTO_ASSINATURA, data))) {
                throw new RegraNegocioException("Pela regra em Tabelas, este termo é assinado só no SEI.");
            }
            if (e.sei(termo) != null) {
                throw new RegraNegocioException("Este termo já tem o número do SEI.");
            }
            String l = EnvioTermo.normalizarLogin(login);
            Optional<Usuario> usuario = usuarios.doLogin(l);
            if (usuario.filter(u -> !u.isAtivo()).isPresent()) {
                throw new RegraNegocioException("O usuário " + l + " está inativo no GRP e não conseguiria assinar.");
            }
            String nome = termo == EnvioTermo.Termo.DEVOLUCAO && e.getRecebedor() != null ? e.getRecebedor() : e.getResponsavel();
            e.enviar(termo, l, usuario.map(Usuario::getNome).orElse(nome));
        });
    }

    public Aparelho cancelarEnvio(Long entregaId, EnvioTermo.Termo termo, String quem, String motivo) {
        return naEntrega(entregaId, (a, e) -> e.cancelarEnvio(termo, quem, motivo));
    }

    /** Termos enviados para quem está usando o GRP. No computador sem login, os de todos. */
    @Transactional(readOnly = true)
    public List<EnvioTermo> meusTermos(EnvioTermo.Quem quem) {
        return !quem.comLogin() ? aparelhos.enviosDeTodos() : ativo(quem) ? aparelhos.enviosPara(quem.login().toLowerCase(Locale.ROOT)) : List.of();
    }

    public EnvioTermo assinar(Long envioId, EnvioTermo.Quem quem) {
        EnvioTermo x = meuTermo(envioId, quem);
        x.assinar(quem);
        return x;
    }

    public EnvioTermo recusar(Long envioId, EnvioTermo.Quem quem, String motivo) {
        EnvioTermo x = meuTermo(envioId, quem);
        x.recusar(quem, motivo);
        return x;
    }

    /** Segura o equipamento, para a assinatura não cruzar com o cancelamento do envio. */
    private EnvioTermo meuTermo(Long envioId, EnvioTermo.Quem quem) {
        travar(aparelhos.doEnvio(envioId).orElseThrow(AparelhosService::termoNaoEncontrado));
        return exigirMeu(envioId, quem);
    }

    /** O termo dos outros responde como se não existisse. */
    private EnvioTermo exigirMeu(Long envioId, EnvioTermo.Quem quem) {
        return aparelhos.envio(envioId)
                .filter(x -> !quem.comLogin() || x.getLogin().equalsIgnoreCase(quem.login()) && ativo(quem))
                .orElseThrow(AparelhosService::termoNaoEncontrado);
    }

    private boolean ativo(EnvioTermo.Quem quem) {
        return usuarios.doLogin(quem.login()).map(Usuario::isAtivo).orElse(true);
    }

    private static RecursoNaoEncontradoException termoNaoEncontrado() {
        return new RecursoNaoEncontradoException("Termo não encontrado.");
    }

    // ---------- Word ----------

    @Transactional(readOnly = true)
    public Termo termo(Long entregaId, EnvioTermo.Termo termo) {
        EntregaAparelho e = aparelhos.entrega(entregaId).orElseThrow(AparelhosService::entregaNaoEncontrada);
        if (e.texto(termo) == null) {
            throw new RecursoNaoEncontradoException("Esta entrega não tem termo de devolução.");
        }
        return e.envio(termo).filter(x -> x.getSituacao() == EnvioTermo.Situacao.ASSINADO).map(AparelhosService::word)
                .orElseGet(() -> word(termo, e.getResponsavel(), e.texto(termo)));
    }

    @Transactional(readOnly = true)
    public Termo meuWord(Long envioId, EnvioTermo.Quem quem) {
        return word(exigirMeu(envioId, quem));
    }

    private static Termo word(EnvioTermo x) {
        return word(x.getTermo(), x.getEntrega().getResponsavel(),
                x.getSituacao() == EnvioTermo.Situacao.ASSINADO ? x.getTexto() + "\n\n" + x.textoDaAssinatura() : x.getTexto());
    }

    private static Termo word(EnvioTermo.Termo termo, String responsavel, String texto) {
        return new Termo(termo.nome() + " - " + responsavel.replaceAll("[\\\\/:*?\"<>|]", " ") + ".docx", Termos.docx(texto));
    }
}

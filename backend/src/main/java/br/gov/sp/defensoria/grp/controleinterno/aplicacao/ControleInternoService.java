package br.gov.sp.defensoria.grp.controleinterno.aplicacao;

import br.gov.sp.defensoria.grp.comum.ArquivoRecebido;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.regras.DiasUteis;
import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.controleinterno.dominio.ArquivoTce;
import br.gov.sp.defensoria.grp.controleinterno.dominio.EspecieRegistro;
import br.gov.sp.defensoria.grp.controleinterno.dominio.ProcessoTce;
import br.gov.sp.defensoria.grp.controleinterno.dominio.Providencia;
import br.gov.sp.defensoria.grp.controleinterno.dominio.RegistroTce;
import br.gov.sp.defensoria.grp.controleinterno.dominio.SituacaoRegistro;
import br.gov.sp.defensoria.grp.controleinterno.infra.ArquivoTceRepository;
import br.gov.sp.defensoria.grp.controleinterno.infra.PrestacaoContasRepository;
import br.gov.sp.defensoria.grp.controleinterno.infra.ProcessoTceRepository;
import br.gov.sp.defensoria.grp.controleinterno.infra.RegistroTceRepository;
import br.gov.sp.defensoria.grp.unidades.UnidadesDaDefensoria;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Processos do TCE-SP, apontamentos, pedidos extraordinários e os arquivos de todo o módulo. */
@Service
@Transactional
public class ControleInternoService {

    private final ProcessoTceRepository processos;
    private final RegistroTceRepository registros;
    private final PrestacaoContasRepository prestacoes;
    private final ArquivoTceRepository arquivos;
    private final UnidadesDaDefensoria unidades;
    private final ListasDoSistema listas;
    private final RegrasDoSistema regras;
    private final DiasUteis diasUteis;

    ControleInternoService(ProcessoTceRepository processos, RegistroTceRepository registros, PrestacaoContasRepository prestacoes,
                           ArquivoTceRepository arquivos, UnidadesDaDefensoria unidades, ListasDoSistema listas,
                           RegrasDoSistema regras, DiasUteis diasUteis) {
        this.processos = processos;
        this.registros = registros;
        this.prestacoes = prestacoes;
        this.arquivos = arquivos;
        this.unidades = unidades;
        this.listas = listas;
        this.regras = regras;
        this.diasUteis = diasUteis;
    }

    // ---------- Processos ----------

    @Transactional(readOnly = true)
    public ProcessoTce processo(Long id) {
        return processos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Processo não encontrado."));
    }

    public ProcessoTce incluirProcesso(ProcessoTce.Dados d) {
        conferir(null, d);
        return processos.save(new ProcessoTce(d));
    }

    public ProcessoTce alterarProcesso(Long id, ProcessoTce.Dados d) {
        ProcessoTce p = processo(id);
        conferir(p, d);
        p.alterar(d);
        return p;
    }

    private void conferir(ProcessoTce p, ProcessoTce.Dados d) {
        String numero = ProcessoTce.normalizarNumero(d.numero());
        processos.findByNumero(numero).filter(o -> p == null || !o.getId().equals(p.getId())).ifPresent(o -> {
            throw new RegraNegocioException("O processo " + numero + " já está cadastrado.");
        });
        listas.exigir(ListaSistema.TCE_TIPO_PROCESSO, d.tipo(), p == null ? null : p.getTipo(), null, "Escolha o tipo do processo na lista.");
        if (d.resultado() != null && !d.resultado().isBlank()) {
            listas.exigir(ListaSistema.TCE_RESULTADO, d.resultado(), p == null ? null : p.getResultado(), d.dataDecisao(),
                    "Escolha o resultado na lista.");
        }
    }

    public void excluirProcesso(Long id) {
        ProcessoTce p = processo(id);
        if (registros.existsByProcessoId(id) || prestacoes.existsByProcessoId(id)) {
            throw new RegraNegocioException("O processo tem apontamentos, pedidos ou prestação de contas. Exclua-os ou mude o processo deles antes.");
        }
        processos.delete(p);
    }

    // ---------- Apontamentos e pedidos ----------

    @Transactional(readOnly = true)
    public RegistroTce registro(Long id) {
        return registros.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Registro não encontrado."));
    }

    /** Fim do prazo, pela regra em vigor no dia da ciência ou do recebimento. */
    @Transactional(readOnly = true)
    public LocalDate prazoSugerido(LocalDate ciencia) {
        return diasUteis.somar(ciencia, regras.inteiro(RegraSistema.TCE_PRAZO_RESPOSTA, ciencia));
    }

    public RegistroTce incluir(EspecieRegistro especie, RegistroTce.Dados d) {
        if (especie == null) {
            throw new RegraNegocioException("Informe se é apontamento ou pedido.");
        }
        conferir(especie, null, d);
        return registros.save(new RegistroTce(especie, d.processoId() == null ? null : processo(d.processoId()), d));
    }

    public RegistroTce alterar(Long id, RegistroTce.Dados d) {
        RegistroTce r = registro(id);
        conferir(r.getEspecie(), r, d);
        r.alterar(d.processoId() == null ? null : processo(d.processoId()), d);
        return r;
    }

    private void conferir(EspecieRegistro especie, RegistroTce r, RegistroTce.Dados d) {
        LocalDate fato = d.dataDocumento();
        if (especie == EspecieRegistro.APONTAMENTO) {
            listas.exigir(ListaSistema.TCE_TIPO_APONTAMENTO, d.tipo(), r == null ? null : r.getTipo(), fato, "Escolha o tipo do apontamento na lista.");
            listas.exigir(ListaSistema.TCE_ORIGEM, d.documento(), r == null ? null : r.getDocumento(), fato, "Escolha em que documento o apontamento está.");
            conferirAnterior(r, d.anteriorId());
        } else {
            listas.exigir(ListaSistema.TCE_TIPO_PEDIDO, d.tipo(), r == null ? null : r.getTipo(), fato, "Escolha o tipo do pedido na lista.");
            listas.exigir(ListaSistema.TCE_ORGAO, d.orgao(), r == null ? null : r.getOrgao(), fato, "Escolha quem fez o pedido na lista.");
        }
        listas.exigir(ListaSistema.TCE_ASSUNTO, d.assunto(), r == null ? null : r.getAssunto(), fato, "Escolha o assunto na lista.");
        unidades.exigirUnidade(d.unidadeId(), r == null ? null : r.getUnidadeId());
    }

    /** O apontamento repetido precisa existir, e a corrente de repetições não pode voltar para o próprio. */
    private void conferirAnterior(RegistroTce r, Long anteriorId) {
        Long id = anteriorId;
        while (id != null) {
            if (r != null && id.equals(r.getId())) {
                throw new RegraNegocioException("Um apontamento não pode repetir a si mesmo nem outro que já o repete.");
            }
            RegistroTce anterior = registros.findById(id).filter(RegistroTce::apontamento)
                    .orElseThrow(() -> new RegraNegocioException("Escolha na lista o apontamento anterior."));
            id = anterior.getAnteriorId();
        }
    }

    public RegistroTce mudarSituacao(Long id, SituacaoRegistro nova, LocalDate data, String observacao) {
        RegistroTce r = registro(id);
        r.mudarSituacao(nova, data, observacao, RegraSistema.EXIGE.equals(regras.valor(RegraSistema.TCE_PROVIDENCIA, LocalDate.now())));
        return r;
    }

    /** Para cadastro feito por engano; o resolvido é encerrado, para manter o histórico. */
    public void excluir(Long id) {
        RegistroTce r = registro(id);
        if (registros.existsByAnteriorId(id)) {
            throw new RegraNegocioException("Outro apontamento repete este. Desfaça a ligação antes de excluir.");
        }
        registros.delete(r);
    }

    public RegistroTce incluirProvidencia(Long id, Providencia.Dados d) {
        RegistroTce r = registro(id);
        r.incluirProvidencia(d);
        // já entra na resposta com o id
        registros.flush();
        return r;
    }

    public RegistroTce alterarProvidencia(Long id, Long providenciaId, Providencia.Dados d) {
        RegistroTce r = registro(id);
        providencia(r, providenciaId).alterar(d);
        return r;
    }

    public RegistroTce excluirProvidencia(Long id, Long providenciaId) {
        RegistroTce r = registro(id);
        r.excluirProvidencia(providencia(r, providenciaId));
        return r;
    }

    private static Providencia providencia(RegistroTce r, Long id) {
        return r.getProvidencias().stream().filter(p -> p.getId().equals(id)).findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Providência não encontrada."));
    }

    // ---------- Arquivos ----------

    public void incluirArquivo(ArquivoTce.Dono dono, Long donoId, String titulo, String nome, byte[] conteudo) {
        switch (dono) {
            case PROCESSO -> processo(donoId);
            case REGISTRO -> registro(donoId);
            // depois do envio ainda se junta o recibo ou o protocolo
            case ITEM -> prestacoes.doItem(donoId).orElseThrow(() -> new RecursoNaoEncontradoException("Documento não encontrado."));
        }
        regras.conferirTamanho(RegraSistema.ARQUIVO_CONTROLE_INTERNO, conteudo);
        arquivos.save(new ArquivoTce(dono, donoId, titulo, ArquivoRecebido.conferir(nome, conteudo)));
    }

    @Transactional(readOnly = true)
    public ArquivoTce arquivo(Long id) {
        return arquivos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Arquivo não encontrado."));
    }

    public void excluirArquivo(Long id) {
        ArquivoTce a = arquivo(id);
        if (a.getItemId() != null) {
            prestacoes.doItem(a.getItemId()).orElseThrow().exigirEmPreparacao();
        }
        arquivos.delete(a);
    }
}

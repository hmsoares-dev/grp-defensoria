package br.gov.sp.defensoria.grp.contratos.fiscalizacao;

import br.gov.sp.defensoria.grp.comum.Liberacao;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Trava;
import br.gov.sp.defensoria.grp.comum.acesso.Area;
import br.gov.sp.defensoria.grp.contratos.dominio.Contrato;
import br.gov.sp.defensoria.grp.contratos.dominio.DespesaSemContrato;
import br.gov.sp.defensoria.grp.contratos.infra.AditivoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.AnexoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.ContratoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.DespesaSemContratoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.EmpenhoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.ResponsavelRepository;
import br.gov.sp.defensoria.grp.contratos.infra.TravaExecucao;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exclusão definitiva de um contrato ou de uma despesa sem contrato, com tudo o que está dentro dele. Só o
 * Administrador Geral, com justificativa, e só sem empenho e sem ligação com ata, obra ou imóvel.
 */
@RestController
@RequestMapping("/api/v1")
class ExclusaoController {

    private static final String RECUSA = "Só o Administrador Geral exclui ";
    private static final String CONSEQUENCIA = " será excluído de vez. Não dá para desfazer; "
            + "o cadastro fica descrito na Auditoria, mas os arquivos anexados não.";

    private final ContratoRepository contratos;
    private final DespesaSemContratoRepository despesas;
    private final EmpenhoRepository empenhos;
    private final AditivoRepository aditivos;
    private final ResponsavelRepository responsaveis;
    private final AnexoRepository anexos;
    private final OcorrenciaRepository ocorrencias;
    private final IndicadorImrRepository indicadores;
    private final AtesteRepository atestes;
    private final ProcessoSancionatorioRepository processos;
    private final TravaExecucao trava;

    ExclusaoController(ContratoRepository contratos, DespesaSemContratoRepository despesas, EmpenhoRepository empenhos,
                       AditivoRepository aditivos, ResponsavelRepository responsaveis, AnexoRepository anexos,
                       OcorrenciaRepository ocorrencias, IndicadorImrRepository indicadores, AtesteRepository atestes,
                       ProcessoSancionatorioRepository processos, TravaExecucao trava) {
        this.contratos = contratos;
        this.despesas = despesas;
        this.empenhos = empenhos;
        this.aditivos = aditivos;
        this.responsaveis = responsaveis;
        this.anexos = anexos;
        this.ocorrencias = ocorrencias;
        this.indicadores = indicadores;
        this.atestes = atestes;
        this.processos = processos;
        this.trava = trava;
    }

    @DeleteMapping("/contratos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirContrato(@PathVariable Long id) {
        trava.doContrato(id);
        Contrato c = contratos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Contrato não encontrado."));
        Liberacao.exigir(Trava.EXCLUSAO_CONTRATO, Area.CONTRATOS, RECUSA + "contrato.",
                "O contrato " + c.numeroFormatado() + ", com aditivos, gestores e fiscais, ocorrências, atestes, sanções e anexos,"
                        + CONSEQUENCIA);
        exigirSemEmpenho(empenhos.findAllByContratoIdOrderByAnoAscNumeroAsc(id).isEmpty());
        atestes.deleteAll(atestes.findAllByContratoIdOrderByCompetenciaDescIdDesc(id));
        atestes.flush();
        ocorrencias.deleteAll(ocorrencias.findAllByContratoIdOrderByNumeroDesc(id));
        ocorrencias.flush();
        processos.deleteAll(processos.findAllByContratoIdOrderByDataAberturaDescIdDesc(id));
        indicadores.deleteAll(indicadores.findAllByContratoIdOrderByIdAsc(id));
        responsaveis.deleteAll(responsaveis.findAllByContratoIdOrderByPapelAscNomeAsc(id));
        aditivos.deleteAll(aditivos.findAllByContratoIdOrderByCriadoEmAscIdAsc(id));
        anexos.deleteAll(anexos.findAllByContratoIdOrderByCriadoEmDesc(id));
        contratos.delete(c);
        gravar();
    }

    @DeleteMapping("/despesas-sem-contrato/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirDespesa(@PathVariable Long id) {
        trava.daDespesa(id);
        DespesaSemContrato d = despesas.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Despesa sem contrato não encontrada."));
        Liberacao.exigir(Trava.EXCLUSAO_CONTRATO, Area.DESPESAS, RECUSA + "despesa sem contrato.",
                "O cadastro da despesa do processo " + d.getProcessoAdministrativo() + ", com atestes e anexos," + CONSEQUENCIA);
        exigirSemEmpenho(empenhos.findAllByDespesaIdOrderByAnoAscNumeroAsc(id).isEmpty());
        atestes.deleteAll(atestes.findAllByDespesaIdOrderByCompetenciaDescIdDesc(id));
        anexos.deleteAll(anexos.findAllByDespesaIdOrderByCriadoEmDesc(id));
        despesas.delete(d);
        gravar();
    }

    private static void exigirSemEmpenho(boolean semEmpenho) {
        if (!semEmpenho) {
            throw new RegraNegocioException("Há empenho em Execução financeira. Exclua os empenhos antes.");
        }
    }

    /** Ata, obra e imóvel ficam em outros módulos: quem avisa que há ligação é o banco. */
    private void gravar() {
        try {
            contratos.flush();
        } catch (DataIntegrityViolationException e) {
            throw new RegraNegocioException("Este cadastro está ligado a uma ata, obra ou imóvel. Desfaça a ligação nesse "
                    + "módulo antes de excluir.");
        }
    }
}

package br.gov.sp.defensoria.grp.portal.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.contratos.FornecedoresParaPortal;
import br.gov.sp.defensoria.grp.contratos.FornecedoresParaPortal.Contrato;
import br.gov.sp.defensoria.grp.contratos.FornecedoresParaPortal.ContratoComEmpresas;
import br.gov.sp.defensoria.grp.portal.aplicacao.EnviosService.Opcao;
import br.gov.sp.defensoria.grp.portal.dominio.DocumentoContrato;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Que tipos de documento cada contrato pede ao fornecedor, por mês de referência, com histórico. Os tipos ficam em Tabelas. */
@Service
@Transactional
public class DocumentosContratoService {

    /** Serve para o que não foi previsto: sempre aparece e nunca é cobrado. */
    private static final String OUTRO = "OUTRO";
    private static final DateTimeFormatter MES = DateTimeFormatter.ofPattern("MM/yyyy");

    private final DocumentoContratoRepository documentos;
    private final FornecedoresParaPortal contratos;
    private final ListasDoSistema listas;

    DocumentosContratoService(DocumentoContratoRepository documentos, FornecedoresParaPortal contratos, ListasDoSistema listas) {
        this.documentos = documentos;
        this.contratos = contratos;
        this.listas = listas;
    }

    /** @param pedido o contrato pede este documento no mês; os outros podem ser juntados, mas não são cobrados */
    public record DocumentoDoMes(String codigo, String nome, boolean pedido) {
    }

    public record PeriodoDto(Long id, String codigo, String nome, YearMonth inicio, YearMonth fim, String incluidoPor, Instant incluidoEm) {
    }

    public record ContratoDocumentosDto(Long id, String numero, String unidadeGestora, String objeto, boolean vigente,
                                        YearMonth inicio, YearMonth fim, List<String> fornecedores, List<PeriodoDto> documentos) {
    }

    /** O que o contrato pede no mês e o "Outro documento"; se nada foi definido, todos os tipos em uso, sem cobrar nenhum. */
    @Transactional(readOnly = true)
    public List<DocumentoDoMes> doMes(Long contratoId, YearMonth mes) {
        Map<String, String> tipos = listas.emUso(ListaSistema.DOCUMENTO_PORTAL, LocalDate.now());
        Set<String> pedidos = documentos.findAllByContratoId(contratoId).stream().filter(d -> d.valeEm(mes))
                .map(DocumentoContrato::getDocumentoCodigo).filter(tipos::containsKey).collect(Collectors.toSet());
        return tipos.entrySet().stream()
                .filter(t -> pedidos.isEmpty() || pedidos.contains(t.getKey()) || t.getKey().equals(OUTRO))
                .map(t -> new DocumentoDoMes(t.getKey(), t.getValue(), pedidos.contains(t.getKey())))
                .sorted(Comparator.comparing(d -> d.codigo().equals(OUTRO)))
                .toList();
    }

    /** Os tipos em uso em Tabelas que um contrato pode pedir. */
    @Transactional(readOnly = true)
    public List<Opcao> tipos() {
        return Opcao.de(listas.emUso(ListaSistema.DOCUMENTO_PORTAL, LocalDate.now())).stream().filter(o -> !o.codigo().equals(OUTRO)).toList();
    }

    @Transactional(readOnly = true)
    public List<ContratoDocumentosDto> listar() {
        Map<Long, List<DocumentoContrato>> porContrato = documentos.findAll().stream()
                .collect(Collectors.groupingBy(DocumentoContrato::getContratoId));
        Map<String, String> nomes = listas.nomes(ListaSistema.DOCUMENTO_PORTAL);
        return contratos.contratosComEmpresas().stream()
                .map(c -> dto(c, porContrato.getOrDefault(c.contrato().id(), List.of()), nomes)).toList();
    }

    /** Passa a pedir os tipos a partir do mês de referência informado. */
    public ContratoDocumentosDto incluir(Long contratoId, Set<String> tipos, YearMonth inicio) {
        ContratoComEmpresas contrato = contrato(contratoId);
        Contrato c = contrato.contrato();
        if (inicio.isBefore(YearMonth.from(c.inicio())) || inicio.isAfter(YearMonth.from(c.fim()))) {
            throw new RegraNegocioException("Escolha um mês dentro da vigência do contrato, de "
                    + c.inicio().format(MES) + " a " + c.fim().format(MES) + ".");
        }
        Map<String, String> emUso = listas.emUso(ListaSistema.DOCUMENTO_PORTAL, LocalDate.now());
        List<DocumentoContrato> atuais = documentos.findAllByContratoId(contratoId);
        for (String tipo : tipos) {
            String nome = emUso.get(tipo);
            if (nome == null || tipo.equals(OUTRO)) {
                throw new RegraNegocioException("Escolha os tipos de documento na lista.");
            }
            if (atuais.stream().anyMatch(d -> d.getDocumentoCodigo().equals(tipo) && d.conflitaDesde(inicio))) {
                throw new RegraNegocioException("O contrato já pede “" + nome + "” nesse período.");
            }
        }
        documentos.saveAllAndFlush(tipos.stream().map(t -> new DocumentoContrato(contratoId, t, inicio)).toList());
        return dto(contrato);
    }

    /** Deixa de pedir a partir do mês informado. O que já foi pedido em meses passados fica no histórico. */
    public ContratoDocumentosDto encerrar(Long id, YearMonth aPartirDe) {
        DocumentoContrato d = documentos.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Documento do contrato não encontrado."));
        if (d.getFim() != null) {
            throw new RegraNegocioException("Este documento já tem fim marcado.");
        }
        if (aPartirDe.isBefore(YearMonth.now())) {
            throw new RegraNegocioException("Escolha o mês atual ou um mês futuro: o que já foi pedido não muda.");
        }
        if (aPartirDe.isAfter(d.getInicio())) {
            d.encerrar(aPartirDe.minusMonths(1));
            documentos.saveAndFlush(d);
        } else {
            // não chegou a valer em nenhum mês passado; a auditoria guarda a inclusão e a retirada
            documentos.delete(d);
            documentos.flush();
        }
        return dto(contrato(d.getContratoId()));
    }

    private ContratoComEmpresas contrato(Long id) {
        return contratos.contratosComEmpresas().stream().filter(c -> c.contrato().id().equals(id)).findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Contrato não encontrado."));
    }

    private ContratoDocumentosDto dto(ContratoComEmpresas c) {
        return dto(c, documentos.findAllByContratoId(c.contrato().id()), listas.nomes(ListaSistema.DOCUMENTO_PORTAL));
    }

    private static ContratoDocumentosDto dto(ContratoComEmpresas ce, List<DocumentoContrato> periodos, Map<String, String> nomes) {
        Contrato c = ce.contrato();
        return new ContratoDocumentosDto(c.id(), c.numero(), c.unidadeGestora(), c.objeto(), c.vigente(),
                YearMonth.from(c.inicio()), YearMonth.from(c.fim()), ce.empresas(),
                periodos.stream().map(d -> new PeriodoDto(d.getId(), d.getDocumentoCodigo(),
                                nomes.getOrDefault(d.getDocumentoCodigo(), d.getDocumentoCodigo()), d.getInicio(), d.getFim(),
                                d.getCriadoPor(), d.getCriadoEm()))
                        .sorted(Comparator.comparing(PeriodoDto::nome).thenComparing(PeriodoDto::inicio, Comparator.reverseOrder()))
                        .toList());
    }
}

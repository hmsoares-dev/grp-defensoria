package br.gov.sp.defensoria.grp.portal.aplicacao;

import br.gov.sp.defensoria.grp.comum.ArquivoRecebido;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.nota.LeitorNotaFiscal;
import br.gov.sp.defensoria.grp.comum.nota.LeitorNotaPdf;
import br.gov.sp.defensoria.grp.comum.nota.NotaFiscal;
import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.contratos.FornecedoresParaPortal;
import br.gov.sp.defensoria.grp.contratos.FornecedoresParaPortal.Contrato;
import br.gov.sp.defensoria.grp.contratos.FornecedoresParaPortal.Fornecedor;
import br.gov.sp.defensoria.grp.contratos.FornecedoresParaPortal.Pagamento;
import br.gov.sp.defensoria.grp.portal.aplicacao.DocumentosContratoService.DocumentoDoMes;
import br.gov.sp.defensoria.grp.portal.dominio.AcessoFornecedor;
import br.gov.sp.defensoria.grp.portal.dominio.ArquivoEnvio;
import br.gov.sp.defensoria.grp.portal.dominio.Envio;
import java.math.BigDecimal;
import java.time.Instant;
import br.gov.sp.defensoria.grp.unidades.UnidadesDaDefensoria;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Notas e demais documentos enviados pelo portal, por contrato e mês: o envio, do lado do fornecedor, e a conferência, do lado da Defensoria. */
@Service
@Transactional
public class EnviosService {

    private static final String NAO_ENCONTRADO = "Envio não encontrado.";

    private final EnvioRepository envios;
    private final ArquivoEnvioRepository arquivos;
    private final AcessoFornecedorRepository acessos;
    private final FornecedoresParaPortal fornecedores;
    private final RegrasDoSistema regras;
    private final ListasDoSistema listas;
    private final DocumentosContratoService documentos;
    private final UnidadesDaDefensoria unidadesDaDefensoria;

    EnviosService(EnvioRepository envios, ArquivoEnvioRepository arquivos, AcessoFornecedorRepository acessos,
            FornecedoresParaPortal fornecedores, RegrasDoSistema regras, ListasDoSistema listas,
            DocumentosContratoService documentos, UnidadesDaDefensoria unidadesDaDefensoria) {
        this.unidadesDaDefensoria = unidadesDaDefensoria;
        this.documentos = documentos;
        this.envios = envios;
        this.arquivos = arquivos;
        this.acessos = acessos;
        this.fornecedores = fornecedores;
        this.regras = regras;
        this.listas = listas;
    }

    public record Opcao(String codigo, String nome) {
        static List<Opcao> de(Map<String, String> emUso) {
            return emUso.entrySet().stream().map(e -> new Opcao(e.getKey(), e.getValue())).toList();
        }
    }

    /** O que a tela de envio precisa saber: as listas e as regras de hoje. */
    public record Formulario(List<Opcao> unidades, String regraDocumentos, boolean exigeTexto,
                             int tamanhoMaximoMb, boolean exigeXml, boolean recusaDivergencia) {
    }

    /** @param meses meses que podem receber envio, do mais novo para o mais antigo */
    public record ContratoDto(Long id, String numero, String unidadeGestora, String objeto, boolean vigente, List<YearMonth> meses) {
    }

    /** O contrato e o mês escolhidos antes de anexar qualquer arquivo. */
    public record Destino(Long contratoId, YearMonth mesReferencia) {
    }

    public record DadosNota(String numero, LocalDate dataEmissao, BigDecimal valorTotal, Set<String> unidades) {
    }

    /** Arquivo como chegou, ainda não conferido. */
    public record Recebido(String nome, byte[] conteudo) {
    }

    public record ArquivoDto(Long id, String nome, long tamanho) {
    }

    /** O que o próprio fornecedor vê. Na nota, "documento" é nulo; nos demais, os dados da nota e o XML são nulos. */
    public record EnvioDto(Long id, String protocolo, Long contratoId, String contrato, YearMonth mesReferencia,
                           String documentoCodigo, String documento, String numeroNota, LocalDate dataEmissao, BigDecimal valorTotal,
                           List<String> unidades, Envio.Situacao situacao, Instant enviadoEm, Instant analisadoEm,
                           String motivoDevolucao, ArquivoDto arquivo, ArquivoDto xml, List<String> divergencias) {
    }

    /** O que a Defensoria vê, com quem enviou e quem conferiu. */
    public record EnvioRecebidoDto(EnvioDto envio, String fornecedor, String documento, String enviadoPor,
                                   String analisadoPor) {
    }

    // ---------- fornecedor ----------

    @Transactional(readOnly = true)
    public Formulario formulario() {
        LocalDate hoje = LocalDate.now();
        return new Formulario(Opcao.de(unidadesDaDefensoria.doPortal(hoje)),
                regras.valor(RegraSistema.PORTAL_DOCUMENTOS, hoje),
                exigeTexto(hoje), regras.inteiro(RegraSistema.ARQUIVO_PORTAL, hoje),
                exigeXml(hoje), recusaDivergencia(hoje));
    }

    private boolean exigeXml(LocalDate hoje) {
        return RegraSistema.OBRIGATORIO.equals(regras.valor(RegraSistema.PORTAL_XML_NOTA, hoje));
    }

    private boolean recusaDivergencia(LocalDate hoje) {
        return RegraSistema.BLOQUEIA.equals(regras.valor(RegraSistema.PORTAL_XML_DIVERGENTE, hoje));
    }

    private boolean exigeTexto(LocalDate hoje) {
        return RegraSistema.EXIGE.equals(regras.valor(RegraSistema.PORTAL_PDF_COM_TEXTO, hoje));
    }

    @Transactional(readOnly = true)
    public List<ContratoDto> contratos(FornecedorLogado quem) {
        YearMonth ultimo = YearMonth.now().plusMonths(1);
        return fornecedores.contratos(quem.fornecedorId()).stream()
                .map(c -> new ContratoDto(c.id(), c.numero(), c.unidadeGestora(), c.objeto(), c.vigente(), meses(c, ultimo)))
                .filter(c -> !c.meses().isEmpty())
                .sorted(Comparator.comparing(ContratoDto::vigente).reversed())
                .toList();
    }

    /** Do início do contrato até o fim, com os aditivos, sem passar do mês que vem. */
    private static List<YearMonth> meses(Contrato c, YearMonth ultimo) {
        YearMonth fim = YearMonth.from(c.fim()).isBefore(ultimo) ? YearMonth.from(c.fim()) : ultimo;
        List<YearMonth> meses = new ArrayList<>();
        for (YearMonth m = fim; !m.isBefore(YearMonth.from(c.inicio())); m = m.minusMonths(1)) {
            meses.add(m);
        }
        return meses;
    }

    public EnvioDto enviarNota(FornecedorLogado quem, Destino destino, DadosNota dados, Recebido pdf, Recebido xml) {
        LocalDate hoje = LocalDate.now();
        Envio.Origem origem = origem(quem, destino);
        Map<String, String> unidades = new HashMap<>(unidadesDaDefensoria.doPortal(hoje));
        if (dados.unidades().isEmpty() || !unidades.keySet().containsAll(dados.unidades())) {
            throw new RegraNegocioException("Escolha as Unidades na lista.");
        }
        unidades.keySet().retainAll(dados.unidades());
        if (envios.jaEnviada(quem.fornecedorId(), dados.numero().strip(), dados.dataEmissao())) {
            throw new RegraNegocioException("A nota " + dados.numero().strip() + " com esta data de emissão já foi enviada. "
                    + "Veja em Meus envios.");
        }
        ArquivoRecebido arquivoPdf = conferirPdf("Nota fiscal", pdf, true, hoje);
        ArquivoRecebido arquivoXml = null;
        List<String> divergencias = List.of();
        if (xml != null) {
            regras.conferirTamanho(RegraSistema.ARQUIVO_PORTAL, xml.conteudo());
            divergencias = ConferenciaDaNota.divergencias(LeitorNotaFiscal.ler(xml.conteudo()), "XML", dados.numero(), dados.dataEmissao(),
                    dados.valorTotal(), quem.documento());
            if (!divergencias.isEmpty() && recusaDivergencia(hoje)) {
                throw new RegraNegocioException("Os dados informados não são os do XML da nota. " + String.join(" ", divergencias));
            }
            arquivoXml = ArquivoRecebido.xml(xml.nome(), xml.conteudo());
        } else if (exigeXml(hoje)) {
            throw new RegraNegocioException("Junte também o arquivo de dados (XML) da nota fiscal.");
        } else {
            // a leitura do PDF pode errar, então a diferença só avisa a Defensoria, sem impedir o envio
            divergencias = ConferenciaDaNota.divergencias(lerPdf(arquivoPdf, hoje), "PDF", dados.numero(), dados.dataEmissao(),
                    dados.valorTotal(), quem.documento());
        }
        return gravar(Envio.nota(origem, new Envio.Nota(dados.numero(), dados.dataEmissao(), dados.valorTotal(),
                unidades, divergencias), hoje), arquivoPdf, arquivoXml);
    }

    /** Confere o arquivo da nota assim que é escolhido e lê os dados para preencher a tela. Nada fica gravado. */
    @Transactional(readOnly = true)
    public NotaFiscal lerNota(Recebido arquivo) {
        if (arquivo.nome() != null && arquivo.nome().toLowerCase(java.util.Locale.ROOT).endsWith(".xml")) {
            return LeitorNotaFiscal.ler(arquivo.conteudo());
        }
        LocalDate hoje = LocalDate.now();
        return lerPdf(conferirPdf("Nota fiscal", arquivo, true, hoje), hoje);
    }

    private NotaFiscal lerPdf(ArquivoRecebido pdf, LocalDate hoje) {
        return RegraSistema.PERMITE.equals(regras.valor(RegraSistema.LEITURA_NOTA_PDF, hoje))
                ? LeitorNotaPdf.ler(pdf.conteudo()) : NotaFiscal.vazia();
    }

    private ArquivoRecebido conferirPdf(String rotulo, Recebido pdf, boolean nota, LocalDate hoje) {
        regras.conferirTamanho(RegraSistema.ARQUIVO_PORTAL, pdf.conteudo());
        return PdfComTexto.conferir(rotulo, pdf.nome(), pdf.conteudo(), exigeTexto(hoje), nota);
    }

    public EnvioDto enviarDocumento(FornecedorLogado quem, Destino destino, String tipo, Recebido pdf) {
        Envio.Origem origem = origem(quem, destino);
        String nome = documentos.doMes(destino.contratoId(), destino.mesReferencia()).stream().filter(d -> d.codigo().equals(tipo))
                .findFirst().map(DocumentoDoMes::nome)
                .orElseThrow(() -> new RegraNegocioException("Escolha um tipo de documento pedido neste contrato e mês."));
        return gravar(Envio.documento(origem, tipo, nome), conferirPdf(nome, pdf, false, LocalDate.now()), null);
    }

    /** Os tipos que o fornecedor pode juntar no contrato e mês escolhidos. */
    @Transactional(readOnly = true)
    public List<DocumentoDoMes> documentos(FornecedorLogado quem, Destino destino) {
        origem(quem, destino);
        return documentos.doMes(destino.contratoId(), destino.mesReferencia());
    }

    /** O contrato precisa ser da própria empresa: um número de outra responde como se não existisse. */
    private Envio.Origem origem(FornecedorLogado quem, Destino destino) {
        ContratoDto contrato = contratos(quem).stream().filter(c -> c.id().equals(destino.contratoId())).findFirst()
                .orElseThrow(() -> new RegraNegocioException("Escolha um contrato da sua empresa."));
        if (!contrato.meses().contains(destino.mesReferencia())) {
            throw new RegraNegocioException("O mês de referência está fora da vigência do contrato " + contrato.numero() + ".");
        }
        return new Envio.Origem(quem.fornecedorId(), quem.acessoId(), contrato.id(), destino.mesReferencia());
    }

    private EnvioDto gravar(Envio envio, ArquivoRecebido pdf, ArquivoRecebido xml) {
        Envio e = envios.saveAndFlush(envio);
        arquivos.saveAndFlush(new ArquivoEnvio(e.getId(), ArquivoEnvio.Tipo.PDF, pdf.nome(), pdf.conteudo()));
        if (xml != null) {
            arquivos.saveAndFlush(new ArquivoEnvio(e.getId(), ArquivoEnvio.Tipo.XML, xml.nome(), xml.conteudo()));
        }
        return montar(List.of(e)).getFirst();
    }

    @Transactional(readOnly = true)
    public List<EnvioDto> doFornecedor(FornecedorLogado quem) {
        return montar(envios.findAllByFornecedorIdOrderByIdDesc(quem.fornecedorId()));
    }

    /** O arquivo de outro fornecedor responde como se não existisse. */
    @Transactional(readOnly = true)
    public ArquivoEnvio arquivoDoFornecedor(FornecedorLogado quem, Long arquivoId) {
        ArquivoEnvio a = arquivo(arquivoId);
        if (!envio(a.getEnvioId()).getFornecedorId().equals(quem.fornecedorId())) {
            throw new RecursoNaoEncontradoException("Arquivo não encontrado.");
        }
        return a;
    }

    @Transactional(readOnly = true)
    public boolean pagamentosLiberados() {
        return RegraSistema.PERMITE.equals(regras.valor(RegraSistema.PORTAL_CONSULTA_PAGAMENTOS, LocalDate.now()));
    }

    @Transactional(readOnly = true)
    public List<Pagamento> pagamentos(FornecedorLogado quem) {
        if (!pagamentosLiberados()) {
            throw new RegraNegocioException("A consulta de pagamentos ainda não foi liberada pela Defensoria.");
        }
        Map<String, String> tipos = listas.nomes(ListaSistema.DOCUMENTO_PAGAMENTO);
        return fornecedores.pagamentos(quem.fornecedorId()).stream()
                .map(p -> new Pagamento(p.id(), p.origem(), tipos.getOrDefault(p.tipoDocumento(), p.tipoDocumento()),
                        p.numeroDocumento(), p.dataEmissao(), p.dataPagamento(), p.valorBruto(), p.valorRetido(), p.valorLiquido()))
                .toList();
    }

    // ---------- Defensoria ----------

    @Transactional(readOnly = true)
    public List<EnvioRecebidoDto> recebidos() {
        return recebidos(envios.findAllByOrderByIdDesc());
    }

    @Transactional(readOnly = true)
    public EnvioRecebidoDto recebido(Long id) {
        return recebidos(List.of(envio(id))).getFirst();
    }

    public EnvioRecebidoDto conferir(Long id, String usuario) {
        Envio e = envio(id);
        e.conferir(usuario, Instant.now());
        return recebidos(List.of(envios.saveAndFlush(e))).getFirst();
    }

    public EnvioRecebidoDto devolver(Long id, String motivo, String usuario) {
        Envio e = envio(id);
        e.devolver(motivo, usuario, Instant.now());
        return recebidos(List.of(envios.saveAndFlush(e))).getFirst();
    }

    @Transactional(readOnly = true)
    public ArquivoEnvio arquivo(Long id) {
        return arquivos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Arquivo não encontrado."));
    }

    private Envio envio(Long id) {
        return envios.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException(NAO_ENCONTRADO));
    }

    private List<EnvioRecebidoDto> recebidos(List<Envio> lista) {
        List<EnvioDto> dtos = montar(lista);
        Map<Long, Fornecedor> empresas = fornecedores.fornecedores(lista.stream().map(Envio::getFornecedorId).distinct().toList());
        Map<Long, AcessoFornecedor> pessoas = acessos.findAllById(lista.stream().map(Envio::getAcessoId).distinct().toList())
                .stream().collect(Collectors.toMap(AcessoFornecedor::getId, a -> a));
        List<EnvioRecebidoDto> saida = new ArrayList<>();
        for (int i = 0; i < lista.size(); i++) {
            Envio e = lista.get(i);
            Fornecedor f = empresas.get(e.getFornecedorId());
            AcessoFornecedor a = pessoas.get(e.getAcessoId());
            saida.add(new EnvioRecebidoDto(dtos.get(i), f.nome(), f.documento(), a.getNome() + " (" + a.getEmail() + ")",
                    e.getAnalisadoPor()));
        }
        return saida;
    }

    private List<EnvioDto> montar(List<Envio> lista) {
        if (lista.isEmpty()) {
            return List.of();
        }
        Map<ArquivoEnvio.Tipo, Map<Long, ArquivoDto>> porTipo = arquivos.resumos(lista.stream().map(Envio::getId).toList()).stream()
                .collect(Collectors.groupingBy(ArquivoEnvioRepository.Resumo::tipo, Collectors.toMap(
                        ArquivoEnvioRepository.Resumo::envioId, r -> new ArquivoDto(r.id(), r.nome(), r.tamanho()))));
        Map<Long, ArquivoDto> pdfs = porTipo.getOrDefault(ArquivoEnvio.Tipo.PDF, Map.of());
        Map<Long, ArquivoDto> xmls = porTipo.getOrDefault(ArquivoEnvio.Tipo.XML, Map.of());
        Map<Long, String> contratos = fornecedores.numerosDosContratos(lista.stream().map(Envio::getContratoId).distinct().toList());
        return lista.stream().map(e -> new EnvioDto(e.getId(), e.protocolo(), e.getContratoId(), contratos.get(e.getContratoId()),
                YearMonth.from(e.getMesReferencia()), e.getDocumentoCodigo(), e.getDocumentoNome(), e.getNumeroNota(), e.getDataEmissao(),
                e.getValorTotal(), e.getUnidades(), e.getSituacao(), e.getCriadoEm(), e.getAnalisadoEm(),
                e.getMotivoDevolucao(), pdfs.get(e.getId()), xmls.get(e.getId()), e.getDivergencias())).toList();
    }
}

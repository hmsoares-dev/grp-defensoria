package br.gov.sp.defensoria.grp.portal.aplicacao;

import br.gov.sp.defensoria.grp.comum.ArquivoRecebido;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.contratos.FornecedoresParaPortal;
import br.gov.sp.defensoria.grp.contratos.FornecedoresParaPortal.Fornecedor;
import br.gov.sp.defensoria.grp.contratos.FornecedoresParaPortal.Pagamento;
import br.gov.sp.defensoria.grp.portal.dominio.AcessoFornecedor;
import br.gov.sp.defensoria.grp.portal.dominio.ArquivoEnvio;
import br.gov.sp.defensoria.grp.portal.dominio.EnvioNota;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Notas e certidões enviadas pelo portal: o envio, do lado do fornecedor, e a conferência, do lado da Defensoria. */
@Service
@Transactional
public class EnviosService {

    private static final String NAO_ENCONTRADO = "Envio não encontrado.";

    private final EnvioNotaRepository envios;
    private final ArquivoEnvioRepository arquivos;
    private final AcessoFornecedorRepository acessos;
    private final FornecedoresParaPortal fornecedores;
    private final RegrasDoSistema regras;
    private final ListasDoSistema listas;

    EnviosService(EnvioNotaRepository envios, ArquivoEnvioRepository arquivos, AcessoFornecedorRepository acessos,
            FornecedoresParaPortal fornecedores, RegrasDoSistema regras, ListasDoSistema listas) {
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
    public record Formulario(List<Opcao> unidades, List<Opcao> certidoes, String regraCertidoes, boolean exigeTexto,
                             int tamanhoMaximoMb) {
    }

    /** @param certidao código da certidão; nulo no arquivo da nota */
    public record Pdf(String certidao, String nome, byte[] conteudo) {
    }

    /** @param certidao nome da certidão; nulo no arquivo da nota */
    public record ArquivoDto(Long id, String certidao, String nome, long tamanho) {
    }

    /** O que o próprio fornecedor vê. */
    public record EnvioDto(Long id, String protocolo, String numeroNota, LocalDate dataEmissao, BigDecimal valorTotal,
                           LocalDate mesReferencia, String unidade, EnvioNota.Situacao situacao, Instant enviadoEm,
                           Instant analisadoEm, String motivoDevolucao, List<ArquivoDto> arquivos) {
    }

    /** O que a Defensoria vê, com quem enviou e quem conferiu. */
    public record EnvioRecebidoDto(EnvioDto envio, String fornecedor, String documento, String enviadoPor,
                                   String analisadoPor) {
    }

    // ---------- fornecedor ----------

    @Transactional(readOnly = true)
    public Formulario formulario() {
        LocalDate hoje = LocalDate.now();
        return new Formulario(Opcao.de(listas.emUso(ListaSistema.UNIDADE_DEFENSORIA, hoje)),
                Opcao.de(listas.emUso(ListaSistema.CERTIDAO_PORTAL, hoje)), regras.valor(RegraSistema.PORTAL_CERTIDOES, hoje),
                exigeTexto(hoje), regras.inteiro(RegraSistema.ARQUIVO_PORTAL, hoje));
    }

    private boolean exigeTexto(LocalDate hoje) {
        return RegraSistema.EXIGE.equals(regras.valor(RegraSistema.PORTAL_PDF_COM_TEXTO, hoje));
    }

    public EnvioDto enviar(FornecedorLogado quem, EnvioNota.Dados dados, List<Pdf> pdfs) {
        LocalDate hoje = LocalDate.now();
        String unidade = listas.emUso(ListaSistema.UNIDADE_DEFENSORIA, hoje).get(dados.unidadeCodigo());
        if (unidade == null) {
            throw new RegraNegocioException("Escolha a Unidade na lista.");
        }
        if (envios.jaEnviada(quem.fornecedorId(), dados.numeroNota().strip(), dados.dataEmissao())) {
            throw new RegraNegocioException("A nota " + dados.numeroNota().strip() + " com esta data de emissão já foi enviada. "
                    + "Veja em Minhas notas.");
        }
        Map<String, String> certidoes = listas.emUso(ListaSistema.CERTIDAO_PORTAL, hoje);
        exigirCertidoes(pdfs, certidoes, regras.valor(RegraSistema.PORTAL_CERTIDOES, hoje));
        boolean exigeTexto = exigeTexto(hoje);
        List<ArquivoRecebido> conferidos = new ArrayList<>();
        for (Pdf p : pdfs) {
            String rotulo = p.certidao() == null ? "Nota fiscal" : certidoes.get(p.certidao());
            regras.conferirTamanho(RegraSistema.ARQUIVO_PORTAL, p.conteudo());
            conferidos.add(PdfComTexto.conferir(rotulo, p.nome(), p.conteudo(), exigeTexto));
        }
        EnvioNota e = envios.saveAndFlush(new EnvioNota(quem.fornecedorId(), quem.acessoId(), dados, unidade, hoje));
        for (int i = 0; i < pdfs.size(); i++) {
            String certidao = pdfs.get(i).certidao();
            ArquivoRecebido a = conferidos.get(i);
            arquivos.save(new ArquivoEnvio(e.getId(), certidao, certidao == null ? null : certidoes.get(certidao), a.nome(), a.conteudo()));
        }
        arquivos.flush();
        return montar(List.of(e)).getFirst();
    }

    private static void exigirCertidoes(List<Pdf> pdfs, Map<String, String> emUso, String regra) {
        Set<String> enviadas = new LinkedHashSet<>();
        for (Pdf p : pdfs) {
            if (p.certidao() == null) {
                continue;
            }
            if (!emUso.containsKey(p.certidao())) {
                throw new RegraNegocioException("Há uma certidão que não está mais na lista. Atualize a página e confira.");
            }
            if (!enviadas.add(p.certidao())) {
                throw new RegraNegocioException("Envie só um arquivo para cada certidão: " + emUso.get(p.certidao()) + ".");
            }
        }
        if (RegraSistema.AO_MENOS_UMA.equals(regra) && enviadas.isEmpty()) {
            throw new RegraNegocioException("Anexe ao menos uma certidão.");
        }
        if (RegraSistema.TODAS.equals(regra) && !enviadas.containsAll(emUso.keySet())) {
            throw new RegraNegocioException("Falta anexar: " + emUso.entrySet().stream().filter(c -> !enviadas.contains(c.getKey()))
                    .map(Map.Entry::getValue).collect(Collectors.joining("; ")) + ".");
        }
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
    public List<EnvioRecebidoDto> recebidos(EnvioNota.Situacao situacao) {
        return recebidos(situacao == null ? envios.findAllByOrderByIdDesc() : envios.findAllBySituacaoOrderByIdDesc(situacao));
    }

    @Transactional(readOnly = true)
    public EnvioRecebidoDto recebido(Long id) {
        return recebidos(List.of(envio(id))).getFirst();
    }

    public EnvioRecebidoDto conferir(Long id, String usuario) {
        EnvioNota e = envio(id);
        e.conferir(usuario, Instant.now());
        return recebidos(List.of(envios.saveAndFlush(e))).getFirst();
    }

    public EnvioRecebidoDto devolver(Long id, String motivo, String usuario) {
        EnvioNota e = envio(id);
        e.devolver(motivo, usuario, Instant.now());
        return recebidos(List.of(envios.saveAndFlush(e))).getFirst();
    }

    @Transactional(readOnly = true)
    public ArquivoEnvio arquivo(Long id) {
        return arquivos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Arquivo não encontrado."));
    }

    private EnvioNota envio(Long id) {
        return envios.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException(NAO_ENCONTRADO));
    }

    private List<EnvioRecebidoDto> recebidos(List<EnvioNota> lista) {
        List<EnvioDto> dtos = montar(lista);
        Map<Long, Fornecedor> empresas = fornecedores.fornecedores(lista.stream().map(EnvioNota::getFornecedorId).distinct().toList());
        Map<Long, AcessoFornecedor> pessoas = acessos.findAllById(lista.stream().map(EnvioNota::getAcessoId).distinct().toList())
                .stream().collect(Collectors.toMap(AcessoFornecedor::getId, a -> a));
        List<EnvioRecebidoDto> saida = new ArrayList<>();
        for (int i = 0; i < lista.size(); i++) {
            EnvioNota e = lista.get(i);
            Fornecedor f = empresas.get(e.getFornecedorId());
            AcessoFornecedor a = pessoas.get(e.getAcessoId());
            saida.add(new EnvioRecebidoDto(dtos.get(i), f.nome(), f.documento(), a.getNome() + " (" + a.getEmail() + ")",
                    e.getAnalisadoPor()));
        }
        return saida;
    }

    private List<EnvioDto> montar(List<EnvioNota> lista) {
        Map<Long, List<ArquivoDto>> porEnvio = lista.isEmpty() ? Map.of()
                : arquivos.resumos(lista.stream().map(EnvioNota::getId).toList()).stream()
                        .collect(Collectors.groupingBy(ArquivoEnvioRepository.Resumo::envioId, Collectors.mapping(
                                r -> new ArquivoDto(r.id(), r.certidao(), r.nome(), r.tamanho()), Collectors.toList())));
        return lista.stream().map(e -> new EnvioDto(e.getId(), e.protocolo(), e.getNumeroNota(), e.getDataEmissao(),
                e.getValorTotal(), e.getMesReferencia(), e.getUnidadeNome(), e.getSituacao(), e.getCriadoEm(), e.getAnalisadoEm(),
                e.getMotivoDevolucao(), porEnvio.getOrDefault(e.getId(), List.of()))).toList();
    }
}

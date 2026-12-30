package br.gov.sp.defensoria.grp.portal.api;

import br.gov.sp.defensoria.grp.comum.api.ArquivoGuardado;
import br.gov.sp.defensoria.grp.comum.nota.LeitorNotaFiscal;
import br.gov.sp.defensoria.grp.comum.nota.NotaFiscalXml;
import br.gov.sp.defensoria.grp.contratos.FornecedoresParaPortal.Pagamento;
import br.gov.sp.defensoria.grp.portal.aplicacao.Credenciais;
import br.gov.sp.defensoria.grp.portal.aplicacao.DocumentosContratoService.DocumentoDoMes;
import br.gov.sp.defensoria.grp.portal.aplicacao.EnviosService;
import br.gov.sp.defensoria.grp.portal.aplicacao.EnviosService.ContratoDto;
import br.gov.sp.defensoria.grp.portal.aplicacao.EnviosService.DadosNota;
import br.gov.sp.defensoria.grp.portal.aplicacao.EnviosService.Destino;
import br.gov.sp.defensoria.grp.portal.aplicacao.EnviosService.EnvioDto;
import br.gov.sp.defensoria.grp.portal.aplicacao.EnviosService.Formulario;
import br.gov.sp.defensoria.grp.portal.aplicacao.EnviosService.Recebido;
import br.gov.sp.defensoria.grp.portal.aplicacao.FornecedorLogado;
import br.gov.sp.defensoria.grp.portal.dominio.ArquivoEnvio;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Tudo o que o fornecedor pode fazer. Cada método só usa o fornecedor da sessão, nunca um informado no pedido. */
@RestController
@RequestMapping(SegurancaPortal.CAMINHO)
class PortalController {

    private final Credenciais credenciais;
    private final EnviosService envios;
    private final SegurancaPortal seguranca;

    PortalController(Credenciais credenciais, EnviosService envios, SegurancaPortal seguranca) {
        this.credenciais = credenciais;
        this.envios = envios;
        this.seguranca = seguranca;
    }

    record SessaoDto(String nome, String email, String fornecedor, String documento, boolean pagamentosLiberados) {
    }

    record EntrarRequest(@NotBlank(message = "Informe o e-mail") @Size(max = 200) String email,
                         @NotBlank(message = "Informe a senha") @Size(max = 200) String senha) {
    }

    record ConviteRequest(@NotBlank @Size(max = 100) String codigo) {
    }

    record AtivarRequest(@NotBlank @Size(max = 100) String codigo,
                         @NotBlank(message = "Informe a senha") @Size(max = 200) String senha) {
    }

    record SenhaRequest(@NotBlank(message = "Informe a senha atual") @Size(max = 200) String atual,
                        @NotBlank(message = "Informe a nova senha") @Size(max = 200) String nova) {
    }

    record NotaRequest(
            @NotNull(message = "Escolha o contrato") Long contratoId,
            @NotNull(message = "Escolha o mês de referência") YearMonth mesReferencia,
            @NotBlank(message = "Informe o número da nota") @Size(max = 30, message = "No máximo 30 caracteres") String numeroNota,
            @NotNull(message = "Informe a data da emissão") LocalDate dataEmissao,
            @NotNull(message = "Informe o valor total") @DecimalMin(value = "0.01", message = "Valor inválido")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal valorTotal,
            @NotEmpty(message = "Escolha ao menos uma Unidade") Set<@NotNull String> unidades) {
    }

    record DocumentoRequest(
            @NotNull(message = "Escolha o contrato") Long contratoId,
            @NotNull(message = "Escolha o mês de referência") YearMonth mesReferencia,
            @NotBlank(message = "Escolha o tipo do documento") String tipo) {
    }

    @PostMapping("/sessao")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void entrar(@Valid @RequestBody EntrarRequest r, HttpServletResponse resposta) {
        seguranca.gravarSessao(resposta, credenciais.entrar(r.email(), r.senha()));
    }

    @GetMapping("/sessao")
    SessaoDto sessao(@AuthenticationPrincipal FornecedorLogado f) {
        return new SessaoDto(f.pessoa(), f.email(), f.fornecedor(), f.documento(), envios.pagamentosLiberados());
    }

    @DeleteMapping("/sessao")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void sair(HttpServletRequest requisicao, HttpServletResponse resposta) {
        credenciais.sair(SegurancaPortal.codigoDaSessao(requisicao));
        seguranca.gravarSessao(resposta, null);
    }

    /** O código do convite vai no corpo, e não no endereço, para não ficar nos registros do servidor. */
    @PostMapping("/convite")
    Credenciais.Convite convite(@Valid @RequestBody ConviteRequest r) {
        return credenciais.convite(r.codigo());
    }

    @PostMapping("/ativacao")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void ativar(@Valid @RequestBody AtivarRequest r, HttpServletResponse resposta) {
        seguranca.gravarSessao(resposta, credenciais.ativar(r.codigo(), r.senha()));
    }

    @PutMapping("/senha")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void trocarSenha(@AuthenticationPrincipal FornecedorLogado f, @Valid @RequestBody SenhaRequest r, HttpServletResponse resposta) {
        seguranca.gravarSessao(resposta, credenciais.trocarSenha(f, r.atual(), r.nova()));
    }

    @GetMapping("/formulario")
    Formulario formulario() {
        return envios.formulario();
    }

    @GetMapping("/contratos")
    List<ContratoDto> contratos(@AuthenticationPrincipal FornecedorLogado f) {
        return envios.contratos(f);
    }

    @GetMapping("/contratos/{id}/documentos")
    List<DocumentoDoMes> documentos(@AuthenticationPrincipal FornecedorLogado f, @PathVariable Long id, @RequestParam YearMonth mes) {
        return envios.documentos(f, new Destino(id, mes));
    }

    @PostMapping(path = "/notas", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    EnvioDto enviarNota(@AuthenticationPrincipal FornecedorLogado f, @Valid @RequestPart("dados") NotaRequest r,
                        @RequestPart("arquivo") MultipartFile arquivo,
                        @RequestPart(name = "xml", required = false) MultipartFile xml) throws IOException {
        return envios.enviarNota(f, new Destino(r.contratoId(), r.mesReferencia()),
                new DadosNota(r.numeroNota(), r.dataEmissao(), r.valorTotal(), r.unidades()), recebido(arquivo),
                xml == null ? null : recebido(xml));
    }

    /** Lê o XML para preencher a tela, antes do envio. Nada fica gravado. */
    @PostMapping(path = "/notas/leitura", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    NotaFiscalXml lerNota(@RequestPart("arquivo") MultipartFile arquivo) throws IOException {
        return LeitorNotaFiscal.ler(arquivo.getBytes());
    }

    @PostMapping(path = "/documentos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    EnvioDto enviarDocumento(@AuthenticationPrincipal FornecedorLogado f, @Valid @RequestPart("dados") DocumentoRequest r,
                             @RequestPart("arquivo") MultipartFile arquivo) throws IOException {
        return envios.enviarDocumento(f, new Destino(r.contratoId(), r.mesReferencia()), r.tipo(), recebido(arquivo));
    }

    private static Recebido recebido(MultipartFile arquivo) throws IOException {
        return new Recebido(arquivo.getOriginalFilename(), arquivo.getBytes());
    }

    @GetMapping("/envios")
    List<EnvioDto> envios(@AuthenticationPrincipal FornecedorLogado f) {
        return envios.doFornecedor(f);
    }

    @GetMapping("/arquivos/{id}")
    ResponseEntity<byte[]> arquivo(@AuthenticationPrincipal FornecedorLogado f, @PathVariable Long id) {
        ArquivoEnvio a = envios.arquivoDoFornecedor(f, id);
        return ArquivoGuardado.baixar(a.getNomeArquivo(), EnviosRecebidosController.tipo(a), a.getConteudo());
    }

    @GetMapping("/pagamentos")
    List<Pagamento> pagamentos(@AuthenticationPrincipal FornecedorLogado f) {
        return envios.pagamentos(f);
    }
}

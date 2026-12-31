package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Portal do fornecedor: convite, login próprio, envio de nota e certidões, conferência e consulta de pagamentos. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class PortalFornecedorApiIT {

    private static final String PORTAL = "/api/v1/portal";
    private static final String SENHA = "senha-de-teste-1";

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;

    private static RequestPostProcessor perfil(String papel) {
        return jwt().jwt(j -> j.subject(papel.toLowerCase() + ".portal")).authorities(new SimpleGrantedAuthority("ROLE_" + papel));
    }

    private static <T> T ler(ResultActions r, String caminho) throws Exception {
        return JsonPath.read(r.andReturn().getResponse().getContentAsString(), caminho);
    }

    private ResultActions equipe(MockHttpServletRequestBuilder req, String papel, String corpo) throws Exception {
        return mvc.perform(req.with(perfil(papel)).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private ResultActions portal(MockHttpServletRequestBuilder req, Cookie sessao, String corpo) throws Exception {
        req.header("X-GRP-Portal", "1").contentType(MediaType.APPLICATION_JSON).content(corpo);
        return mvc.perform(sessao == null ? req : req.cookie(sessao));
    }

    private void recusa(ResultActions r, String mensagem) throws Exception {
        r.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.detail").value(containsString(mensagem)));
    }

    private int fornecedor(String cnpj, String nome) throws Exception {
        return ler(equipe(post("/api/v1/fornecedores"), "OPERADOR",
                "{\"tipoPessoa\":\"JURIDICA\",\"documento\":\"%s\",\"nome\":\"%s\"}".formatted(cnpj, nome)).andExpect(status().isCreated()), "$.id");
    }

    private record Convidado(int acesso, String convite) {
    }

    private Convidado convidar(int fornecedor, String email) throws Exception {
        ResultActions r = equipe(post("/api/v1/acessos-fornecedores"), "GESTOR",
                "{\"fornecedorId\":%d,\"nome\":\"Rita Souza\",\"email\":\"%s\"}".formatted(fornecedor, email))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.acesso.situacao").value("CONVIDADO"));
        return new Convidado(ler(r, "$.acesso.id"), ler(r, "$.convite"));
    }

    private Cookie cookie(ResultActions r) throws Exception {
        MockHttpServletResponse resposta = r.andExpect(status().isNoContent()).andReturn().getResponse();
        assertThat(resposta.getHeader("Set-Cookie")).contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1/portal");
        return resposta.getCookie("GRP_PORTAL");
    }

    private Cookie ativar(String convite) throws Exception {
        return cookie(portal(post(PORTAL + "/ativacao"), null, "{\"codigo\":\"%s\",\"senha\":\"%s\"}".formatted(convite, SENHA)));
    }

    private ResultActions entrar(String email, String senha) throws Exception {
        return portal(post(PORTAL + "/sessao"), null, "{\"email\":\"%s\",\"senha\":\"%s\"}".formatted(email, senha));
    }

    private static byte[] pdf(String texto, String senha) throws IOException {
        try (PDDocument d = new PDDocument(); ByteArrayOutputStream saida = new ByteArrayOutputStream()) {
            PDPage pagina = new PDPage();
            d.addPage(pagina);
            if (texto != null) {
                try (PDPageContentStream c = new PDPageContentStream(d, pagina)) {
                    c.beginText();
                    c.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                    c.newLineAtOffset(40, 700);
                    c.showText(texto);
                    c.endText();
                }
            }
            if (senha != null) {
                d.protect(new StandardProtectionPolicy(senha, senha, new AccessPermission()));
            }
            d.save(saida);
            return saida.toByteArray();
        }
    }

    private static byte[] pdf() throws IOException {
        return pdf("Nota fiscal de servico eletronica, prestacao de servicos de limpeza, CNPJ 90.550.101/0001-29, R$ 1.234,56", null);
    }

    private int contrato(int fornecedor, int numero) throws Exception {
        List<Integer> ug = ler(mvc.perform(get("/api/v1/unidades-gestoras").with(perfil("CONSULTA"))), "$[?(@.codigo == '420101')].id");
        List<Integer> modalidade = ler(mvc.perform(get("/api/v1/apoio-contratos").param("tipo", "MODALIDADE").with(perfil("CONSULTA"))),
                "$[?(@.descricao == 'Pregão Eletrônico')].id");
        return criar("/api/v1/contratos", """
                {"unidadeGestoraId":%d,"numero":%d,"ano":2026,"processoAdministrativo":"2026/000%d","situacao":"EM_EXECUCAO",
                 "objeto":"Limpeza","formaContratacao":"LICITACAO","modalidadeId":%d,"valorOriginal":50000,
                 "dataInicioVigencia":"2026-01-15","prazoVigencia":10,"unidadePrazo":"MESES","fornecedorIds":[%d]}
                """.formatted(ug.getFirst(), numero, numero, modalidade.getFirst(), fornecedor));
    }

    private ResultActions enviar(Cookie sessao, String caminho, String dados, byte[] arquivo) throws Exception {
        var req = multipart(PORTAL + caminho);
        req.file(new MockMultipartFile("dados", "", "application/json", dados.getBytes()));
        req.file(new MockMultipartFile("arquivo", "arquivo.pdf", "application/pdf", arquivo));
        req.header("X-GRP-Portal", "1");
        return mvc.perform(sessao == null ? req : req.cookie(sessao));
    }

    private ResultActions nota(Cookie sessao, int contrato, String mes, String numero, String unidade, byte[] arquivo) throws Exception {
        return enviar(sessao, "/notas", """
                {"contratoId":%d,"mesReferencia":"%s","numeroNota":"%s","dataEmissao":"2026-08-31","valorTotal":1234.56,"unidades":[%s]}
                """.formatted(contrato, mes, numero, unidade.isEmpty() ? "" : '"' + unidade.replace(",", "\",\"") + '"'), arquivo);
    }

    private ResultActions documento(Cookie sessao, int contrato, String mes, String tipo, byte[] arquivo) throws Exception {
        return enviar(sessao, "/documentos",
                "{\"contratoId\":%d,\"mesReferencia\":\"%s\",\"tipo\":\"%s\"}".formatted(contrato, mes, tipo), arquivo);
    }

    private String unidade(Cookie sessao) throws Exception {
        return ler(mvc.perform(get(PORTAL + "/formulario").cookie(sessao)).andExpect(status().isOk()), "$.unidades[0].codigo");
    }

    @Test
    void conviteLoginEFimDoAcesso() throws Exception {
        int f = fornecedor("90550101000129", "Limpeza Portal Ltda");
        equipe(post("/api/v1/acessos-fornecedores"), "OPERADOR", "{}").andExpect(status().isForbidden());
        Convidado c = convidar(f, "Rita@Limpeza.Example");
        recusa(equipe(post("/api/v1/acessos-fornecedores"), "GESTOR",
                "{\"fornecedorId\":%d,\"nome\":\"Outra\",\"email\":\"rita@limpeza.example\"}".formatted(f)), "já tem acesso");

        // sem convite usado, não há senha: a resposta é a mesma de quem não existe
        recusa(entrar("rita@limpeza.example", SENHA), "E-mail ou senha incorretos.");
        recusa(entrar("ninguem@limpeza.example", SENHA), "E-mail ou senha incorretos.");

        portal(post(PORTAL + "/convite"), null, "{\"codigo\":\"%s\"}".formatted(c.convite())).andExpect(status().isOk())
                .andExpect(jsonPath("$.fornecedor").value("Limpeza Portal Ltda")).andExpect(jsonPath("$.email").value("rita@limpeza.example"));
        recusa(portal(post(PORTAL + "/ativacao"), null, "{\"codigo\":\"%s\",\"senha\":\"curta\"}".formatted(c.convite())), "ao menos 10");
        Cookie sessao = ativar(c.convite());
        recusa(portal(post(PORTAL + "/ativacao"), null, "{\"codigo\":\"%s\",\"senha\":\"%s\"}".formatted(c.convite(), SENHA)), "não vale mais");
        mvc.perform(get(PORTAL + "/sessao").cookie(sessao)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Rita Souza")).andExpect(jsonPath("$.pagamentosLiberados").value(false));

        // nada do que é segredo fica legível no banco nem vai para a auditoria
        assertThat(jdbc.queryForObject("SELECT count(*) FROM portal.sessao WHERE token_hash = ?", Integer.class, sessao.getValue())).isZero();
        assertThat(jdbc.queryForObject("SELECT senha_hash FROM portal.credencial WHERE acesso_id = ?", String.class, c.acesso()))
                .startsWith("$2").doesNotContain(SENHA);

        // a sessão do portal não abre o resto do GRP, e o login de servidor não abre o portal
        mvc.perform(get("/api/v1/fornecedores").cookie(sessao)).andExpect(status().isUnauthorized());
        mvc.perform(get(PORTAL + "/envios").with(perfil("ADMINISTRADOR"))).andExpect(status().isUnauthorized());
        mvc.perform(get(PORTAL + "/envios")).andExpect(status().isUnauthorized());
        // pedido vindo de outra página (sem o cabeçalho do portal)
        mvc.perform(delete(PORTAL + "/sessao").cookie(sessao)).andExpect(status().isForbidden());

        // trocar a senha encerra as outras sessões
        recusa(portal(put(PORTAL + "/senha"), sessao, "{\"atual\":\"errada\",\"nova\":\"outra-senha-22\"}"), "não confere");
        Cookie nova = cookie(portal(put(PORTAL + "/senha"), sessao, "{\"atual\":\"%s\",\"nova\":\"outra-senha-22\"}".formatted(SENHA)));
        mvc.perform(get(PORTAL + "/sessao").cookie(sessao)).andExpect(status().isUnauthorized());
        portal(delete(PORTAL + "/sessao"), nova, "").andExpect(status().isNoContent());
        mvc.perform(get(PORTAL + "/sessao").cookie(nova)).andExpect(status().isUnauthorized());

        // retirar o acesso tira quem está dentro
        Cookie outra = cookie(entrar("RITA@limpeza.example", "outra-senha-22"));
        equipe(put("/api/v1/acessos-fornecedores/" + c.acesso() + "/ativo"), "GESTOR", "{\"ativo\":false}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("SEM_ACESSO"));
        mvc.perform(get(PORTAL + "/sessao").cookie(outra)).andExpect(status().isUnauthorized());
        recusa(entrar("rita@limpeza.example", "outra-senha-22"), "suspenso");
        recusa(equipe(post("/api/v1/acessos-fornecedores/" + c.acesso() + "/convite"), "GESTOR", ""), "foi retirado");
        equipe(put("/api/v1/acessos-fornecedores/" + c.acesso() + "/ativo"), "GESTOR", "{\"ativo\":true}").andExpect(status().isOk());

        // senha errada demais bloqueia, mesmo com a certa; convite novo libera
        for (int i = 0; i < 5; i++) {
            recusa(entrar("rita@limpeza.example", "errada" + i), "E-mail ou senha incorretos.");
        }
        recusa(entrar("rita@limpeza.example", "outra-senha-22"), "bloqueada");
        String convite = ler(equipe(post("/api/v1/acessos-fornecedores/" + c.acesso() + "/convite"), "GESTOR", ""), "$.convite");
        jdbc.update("UPDATE portal.credencial SET convite_expira_em = now() - interval '1 minute' WHERE acesso_id = ?", c.acesso());
        recusa(portal(post(PORTAL + "/convite"), null, "{\"codigo\":\"%s\"}".formatted(convite)), "não vale mais");

        // sessão parada termina
        Cookie ultima = ativar(ler(equipe(post("/api/v1/acessos-fornecedores/" + c.acesso() + "/convite"), "GESTOR", ""), "$.convite"));
        jdbc.update("UPDATE portal.sessao SET expira_em = now() - interval '1 second' WHERE acesso_id = ?", c.acesso());
        mvc.perform(get(PORTAL + "/sessao").cookie(ultima)).andExpect(status().isUnauthorized());

        String trilha = mvc.perform(get("/api/v1/acessos-fornecedores").with(perfil("AUDITORIA"))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(trilha).doesNotContain("hash").doesNotContain("$2a");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM comum.evento_auditoria WHERE modulo = 'portal' AND tabela LIKE '%acesso_fornecedor' AND registro_id = ?",
                Integer.class, String.valueOf(c.acesso()))).isPositive();
    }

    @Test
    void contratoMesNotasEDemaisDocumentos() throws Exception {
        int empresa = fornecedor("90550102000173", "Vigilância Portal Ltda");
        int concorrente = fornecedor("90550103000118", "Concorrente Portal Ltda");
        int c = contrato(empresa, 9551);
        int doOutro = contrato(concorrente, 9552);
        Cookie a = ativar(convidar(empresa, "a@vigilancia.example").convite());
        Cookie b = ativar(convidar(concorrente, "b@concorrente.example").convite());
        String unidade = unidade(a);
        mvc.perform(get(PORTAL + "/formulario").cookie(a)).andExpect(jsonPath("$.unidades", hasSize(139)))
                .andExpect(jsonPath("$.regraDocumentos").value("TODAS"));

        // só os contratos da própria empresa, com os meses da vigência (15/01 a novembro de 2026)
        mvc.perform(get(PORTAL + "/contratos").cookie(a)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(c)).andExpect(jsonPath("$[0].numero").value("9551/2026"))
                .andExpect(jsonPath("$[0].meses", hasItem("2026-08"))).andExpect(jsonPath("$[0].meses", not(hasItem("2025-12"))))
                .andExpect(jsonPath("$[0].meses", not(hasItem("2026-12"))));
        nota(null, c, "2026-08", "1", unidade, pdf()).andExpect(status().isUnauthorized());
        recusa(nota(a, doOutro, "2026-08", "1", unidade, pdf()), "contrato da sua empresa");
        recusa(documento(a, doOutro, "2026-08", "FGTS", pdf()), "contrato da sua empresa");
        recusa(nota(a, c, "2025-12", "1", unidade, pdf()), "fora da vigência");
        recusa(documento(a, c, "2027-06", "FGTS", pdf()), "fora da vigência");
        recusa(nota(a, c, "2026-08", "1", "NAO_EXISTE", pdf()), "Escolha as Unidades na lista.");
        recusa(documento(a, c, "2026-08", "NAO_EXISTE", pdf()), "tipo de documento");
        recusa(nota(a, c, "2026-08", "1", unidade, pdf(null, null)), "imagem digitalizada");
        recusa(nota(a, c, "2026-08", "1", unidade, pdf("Texto", "segredo")), "sem senha");
        recusa(nota(a, c, "2026-08", "1", unidade, "isto não é um pdf".getBytes()), "");
        recusa(documento(a, c, "2026-08", "FGTS", "%PDF-1.7 estragado".getBytes()), "não foi possível ler o PDF");
        mvc.perform(get(PORTAL + "/envios").cookie(a)).andExpect(jsonPath("$", hasSize(0)));

        // mais de uma nota no mesmo contrato e mês, e os documentos à parte
        ResultActions enviada = nota(a, c, "2026-08", "000123", unidade, pdf()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.situacao").value("ENVIADA")).andExpect(jsonPath("$.valorTotal").value(1234.56))
                .andExpect(jsonPath("$.contrato").value("9551/2026")).andExpect(jsonPath("$.mesReferencia").value("2026-08"))
                .andExpect(jsonPath("$.protocolo").value(org.hamcrest.Matchers.matchesPattern("\\d{4}-\\d{6}")));
        int id = ler(enviada, "$.id");
        int arquivo = ler(enviada, "$.arquivo.id");
        recusa(nota(a, c, "2026-09", "123", unidade, pdf()), "já foi enviada");
        recusa(nota(a, c, "2026-09", "00.123", unidade, pdf()), "já foi enviada");
        // a mesma nota pode se referir a mais de uma Unidade
        nota(a, c, "2026-08", "125", "", pdf()).andExpect(status().isBadRequest());
        recusa(nota(a, c, "2026-08", "125", "SOROCABA,NAO_EXISTE", pdf()), "Escolha as Unidades na lista.");
        nota(a, c, "2026-08", "124", "SOROCABA,SAO_VICENTE", pdf()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.unidades", contains("Unidade Sorocaba", "Unidade São Vicente")));
        mvc.perform(get(PORTAL + "/envios").cookie(a)).andExpect(jsonPath("$[0].unidades", hasSize(2)));
        int doc = ler(documento(a, c, "2026-08", "FGTS", pdf()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.documento").value(containsString("FGTS"))).andExpect(jsonPath("$.numeroNota").isEmpty()), "$.id");
        RegraDeTeste.com(jdbc, "PORTAL_PDF_COM_TEXTO", "NAO_EXIGE",
                () -> documento(a, c, "2026-08", "OUTRO", pdf(null, null)).andExpect(status().isCreated()));
        mvc.perform(get(PORTAL + "/envios").cookie(a)).andExpect(jsonPath("$", hasSize(4)));

        // um fornecedor não vê nada do outro
        mvc.perform(get(PORTAL + "/envios").cookie(b)).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get(PORTAL + "/arquivos/" + arquivo).cookie(b)).andExpect(status().isNotFound());
        mvc.perform(get(PORTAL + "/arquivos/" + arquivo).cookie(a)).andExpect(status().isOk());
        nota(b, doOutro, "2026-08", "123", unidade, pdf()).andExpect(status().isCreated());

        // lado da Defensoria: nota e documento são conferidos um a um
        String envio = "/api/v1/envios-fornecedores/" + id;
        mvc.perform(get("/api/v1/envios-fornecedores").with(perfil("CONSULTA")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].envio.id", hasItem(id))).andExpect(jsonPath("$[*].envio.id", hasItem(doc)));
        mvc.perform(get("/api/v1/envios-fornecedores/arquivos/" + arquivo).with(perfil("CONSULTA"))).andExpect(status().isOk());
        equipe(post(envio + "/conferencia"), "CONSULTA", "").andExpect(status().isForbidden());
        equipe(post(envio + "/devolucao"), "OPERADOR", "{\"motivo\":\" \"}").andExpect(status().isBadRequest());
        equipe(post(envio + "/devolucao"), "OPERADOR", "{\"motivo\":\"Valor diferente do PDF\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.envio.situacao").value("DEVOLVIDA")).andExpect(jsonPath("$.analisadoPor").value("operador.portal"));
        recusa(equipe(post(envio + "/conferencia"), "OPERADOR", ""), "já foi devolvido");
        equipe(post("/api/v1/envios-fornecedores/" + doc + "/conferencia"), "OPERADOR", "").andExpect(status().isOk())
                .andExpect(jsonPath("$.envio.situacao").value("CONFERIDA"));
        mvc.perform(get(PORTAL + "/envios").cookie(a))
                .andExpect(jsonPath("$[?(@.id == " + id + ")].motivoDevolucao").value("Valor diferente do PDF"))
                .andExpect(jsonPath("$[0].analisadoPor").doesNotExist());

        // devolvida, a mesma nota pode ser enviada de novo
        int nova = ler(nota(a, c, "2026-08", "123", unidade, pdf()).andExpect(status().isCreated()), "$.id");
        assertThat(jdbc.queryForObject("SELECT criado_por FROM portal.envio WHERE id = ?", String.class, nova))
                .isEqualTo("portal:a@vigilancia.example");
    }

    private static byte[] xmlDaNota(String cnpj, String numero, String valor) {
        return """
                <NFSe xmlns="http://www.sped.fazenda.gov.br/nfse"><infNFSe Id="NFS1"><nNFSe>%s</nNFSe><emit><CNPJ>%s</CNPJ><xNome>Empresa</xNome></emit>
                <DPS><infDPS><dhEmi>2026-08-31T08:00:00-03:00</dhEmi><valores><vServPrest><vServ>%s</vServ></vServPrest></valores></infDPS></DPS></infNFSe></NFSe>
                """.formatted(numero, cnpj, valor).getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    private ResultActions notaComXml(Cookie sessao, int contrato, String numero, String unidade, byte[] xml) throws Exception {
        String dados = """
                {"contratoId":%d,"mesReferencia":"2026-08","numeroNota":"%s","dataEmissao":"2026-08-31","valorTotal":1234.56,"unidades":["%s"]}
                """.formatted(contrato, numero, unidade);
        return mvc.perform(multipart(PORTAL + "/notas").file(new MockMultipartFile("dados", "", "application/json", dados.getBytes()))
                .file(new MockMultipartFile("arquivo", "nota.pdf", "application/pdf", pdf()))
                .file(new MockMultipartFile("xml", "nota.xml", "text/xml", xml)).header("X-GRP-Portal", "1").cookie(sessao));
    }

    @Test
    void xmlDaNotaPreencheEConfereOsDados() throws Exception {
        String cnpj = "90550109000195";
        int empresa = fornecedor(cnpj, "Nota Xml Ltda");
        int c = contrato(empresa, 9559);
        Cookie a = ativar(convidar(empresa, "a@xml.example").convite());
        String unidade = unidade(a);

        MockMultipartFile lido = new MockMultipartFile("arquivo", "nota.xml", "text/xml", xmlDaNota(cnpj, "10", "1234.56"));
        mvc.perform(multipart(PORTAL + "/notas/leitura").file(lido).header("X-GRP-Portal", "1").cookie(a)).andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value("10")).andExpect(jsonPath("$.emissao").value("2026-08-31"))
                .andExpect(jsonPath("$.valor").value(1234.56)).andExpect(jsonPath("$.emitenteDocumento").value(cnpj));
        mvc.perform(multipart(PORTAL + "/notas/leitura").file(lido).header("X-GRP-Portal", "1")).andExpect(status().isUnauthorized());

        ResultActions confere = notaComXml(a, c, "010", unidade, xmlDaNota(cnpj, "10", "1234.56")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.arquivo.nome").value("nota.pdf")).andExpect(jsonPath("$.xml.nome").value("nota.xml"))
                .andExpect(jsonPath("$.divergencias", hasSize(0)));
        int arquivoXml = ler(confere, "$.xml.id");
        mvc.perform(get("/api/v1/envios-fornecedores/arquivos/" + arquivoXml).with(perfil("CONSULTA"))).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/octet-stream"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")));

        // diferente: por padrão aceita e mostra à Defensoria; pela regra, recusa
        int diferente = ler(notaComXml(a, c, "11", unidade, xmlDaNota("90550102000173", "12", "2000.00")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.divergencias", hasSize(3))), "$.id");
        mvc.perform(get("/api/v1/envios-fornecedores/" + diferente).with(perfil("CONSULTA")))
                .andExpect(jsonPath("$.envio.divergencias[1]").value("Valor: informado R$ 1.234,56, no XML R$ 2.000,00."));
        RegraDeTeste.com(jdbc, "PORTAL_XML_DIVERGENTE", "BLOQUEIA", () ->
                recusa(notaComXml(a, c, "13", unidade, xmlDaNota(cnpj, "14", "1234.56")), "Número: informado 13, no XML 14."));
        RegraDeTeste.com(jdbc, "PORTAL_XML_NOTA", "OBRIGATORIO", () -> {
            mvc.perform(get(PORTAL + "/formulario").cookie(a)).andExpect(jsonPath("$.exigeXml").value(true));
            recusa(nota(a, c, "2026-08", "15", unidade, pdf()), "arquivo de dados (XML)");
        });
        recusa(notaComXml(a, c, "16", unidade, "<a/>".getBytes()), "não é o XML de uma nota fiscal");

        // o PDF é conferido e lido ao ser escolhido: imagem com carimbo não é aceita
        byte[] emTexto = pdf("Numero da Nota: 77          Data de Emissao: 31/08/2026          Valor dos Servicos: R$ 2.000,00     CNPJ 90.550.109/0001-95", null);
        MockMultipartFile notaPdf = new MockMultipartFile("arquivo", "nota.pdf", "application/pdf", emTexto);
        mvc.perform(multipart(PORTAL + "/notas/leitura").file(notaPdf).header("X-GRP-Portal", "1").cookie(a)).andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value("77")).andExpect(jsonPath("$.emissao").value("2026-08-31"))
                .andExpect(jsonPath("$.valor").value(2000.0));
        MockMultipartFile carimbo = new MockMultipartFile("arquivo", "nota.pdf", "application/pdf",
                pdf("Documento digitalizado e assinado por Fulano de Tal em 31/08/2026, codigo de verificacao ABC123456789", null));
        recusa(mvc.perform(multipart(PORTAL + "/notas/leitura").file(carimbo).header("X-GRP-Portal", "1").cookie(a)), "imagem digitalizada");
        recusa(nota(a, c, "2026-08", "76", unidade, carimbo.getBytes()), "imagem digitalizada");
        documento(a, c, "2026-08", "FGTS", carimbo.getBytes()).andExpect(status().isCreated());
        // a diferença com o PDF só avisa, mesmo quando a do XML impede
        RegraDeTeste.com(jdbc, "PORTAL_XML_DIVERGENTE", "BLOQUEIA", () ->
                nota(a, c, "2026-08", "78", unidade, emTexto).andExpect(status().isCreated())
                        .andExpect(jsonPath("$.divergencias[0]").value("Número: informado 78, no PDF 77.")));
        RegraDeTeste.com(jdbc, "LEITURA_NOTA_PDF", "NAO_PERMITE", () -> {
            mvc.perform(multipart(PORTAL + "/notas/leitura").file(notaPdf).header("X-GRP-Portal", "1").cookie(a)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.numero").isEmpty());
            recusa(mvc.perform(multipart("/api/v1/notas-fiscais/leitura").file(notaPdf).with(perfil("OPERADOR"))), "desligada");
        });
        mvc.perform(multipart("/api/v1/notas-fiscais/leitura").file(notaPdf).with(perfil("OPERADOR"))).andExpect(jsonPath("$.numero").value("77"));
        recusa(mvc.perform(multipart("/api/v1/notas-fiscais/leitura").file(carimbo).with(perfil("OPERADOR"))), "não encontrou os dados");

        // o ateste lê o mesmo arquivo; a leitura é de quem altera contratos ou despesas
        mvc.perform(multipart("/api/v1/notas-fiscais/leitura").file(lido).with(perfil("OPERADOR"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.modelo").value("NFS-e nacional"));
        mvc.perform(multipart("/api/v1/notas-fiscais/leitura").file(lido).with(perfil("CONSULTA"))).andExpect(status().isForbidden());
    }

    @Test
    void cadaContratoPedeOsPropriosDocumentos() throws Exception {
        String url = "/api/v1/documentos-contratos";
        int empresa = fornecedor("90550106000151", "Copeiragem Portal Ltda");
        int c = contrato(empresa, 9553);
        int outro = contrato(empresa, 9554);
        Cookie a = ativar(convidar(empresa, "a@copeiragem.example").convite());
        String pedir = "{\"contratoId\":%d,\"tipos\":%s,\"inicio\":\"%s\"}";
        String doMes = PORTAL + "/contratos/" + c + "/documentos";

        // sem definição, aceita qualquer tipo da lista e não cobra nenhum
        mvc.perform(get(doMes).param("mes", "2026-08").cookie(a)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(6)))
                .andExpect(jsonPath("$[?(@.pedido == true)]", hasSize(0)));
        equipe(post(url), "OPERADOR", pedir.formatted(c, "[\"FGTS\"]", "2026-08")).andExpect(status().isForbidden());
        equipe(post(url), "GESTOR", pedir.formatted(c, "[]", "2026-08")).andExpect(status().isBadRequest());
        recusa(equipe(post(url), "GESTOR", pedir.formatted(c, "[\"OUTRO\"]", "2026-08")), "na lista");
        recusa(equipe(post(url), "GESTOR", pedir.formatted(c, "[\"FGTS\"]", "2025-08")), "dentro da vigência");
        int id = ler(equipe(post(url), "GESTOR", pedir.formatted(c, "[\"FGTS\"]", "2026-08")).andExpect(status().isOk())
                .andExpect(jsonPath("$.fornecedores[0]").value("Copeiragem Portal Ltda")), "$.documentos[0].id");
        recusa(equipe(post(url), "GESTOR", pedir.formatted(c, "[\"FGTS\"]", "2026-09")), "já pede");

        // vale a partir do mês escolhido, só naquele contrato, e a API recusa o que não foi pedido
        mvc.perform(get(doMes).param("mes", "2026-08").cookie(a)).andExpect(jsonPath("$[*].codigo", contains("FGTS", "OUTRO")))
                .andExpect(jsonPath("$[0].pedido").value(true)).andExpect(jsonPath("$[1].pedido").value(false));
        mvc.perform(get(doMes).param("mes", "2026-07").cookie(a)).andExpect(jsonPath("$", hasSize(6)));
        mvc.perform(get(PORTAL + "/contratos/" + outro + "/documentos").param("mes", "2026-08").cookie(a)).andExpect(jsonPath("$", hasSize(6)));
        recusa(documento(a, c, "2026-08", "MUNICIPAL", pdf()), "pedido neste contrato");
        documento(a, c, "2026-08", "FGTS", pdf()).andExpect(status().isCreated());
        documento(a, c, "2026-08", "OUTRO", pdf()).andExpect(status().isCreated());

        // tipo novo criado pelo Administrador em Tabelas entra só no contrato que o pedir
        equipe(post("/api/v1/listas-sistema/DOCUMENTO_PORTAL/itens"), "ADMINISTRADOR",
                "{\"descricao\":\"Folha de ponto\",\"inicio\":\"%s\",\"motivo\":\"Pedido do contrato\"}".formatted(java.time.LocalDate.now()))
                .andExpect(status().is2xxSuccessful());
        try {
            mvc.perform(get(doMes).param("mes", "2026-08").cookie(a)).andExpect(jsonPath("$", hasSize(2)));
            mvc.perform(get(url + "/tipos").with(perfil("GESTOR"))).andExpect(jsonPath("$[*].codigo", hasItem("FOLHA_DE_PONTO")))
                    .andExpect(jsonPath("$[*].codigo", not(hasItem("OUTRO"))));
            equipe(post(url), "GESTOR", pedir.formatted(c, "[\"FOLHA_DE_PONTO\"]", "2026-08")).andExpect(status().isOk());
            mvc.perform(get(doMes).param("mes", "2026-08").cookie(a)).andExpect(jsonPath("$[*].nome", hasItem("Folha de ponto")));
        } finally {
            jdbc.update("DELETE FROM comum.item_lista WHERE codigo = 'FOLHA_DE_PONTO'");
        }

        // o fim guarda o histórico; o passado não muda
        recusa(equipe(put(url + "/" + id + "/fim"), "GESTOR", "{\"aPartirDe\":\"2026-09\"}"), "já foi pedido");
        String proximo = java.time.YearMonth.now().plusMonths(1).toString();
        equipe(put(url + "/" + id + "/fim"), "GESTOR", "{\"aPartirDe\":\"" + proximo + "\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.documentos[?(@.id == " + id + ")].fim").value(java.time.YearMonth.now().toString()));
        recusa(equipe(put(url + "/" + id + "/fim"), "GESTOR", "{\"aPartirDe\":\"" + proximo + "\"}"), "já tem fim");
    }

    @Test
    void pagamentosSoDepoisDaLiberacao() throws Exception {
        int ano = 2044;
        List<Integer> ugs = ler(mvc.perform(get("/api/v1/unidades-gestoras").with(perfil("CONSULTA"))), "$[?(@.codigo == '420101')].id");
        int ug = ugs.getFirst();
        List<Integer> fontes = ler(mvc.perform(get("/api/v1/fontes-recurso").with(perfil("CONSULTA"))), "$[?(@.codigo == '1.500.10')].id");
        equipe(post("/api/v1/loas"), "GESTOR", "{\"exercicio\":%d}".formatted(ano)).andExpect(status().isCreated());
        int programa = criar("/api/v1/classificacoes-despesa", "{\"tipo\":\"PROGRAMA\",\"codigo\":\"4844\",\"descricao\":\"Programa Portal\"}");
        int acao = criar("/api/v1/classificacoes-despesa", "{\"tipo\":\"ACAO\",\"codigo\":\"5844\",\"descricao\":\"Ação Portal\"}");
        int dotacao = criar("/api/v1/loas/" + ano + "/dotacoes", """
                {"unidadeGestoraId":%d,"funcaoId":%d,"subfuncaoId":%d,"programaId":%d,"acaoId":%d,"naturezaId":%d,"fonteId":%d,"valor":5000}
                """.formatted(ug, classificacao("FUNCAO", "04"), classificacao("SUBFUNCAO", "122"), programa, acao,
                classificacao("NATUREZA", "3.3.90.30"), fontes.getFirst()));
        int pago = fornecedor("90550104000162", "Paga Portal Ltda");
        int outro = fornecedor("90550105000107", "Outra Portal Ltda");
        List<Integer> tipos = ler(mvc.perform(get("/api/v1/apoio-contratos").param("tipo", "CLASSIFICACAO").with(perfil("CONSULTA"))), "$[*].id");
        int despesa = criar("/api/v1/despesas-sem-contrato", """
                {"unidadeGestoraId":%d,"processoAdministrativo":"0000004444/2044","situacao":"EM_EXECUCAO","objeto":"Água",
                 "classificacaoId":%d,"fornecedorIds":[%d]}
                """.formatted(ug, tipos.getFirst(), pago));
        OrdemDaDespesaSemExigencia.ligar(jdbc);
        try {
            int empenho = criar("/api/v1/despesas-sem-contrato/" + despesa + "/empenhos", """
                    {"unidadeGestoraId":%d,"ano":2044,"numero":"44","dataEmissao":"2044-01-10","dotacaoId":%d,"fornecedorId":%d,"meses":{"1":900}}
                    """.formatted(ug, dotacao, pago));
            int nl = criar("/api/v1/empenhos/" + empenho + "/notas-lancamento",
                    "{\"ano\":2044,\"numero\":\"44\",\"data\":\"2044-02-05\",\"mesReferencia\":1,\"valor\":800}");
            int pd = criar("/api/v1/notas-lancamento/" + nl + "/programacoes-desembolso",
                    "{\"ano\":2044,\"numero\":\"44\",\"data\":\"2044-02-06\",\"valor\":800}");
            String atestes = "/api/v1/despesas-sem-contrato/" + despesa + "/atestes";
            int ateste = criar(atestes, """
                    {"competencia":"2026-01-01","tipoDocumento":"FATURA","numeroDocumento":"77","valorDocumento":800,
                     "dataAteste":"2026-02-03","atestante":"Rosa Dias, Diretora"}
                    """);
            equipe(post(atestes + "/" + ateste + "/atestado"), "ADMINISTRADOR", "").andExpect(status().isOk());
            criar("/api/v1/programacoes-desembolso/" + pd + "/pagamentos", """
                    {"atesteId":%d,"tipoDocumento":"FATURA","numeroDocumento":"77","dataPagamento":"2044-02-10","valorDocumento":800}
                    """.formatted(ateste));
        } finally {
            OrdemDaDespesaSemExigencia.desligar(jdbc);
        }

        Cookie a = ativar(convidar(pago, "paga@portal.example").convite());
        Cookie b = ativar(convidar(outro, "outra@portal.example").convite());
        recusa(mvc.perform(get(PORTAL + "/pagamentos").cookie(a)), "ainda não foi liberada");
        RegraDeTeste.com(jdbc, "PORTAL_CONSULTA_PAGAMENTOS", "PERMITE", () -> {
            mvc.perform(get(PORTAL + "/sessao").cookie(a)).andExpect(jsonPath("$.pagamentosLiberados").value(true));
            mvc.perform(get(PORTAL + "/pagamentos").cookie(a)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].origem").value(containsString("4444/2044")))
                    .andExpect(jsonPath("$[0].numeroDocumento").value("77")).andExpect(jsonPath("$[0].tipoDocumento").value(not("FATURA")))
                    .andExpect(jsonPath("$[0].valorLiquido").value(800));
            mvc.perform(get(PORTAL + "/pagamentos").cookie(b)).andExpect(jsonPath("$", hasSize(0)));
        });
    }

    private int criar(String url, String corpo) throws Exception {
        return ler(equipe(post(url), "ADMINISTRADOR", corpo).andExpect(status().isCreated()), "$.id");
    }

    private int classificacao(String tipo, String codigo) throws Exception {
        List<Integer> ids = ler(mvc.perform(get("/api/v1/classificacoes-despesa").param("tipo", tipo).with(perfil("CONSULTA"))),
                "$[?(@.codigo == '" + codigo + "')].id");
        return ids.getFirst();
    }
}

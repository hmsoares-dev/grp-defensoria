package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Duas pessoas abrem o mesmo registro: a segunda a gravar é avisada, e só grava por cima se quiser. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class EdicaoSimultaneaApiIT {

    private static final String CABECALHO = "X-GRP-Versao";

    @Autowired
    MockMvc mvc;

    private static RequestPostProcessor pessoa(String login) {
        return jwt().jwt(j -> j.subject(login)).authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"));
    }

    private static final RequestPostProcessor ANA = pessoa("ana.edicao");
    private static final RequestPostProcessor BIA = pessoa("bia.edicao");

    private static String unico() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private ResultActions gravar(String url, RequestPostProcessor quem, String versao, String corpo) throws Exception {
        var r = put(url).with(quem).contentType(MediaType.APPLICATION_JSON).content(corpo);
        return mvc.perform(versao == null ? r : r.header(CABECALHO, versao));
    }

    private String criar(String url, String corpo) throws Exception {
        return mvc.perform(post(url).with(ANA).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    private String ler(String url) throws Exception {
        return mvc.perform(get(url).with(ANA)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static String versao(String json) {
        return JsonPath.read(json, "$.versao");
    }

    /** Bia grava primeiro; Ana, que abriu a mesma versão, é avisada, e depois grava por cima. */
    private void conferir(String url, String versaoAberta, String corpoBia, String corpoAna) throws Exception {
        gravar(url, BIA, versaoAberta, corpoBia).andExpect(status().is2xxSuccessful());
        String conflito = gravar(url, ANA, versaoAberta, corpoAna).andExpect(status().isConflict())
                .andExpect(jsonPath("$.alteradoPor").value("bia.edicao"))
                .andExpect(jsonPath("$.alteradoEm").exists())
                .andReturn().getResponse().getContentAsString();
        String atual = JsonPath.read(conflito, "$.versaoAtual");
        assertThat(atual).isNotEqualTo(versaoAberta);
        gravar(url, ANA, atual, corpoAna).andExpect(status().is2xxSuccessful());
    }

    @Test
    void avisaQuemGravaPorUltimoENaoGravaNada() throws Exception {
        String corpo = "{\"tipo\":\"CENTRO_CUSTO\",\"descricao\":\"%s\"}";
        String nome = "Centro " + unico();
        String criado = criar("/api/v1/apoio-contratos", corpo.formatted(nome));
        String url = "/api/v1/apoio-contratos/" + JsonPath.read(criado, "$.id");
        String alterar = "{\"descricao\":\"%s\",\"ativo\":true}";

        // a resposta de cada gravação já traz a versão nova: dá para gravar duas vezes seguidas sem reabrir
        String v2 = versao(gravar(url, BIA, versao(criado), alterar.formatted(nome + " B")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        String v3 = versao(gravar(url, BIA, v2, alterar.formatted(nome + " C")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(List.of(versao(criado), v2, v3)).doesNotHaveDuplicates();

        gravar(url, ANA, versao(criado), alterar.formatted(nome + " A")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Registro alterado por outra pessoa"))
                .andExpect(jsonPath("$.alteradoPor").value("bia.edicao"))
                .andExpect(jsonPath("$.versaoAtual").value(v3));
        String lista = ler("/api/v1/apoio-contratos?tipo=CENTRO_CUSTO");
        assertThat(lista).contains(nome + " C").doesNotContain(nome + " A");

        gravar(url, ANA, v3, alterar.formatted(nome + " A")).andExpect(status().isOk())
                .andExpect(jsonPath("$.descricao").value(nome + " A"));
    }

    @Test
    void mudarSoAListaDeDentroTambemConta() throws Exception {
        String s = unico();
        String cadastro = criar("/api/v1/unidades", """
                {"nome":"Unidade %s","tipo":"UNIDADE","noPortal":false,"inicio":"2020-01-01","motivo":"Teste"}""".formatted(s));
        String unidade = criar("/api/v1/frota/unidades", "{\"unidadeDefensoriaId\":%d,\"ativa\":true,\"usaAplicativo\":true}"
                .formatted((Integer) JsonPath.read(cadastro, "$.id")));
        String atestado = criar("/api/v1/frota/atestados", "{\"tipo\":\"APLICATIVO\",\"unidadeId\":%d,\"ano\":2026,\"mes\":3}"
                .formatted((Integer) JsonPath.read(unidade, "$.id")));
        String url = "/api/v1/frota/atestados/" + JsonPath.read(atestado, "$.resumo.id");
        String corpo = """
                {"houveUtilizacao":true,"corridas":[{"data":"2026-03-10","numeroChamado":"%s","solicitante":"Bia",
                 "passageiro":"Bia","origem":"A","destino":"B","justificativa":"Audiência","km":1,"valor":10}]}""";
        gravar(url, BIA, versao(atestado), corpo.formatted("0")).andExpect(status().isOk());
        // daqui em diante só as corridas mudam
        conferir(url, versao(ler(url)), corpo.formatted("1"), corpo.formatted("2"));
    }

    @Test
    void cadastroQueAindaNaoExistiaQuandoATelaAbriu() throws Exception {
        String url = "/api/v1/licitacoes/pncp/unidades/2";
        String bia = "{\"cnpjOrgao\":\"08.036.157/0001-89\",\"codigoUnidade\":\"111\"}";
        List<String> atual = JsonPath.read(ler("/api/v1/licitacoes/pncp"), "$.unidades[?(@.unidadeGestoraId == 2)].versao");
        gravar(url, BIA, atual.isEmpty() ? "novo" : atual.getFirst(), bia).andExpect(status().isOk());
        gravar(url, ANA, "novo", bia.replace("111", "222")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.alteradoPor").value("bia.edicao"));
        assertThat(ler("/api/v1/licitacoes/pncp")).contains("\"111\"").doesNotContain("\"222\"");
    }

    @Test
    void perfisUnidadesGestorasEFornecedores() throws Exception {
        String s = unico();
        String perfil = "{\"nome\":\"Perfil " + s + "\",\"descricao\":\"%s\",\"acessos\":{\"receita\":\"CONSULTA\"}}";
        String criado = criar("/api/v1/perfis", perfil.formatted("x"));
        conferir("/api/v1/perfis/" + JsonPath.read(criado, "$.id"), versao(criado), perfil.formatted("b"), perfil.formatted("a"));

        List<String> ug = JsonPath.read(ler("/api/v1/tabelas/unidades-gestoras"), "$[?(@.id == 3)].versao");
        String corpoUg = "{\"nome\":\"EDEPE\",\"sigla\":\"%s\",\"ativa\":true,\"usaReceita\":true,\"usaOrcamento\":true,\"usaContratos\":true}";
        conferir("/api/v1/tabelas/unidades-gestoras/3", ug.getFirst(), corpoUg.formatted("EDEP"), corpoUg.formatted("EDEPE"));

        String forn = "{\"tipoPessoa\":\"JURIDICA\",\"documento\":\"83916527000198\",\"nome\":\"Papelaria %s\",\"ativo\":true}";
        String f = criar("/api/v1/fornecedores", forn.formatted(s));
        conferir("/api/v1/fornecedores/" + JsonPath.read(f, "$.id"), versao(f), forn.formatted("B"), forn.formatted("A"));
    }

    @Test
    void semAVersaoGravaComoAntes() throws Exception {
        String criado = criar("/api/v1/apoio-contratos",
                "{\"tipo\":\"CENTRO_CUSTO\",\"descricao\":\"Centro " + unico() + "\"}");
        gravar("/api/v1/apoio-contratos/" + JsonPath.read(criado, "$.id"), BIA, null,
                "{\"descricao\":\"Centro " + unico() + "\"}").andExpect(status().isOk());
    }
}

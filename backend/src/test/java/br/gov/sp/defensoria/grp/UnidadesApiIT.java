package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.gov.sp.defensoria.grp.unidades.UnidadesDaDefensoria;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Unidades da Defensoria: endereço, Regional, Unidade dentro de outra, mudanças com data e uso nos outros módulos. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class UnidadesApiIT {

    private static final String URL = "/api/v1/unidades";
    private static final String ENDERECO = """
            "cep":"13010111","logradouro":"Rua Barão de Jaguara","numero":"100","complemento":"2º andar","bairro":"Centro",
            "municipio":"Campinas","uf":"sp",""";

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    UnidadesDaDefensoria cadastro;

    private final String s = UUID.randomUUID().toString().substring(0, 6);

    private ResultActions enviar(MockHttpServletRequestBuilder r, String papel, String corpo) throws Exception {
        return mvc.perform(r.contentType(MediaType.APPLICATION_JSON).content(corpo)
                .with(jwt().jwt(j -> j.subject("unidades." + papel.toLowerCase())).authorities(new SimpleGrantedAuthority("ROLE_" + papel))));
    }

    private void recusa(MockHttpServletRequestBuilder r, String corpo, String mensagem) throws Exception {
        enviar(r, "GESTOR", corpo).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.detail").value(containsString(mensagem)));
    }

    private long criar(String corpo) throws Exception {
        return criar(URL, "GESTOR", corpo);
    }

    private long criar(String url, String papel, String corpo) throws Exception {
        return ((Number) JsonPath.read(enviar(post(url), papel, corpo).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    private long regional(String nome) throws Exception {
        return criar("{\"regional\":true,\"nome\":\"%s %s\",\"inicio\":\"2020-01-01\",\"motivo\":\"Teste\"}".formatted(nome, s));
    }

    private String json(String nome, String extra, LocalDate inicio) {
        return """
                {"nome":"%s %s","tipo":"UNIDADE",%s"noPortal":false,"inicio":"%s","motivo":"Portaria 10"}"""
                .formatted(nome, s, extra, inicio);
    }

    private String json(String nome, String extra) {
        return json(nome, extra, LocalDate.of(2020, 1, 1));
    }

    private ResultActions ver(long id) throws Exception {
        return enviar(get(URL + "/" + id), "GESTOR", "").andExpect(status().isOk());
    }

    @Test
    void enderecoRegionalEUnidadeDentroDeOutra() throws Exception {
        long campinas = regional("Regional Campinas");
        long santos = regional("Regional Santos");
        long mae = criar(json("Unidade Campinas", ENDERECO + "\"regionalId\":" + campinas + ","));
        ver(mae).andExpect(jsonPath("$.unidade.endereco").value("Rua Barão de Jaguara, 100, 2º andar - Centro - Campinas/SP - CEP 13010-111"))
                .andExpect(jsonPath("$.unidade.enderecoCompleto").value(true))
                .andExpect(jsonPath("$.unidade.regionalNome").value("Regional Campinas " + s))
                .andExpect(jsonPath("$.unidade.tipoNome").value("Unidade"))
                .andExpect(jsonPath("$.unidade.situacao").value("EM_USO"));
        // o banco monta o mesmo endereço que a tela
        assertThat(jdbc.queryForObject("SELECT endereco FROM unidades.unidade_atual WHERE id = ?", String.class, mae))
                .isEqualTo("Rua Barão de Jaguara, 100, 2º andar - Centro - Campinas/SP - CEP 13010-111");

        // quem fica dentro de outra usa a Regional dela, em qualquer nível, mesmo que outra seja informada
        long posto = criar(json("Posto Campinas", "\"superiorId\":%d,\"regionalId\":%d,".formatted(mae, santos)));
        long sala = criar(json("Sala do Posto", "\"superiorId\":" + posto + ","));
        ver(sala).andExpect(jsonPath("$.unidade.regionalId").value((int) campinas))
                .andExpect(jsonPath("$.unidade.superiorNome").value("Posto Campinas " + s))
                .andExpect(jsonPath("$.unidade.enderecoCompleto").value(false));
        assertThat(jdbc.queryForObject("SELECT unidades.regional_de(?)", Long.class, sala)).isEqualTo(campinas);

        // sem voltas nem ligações do tipo errado
        recusa(put(URL + "/" + mae), json("Unidade Campinas", "\"superiorId\":" + sala + ","), "fica dentro dela");
        recusa(put(URL + "/" + mae), json("Unidade Campinas", "\"superiorId\":" + mae + ","), "é a própria Unidade");
        recusa(post(URL), json("Outra", "\"superiorId\":" + campinas + ","), "Escolha a Unidade superior na lista.");
        recusa(post(URL), json("Outra", "\"regionalId\":" + mae + ","), "Escolha a Regional na lista.");
        recusa(post(URL), json("unidade campinas", ""), "Já existe a Unidade");
        recusa(post(URL), json("Outra", "\"cep\":\"123\","), "CEP inválido");
        recusa(post(URL), "{\"nome\":\"Outra\",\"tipo\":\"INVENTADO\",\"inicio\":\"2020-01-01\",\"motivo\":\"x\"}", "Escolha o tipo na lista.");
        recusa(post(URL), "{\"nome\":\"Outra\",\"tipo\":\"UNIDADE\",\"motivo\":\"x\"}", "Informe a data de início.");

        // a Regional muda na Unidade de cima e vale para as de dentro
        enviar(put(URL + "/" + mae), "GESTOR", json("Unidade Campinas", ENDERECO + "\"regionalId\":" + santos + ",")).andExpect(status().isNoContent());
        ver(sala).andExpect(jsonPath("$.unidade.regionalId").value((int) santos));
        ver(mae).andExpect(jsonPath("$.periodos", hasSize(1)));

        // Unidade usada não é excluída; a que nada usa, sim
        recusa(delete(URL + "/" + posto), "", "Use “Deixar de usar”");
        enviar(delete(URL + "/" + sala), "GESTOR", "").andExpect(status().isNoContent());
        enviar(get(URL + "/" + sala), "GESTOR", "").andExpect(status().isNotFound());
    }

    @Test
    void mudancaComDataGuardaOHistorico() throws Exception {
        LocalDate hoje = LocalDate.now();
        long id = criar(json("Unidade Mudança", ENDERECO));
        String base = URL + "/" + id;
        recusa(put(base + "/mudanca"), json("Unidade Mudança", ENDERECO, hoje), "Nada mudou");
        recusa(put(base + "/mudanca"), json("Unidade Nova", ENDERECO, LocalDate.of(2020, 1, 1)), "depois de 01/01/2020");

        // mudança que já aconteceu: o endereço antigo continua no histórico
        enviar(put(base + "/mudanca"), "GESTOR", json("Unidade Mudança", "\"logradouro\":\"Rua Nova\",\"numero\":\"5\",", LocalDate.of(2024, 5, 2)))
                .andExpect(status().isNoContent());
        ver(id).andExpect(jsonPath("$.unidade.endereco").value("Rua Nova, 5")).andExpect(jsonPath("$.periodos", hasSize(2)))
                .andExpect(jsonPath("$.periodos[1].fim").value("2024-05-01"))
                .andExpect(jsonPath("$.periodos[1].endereco").value(containsString("Barão de Jaguara")));

        // mudança futura não aparece antes da hora, é uma por vez e pode ser cancelada
        LocalDate futura = hoje.plusDays(30);
        enviar(put(base + "/mudanca"), "GESTOR", json("Unidade Futura", "", futura)).andExpect(status().isNoContent());
        ver(id).andExpect(jsonPath("$.unidade.nome").value("Unidade Mudança " + s))
                .andExpect(jsonPath("$.unidade.mudancaMarcada").value(futura.toString()));
        assertThat(cadastro.nomes()).containsEntry(id, "Unidade Mudança " + s);
        recusa(put(base + "/mudanca"), json("Unidade Outra", "", futura.plusDays(1)), "Já há uma mudança marcada");
        enviar(post(base + "/cancelamento-mudanca"), "GESTOR", "").andExpect(status().isNoContent());
        ver(id).andExpect(jsonPath("$.periodos", hasSize(2))).andExpect(jsonPath("$.periodos[0].fim").isEmpty());
        recusa(post(base + "/cancelamento-mudanca"), "", "Não há mudança marcada");

        // encerrar, também com data futura, e voltar a usar
        long dentro = criar(json("Posto da Mudança", "\"superiorId\":" + id + ","));
        String encerrar = "{\"aPartirDe\":\"%s\",\"motivo\":\"Prédio fechado\"}";
        recusa(put(base + "/encerramento"), encerrar.formatted(hoje), "Há 1 Unidade ligada a esta");
        enviar(delete(URL + "/" + dentro), "GESTOR", "").andExpect(status().isNoContent());
        enviar(put(base + "/encerramento"), "GESTOR", encerrar.formatted(futura)).andExpect(status().isNoContent());
        ver(id).andExpect(jsonPath("$.unidade.situacao").value("EM_USO")).andExpect(jsonPath("$.unidade.mudancaMarcada").value(futura.toString()));
        enviar(post(base + "/cancelamento-mudanca"), "GESTOR", "").andExpect(status().isNoContent());
        enviar(put(base + "/encerramento"), "GESTOR", encerrar.formatted(hoje)).andExpect(status().isNoContent());
        ver(id).andExpect(jsonPath("$.unidade.situacao").value("ENCERRADA")).andExpect(jsonPath("$.periodos[0].motivoFim").value("Prédio fechado"));
        recusa(put(base + "/encerramento"), encerrar.formatted(hoje.plusDays(1)), "já não está em uso");
        recusa(post(URL), json("Posto", "\"superiorId\":" + id + ","), "não está em uso");
        enviar(put(base + "/mudanca"), "GESTOR", json("Unidade Mudança", "", hoje.plusDays(1))).andExpect(status().isNoContent());
        ver(id).andExpect(jsonPath("$.unidade.situacao").value("ENCERRADA")).andExpect(jsonPath("$.periodos", hasSize(3)));
        enviar(post(base + "/cancelamento-mudanca"), "GESTOR", "").andExpect(status().isNoContent());
        // continua encerrada: a mudança cancelada era a volta ao uso
        ver(id).andExpect(jsonPath("$.periodos[0].motivoFim").value("Prédio fechado"));
    }

    @Test
    void acessoRegrasEPortal() throws Exception {
        enviar(get(URL), "CONSULTA", "").andExpect(status().isOk());
        enviar(post(URL), "OPERADOR", json("X", "")).andExpect(status().isForbidden());
        enviar(put(URL + "/1"), "CONSULTA", "{}").andExpect(status().isForbidden());

        RegraDeTeste.com(jdbc, "UNIDADE_REGIONAL", "EXIGE", () -> recusa(post(URL), json("Sem Regional", ENDERECO), "Informe a Regional"));
        RegraDeTeste.com(jdbc, "UNIDADE_ENDERECO", "EXIGE", () -> recusa(post(URL), json("Sem Endereço", "\"logradouro\":\"Rua A\","), "Informe o endereço completo"));

        // o fornecedor só escolhe entre as que estão marcadas para o portal e em uso
        LocalDate hoje = LocalDate.now();
        int antes = cadastro.doPortal(hoje).size();
        long id = criar(json("Unidade Portal", "").replace("\"noPortal\":false", "\"noPortal\":true"));
        assertThat(cadastro.doPortal(hoje)).hasSize(antes + 1).containsValue("Unidade Portal " + s);
        enviar(put(URL + "/" + id), "GESTOR", json("Unidade Portal", "")).andExpect(status().isNoContent());
        assertThat(cadastro.doPortal(hoje)).hasSize(antes).doesNotContainValue("Unidade Portal " + s);
    }

    @Test
    void regionalDeVariasUnidadesDeUmaVez() throws Exception {
        long regional = regional("Regional Várias");
        long a = criar(json("Várias A", ""));
        long b = criar(json("Várias B", ""));
        String corpo = "{\"ids\":[%d,%d],\"regionalId\":%d}".formatted(a, b, regional);
        enviar(post(URL + "/regional"), "OPERADOR", corpo).andExpect(status().isForbidden());
        enviar(post(URL + "/regional"), "GESTOR", corpo).andExpect(status().isNoContent());
        ver(b).andExpect(jsonPath("$.unidade.regionalId").value((int) regional)).andExpect(jsonPath("$.periodos", hasSize(1)));
        recusa(post(URL + "/regional"), corpo, "já tem Regional");
    }

    @Test
    void unidadesQueJaExistiamVieramParaOCadastro() throws Exception {
        String lista = enviar(get(URL), "CONSULTA", "").andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(JsonPath.<List<String>>read(lista, "$[?(@.codigo == 'FRANCA_FORUM')].superiorNome")).containsExactly("Unidade Franca");
        assertThat(JsonPath.<List<String>>read(lista, "$[?(@.codigo == 'OSASCO_FORUM_CRIMINAL')].superiorNome")).containsExactly((String) null);
        assertThat(JsonPath.<List<String>>read(lista, "$[?(@.codigo == 'SEDE_RUA_BOA_VISTA_200')].endereco"))
                .containsExactly("Rua Boa Vista, 200 - São Paulo/SP");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM comum.item_lista WHERE lista = 'UNIDADE_DEFENSORIA'", Integer.class)).isZero();
    }

    @Test
    void imoveisDaUnidadeESuaRegional() throws Exception {
        long campinas = regional("Regional A");
        long santos = regional("Regional B");
        long a = criar(json("Unidade A", "\"regionalId\":" + campinas + ","));
        long b = criar(json("Unidade B", "\"regionalId\":" + santos + ","));
        Integer proprio = jdbc.queryForObject("SELECT id FROM imoveis.item_apoio WHERE codigo = 'PROPRIO'", Integer.class);
        String imovel = "{\"nome\":\"Prédio " + s + "\",\"municipio\":\"Campinas\",\"tipoImovelId\":" + proprio + ",\"regionalId\":%s,\"unidades\":[%s]}";
        recusa(post("/api/v1/imoveis"), imovel.formatted("null", campinas), "Escolha a Unidade na lista.");
        recusa(post("/api/v1/imoveis"), imovel.formatted(a, ""), "Escolha a Regional na lista.");

        // com Unidades de uma Regional só, vale a delas; com duas, a escolhida na tela
        long id = criar("/api/v1/imoveis", "GESTOR", imovel.formatted(santos, a));
        enviar(get("/api/v1/imoveis/" + id), "GESTOR", "").andExpect(jsonPath("$.regional").value("Regional A " + s))
                .andExpect(jsonPath("$.unidades[0].nome").value("Unidade A " + s));
        enviar(put("/api/v1/imoveis/" + id), "GESTOR", imovel.formatted(santos, a + "," + b)).andExpect(status().isOk())
                .andExpect(jsonPath("$.regional").value("Regional B " + s)).andExpect(jsonPath("$.unidades", hasSize(2)));

        ver(a).andExpect(jsonPath("$.usos.imoveis[0].nome").value("Prédio " + s)).andExpect(jsonPath("$.usos.responsaveis", hasSize(0)))
                .andExpect(jsonPath("$.usos.verFrota").value(true)).andExpect(jsonPath("$.usos.frota").isEmpty());
        recusa(delete(URL + "/" + a), "", "já foi usada no GRP");
        // quem não tem acesso ao módulo Unidades só lê a lista
        enviar(get(URL + "/" + a), "PERFIL_QUE_NAO_EXISTE", "").andExpect(status().isForbidden());
    }
}

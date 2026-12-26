package br.gov.sp.defensoria.grp;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Inclusão de naturezas de receita e fontes de recurso. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class CadastroClassificacaoApiIT {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    static RequestPostProcessor gestor() {
        return jwt().jwt(j -> j.subject("gestor.teste")).authorities(new SimpleGrantedAuthority("ROLE_GESTOR"));
    }

    static RequestPostProcessor administrador() {
        return jwt().jwt(j -> j.subject("admin.teste")).authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"));
    }

    static RequestPostProcessor operador() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_OPERADOR"));
    }

    @Test
    void incluiNaturezaERecusaCodigoRepetido() throws Exception {
        String corpo = """
                {"codigo":"9111.22.33","descricao":"Nova taxa de teste","vigenciaInicio":"2027-01-01"}
                """;
        mvc.perform(post("/api/v1/naturezas-receita").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo").value("9111.22.33"))
                .andExpect(jsonPath("$.descricao").value("Nova taxa de teste"))
                .andExpect(jsonPath("$.analitica").value(true));

        mvc.perform(post("/api/v1/naturezas-receita").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Já existe natureza de receita com o código 9111.22.33."));
    }

    @Test
    void recusaNaturezaComCodigoForaDoFormatoEVigenciaInvertida() throws Exception {
        mvc.perform(post("/api/v1/naturezas-receita").with(administrador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigo":"91","descricao":"","vigenciaInicio":"2027-01-01"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.codigo").value("Use o formato 0000.00.00"))
                .andExpect(jsonPath("$.campos.descricao").value("Informe a descrição"));

        mvc.perform(post("/api/v1/naturezas-receita").with(administrador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigo":"9111.22.44","descricao":"X","vigenciaInicio":"2027-01-01","vigenciaFim":"2026-01-01"}
                                """))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void incluiFonteERecusaCodigoRepetido() throws Exception {
        String corpo = """
                {"codigo":"999.888.777","descricao":"Convênio de teste"}
                """;
        mvc.perform(post("/api/v1/fontes-recurso").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.descricao").value("Convênio de teste"))
                .andExpect(jsonPath("$.ativa").value(true));

        mvc.perform(post("/api/v1/fontes-recurso").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void soAdministradorIncluiCadastros() throws Exception {
        mvc.perform(post("/api/v1/fontes-recurso").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigo":"999.888.665","descricao":"Sem permissão"}
                                """))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/fontes-recurso").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigo":"999.888.666","descricao":"Sem permissão"}
                                """))
                .andExpect(status().isForbidden());
    }

    private long incluir(String caminho, String corpo) throws Exception {
        String resposta = mvc.perform(post(caminho).with(administrador()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(resposta, "$.id")).longValue();
    }

    private long natureza(String codigo) throws Exception {
        return incluir("/api/v1/naturezas-receita",
                "{\"codigo\":\"%s\",\"descricao\":\"Teste\",\"vigenciaInicio\":\"2026-01-01\"}".formatted(codigo));
    }

    private long fonte(String codigo) throws Exception {
        return incluir("/api/v1/fontes-recurso", "{\"codigo\":\"%s\",\"descricao\":\"Teste\"}".formatted(codigo));
    }

    @Test
    void alteraEExcluiNaturezaSemUso() throws Exception {
        long id = natureza("9222.00.01");
        mvc.perform(put("/api/v1/naturezas-receita/" + id).with(administrador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigo":"9222.00.02","descricao":" Corrigida ","analitica":false,
                                 "vigenciaInicio":"2026-01-01","vigenciaFim":"2026-12-31"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value("9222.00.02"))
                .andExpect(jsonPath("$.descricao").value("Corrigida"))
                .andExpect(jsonPath("$.analitica").value(false))
                .andExpect(jsonPath("$.vigenciaFim").value("2026-12-31"));
        // Código de outra natureza
        mvc.perform(put("/api/v1/naturezas-receita/" + id).with(administrador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"1122.01.11\",\"descricao\":\"X\",\"vigenciaInicio\":\"2026-01-01\"}"))
                .andExpect(status().isUnprocessableContent());

        mvc.perform(delete("/api/v1/naturezas-receita/" + id).with(administrador())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/naturezas-receita/" + id).with(administrador())).andExpect(status().isNotFound());
    }

    @Test
    void naturezaEFonteComLancamentoNaoSaoExcluidas() throws Exception {
        long natureza = natureza("9222.00.03");
        long fonte = fonte("999.222.003");
        long ug = jdbc.queryForObject("SELECT min(id) FROM comum.unidade_gestora WHERE ativa", Long.class);
        incluir("/api/v1/arrecadacoes", """
                {"unidadeGestoraId":%d,"dataCredito":"2026-03-10","naturezaId":%d,"fonteId":%d,"valor":10.00,"tipoDocumento":"OUTRO"}
                """.formatted(ug, natureza, fonte));

        mvc.perform(delete("/api/v1/naturezas-receita/" + natureza).with(administrador()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("já é usada em: lançamentos de receita")));
        mvc.perform(delete("/api/v1/fontes-recurso/" + fonte).with(administrador()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("já é usada em: lançamentos de receita")));
        // O nome da fonte usada pode mudar, com motivo: o anterior fica no histórico
        mudarFonte(fonte, "{\"codigo\":\"9.222.04\",\"descricao\":\"X\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("Informe o motivo")));
        mudarFonte(fonte, "{\"codigo\":\"9.222.04\",\"descricao\":\"Nova descrição\",\"ativa\":false,\"motivo\":\"Portaria\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value("9.222.04"))
                .andExpect(jsonPath("$.descricao").value("Nova descrição"))
                .andExpect(jsonPath("$.ativa").value(false));
    }

    private ResultActions mudarFonte(long id, String corpo) throws Exception {
        return mvc.perform(put("/api/v1/fontes-recurso/" + id).with(administrador())
                .contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    @Test
    void nomeDaFonteMudaNaDataMarcadaEGuardaOHistorico() throws Exception {
        long fonte = fonte("9.333.01");
        long outra = fonte("9.333.02");
        LocalDate hoje = LocalDate.now();
        String corpo = "{\"codigo\":\"%s\",\"descricao\":\"%s\",\"aPartirDe\":\"%s\",\"motivo\":\"Portaria 1\"}";

        mudarFonte(fonte, corpo.formatted("9.333.03", "Ontem", hoje.minusDays(1))).andExpect(status().isUnprocessableContent());
        mudarFonte(fonte, corpo.formatted("9.333.02", "Repetida", hoje)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Já existe fonte de recurso com o código 9.333.02."));

        // marcada para o futuro: hoje continua o nome atual
        mudarFonte(fonte, corpo.formatted("9.333.03", "Futura", hoje.plusDays(10))).andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value("9.333.01"))
                .andExpect(jsonPath("$.nomenclaturas.length()").value(2))
                .andExpect(jsonPath("$.nomenclaturas[0].codigo").value("9.333.03"))
                .andExpect(jsonPath("$.nomenclaturas[1].fim").value(hoje.plusDays(9).toString()));
        mudarFonte(fonte, corpo.formatted("9.333.04", "Outra", hoje.plusDays(20))).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("já tem uma mudança marcada")));
        mudarFonte(outra, corpo.formatted("9.333.03", "Repetida", hoje)).andExpect(status().isUnprocessableContent());

        // chegado o dia, o nome novo aparece sozinho em todo o sistema
        jdbc.update("UPDATE receita.nomenclatura_fonte SET inicio = inicio - 20, fim = fim - 20 WHERE fonte_id = ?", fonte);
        mvc.perform(get("/api/v1/fontes-recurso").with(administrador()))
                .andExpect(jsonPath("$[?(@.id == %d)].codigo".formatted(fonte)).value("9.333.03"))
                .andExpect(jsonPath("$[?(@.id == %d)].descricao".formatted(fonte)).value("Futura"));

        // desistir antes de começar volta ao que era
        mudarFonte(fonte, corpo.formatted("9.333.05", "Desistida", hoje.plusDays(5))).andExpect(status().isOk());
        String cancelar = "/api/v1/fontes-recurso/" + fonte + "/mudanca-marcada";
        mvc.perform(delete(cancelar).with(gestor())).andExpect(status().isForbidden());
        mvc.perform(delete(cancelar).with(administrador())).andExpect(status().isOk())
                .andExpect(jsonPath("$.nomenclaturas[0].codigo").value("9.333.03"))
                .andExpect(jsonPath("$.nomenclaturas[0].fim").doesNotExist());
        mvc.perform(delete(cancelar).with(administrador())).andExpect(status().isUnprocessableContent());
    }

    @Test
    void fontesSeguemANomenclaturaDaFazenda() throws Exception {
        mvc.perform(get("/api/v1/fontes-recurso").with(gestor()))
                .andExpect(jsonPath("$[?(@.codigo == '1.500.10')].descricao").value("Recursos não Vinculados de Impostos"))
                .andExpect(jsonPath("$[?(@.codigo == '1.759.30')].descricao").value("Recursos Vinculados a Fundos"))
                .andExpect(jsonPath("$[?(@.codigo == '1.760.20')].descricao").value("Recursos de Emolumentos, Taxas e Custas"))
                .andExpect(jsonPath("$[?(@.codigo == '1.760.20')].nomenclaturas[1].codigo").value("176.020.002"))
                .andExpect(jsonPath("$[?(@.codigo in ['001.001.001', '002.001.055', '043.001.078', '1.799.20', '2.500.10'])]").isEmpty());
    }

    @Test
    void fonteEmFiltroSoSaiDepoisDoFiltro() throws Exception {
        long natureza = natureza("9222.00.05");
        long fonte = fonte("999.222.005");
        long filtro = incluir("/api/v1/tabelas/filtros-receita", """
                {"nome":"Filtro de exclusão","pares":[{"fonteId":%d,"naturezaId":%d}]}
                """.formatted(fonte, natureza));
        mvc.perform(delete("/api/v1/fontes-recurso/" + fonte).with(administrador()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("Filtro de exclusão")));

        mvc.perform(delete("/api/v1/tabelas/filtros-receita/" + filtro).with(gestor())).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/tabelas/filtros-receita/" + filtro).with(administrador())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/tabelas/filtros-receita/" + filtro).with(administrador())).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/fontes-recurso/" + fonte).with(administrador())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/naturezas-receita/" + natureza).with(administrador())).andExpect(status().isNoContent());
    }

    @Test
    void fonteUsadaNoOrcamentoNaoEExcluida() throws Exception {
        long fonte = fonte("999.222.006");
        long ug = jdbc.queryForObject("SELECT min(id) FROM comum.unidade_gestora WHERE ativa", Long.class);
        long classificacao = jdbc.queryForObject("SELECT min(id) FROM orcamento.classificacao_despesa", Long.class);
        jdbc.update("""
                INSERT INTO orcamento.proposta_orcamentaria (exercicio, unidade_gestora_id, funcao_id, subfuncao_id,
                    programa_id, acao_id, natureza_id, fonte_id, valor_pos, valor_ploa, criado_por)
                VALUES (2039, ?, ?, ?, ?, ?, ?, ?, 1, 1, 'teste')
                """, ug, classificacao, classificacao, classificacao, classificacao, classificacao, fonte);
        try {
            mvc.perform(delete("/api/v1/fontes-recurso/" + fonte).with(administrador()))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.detail").value(containsString("já é usada em: POS/PLOA")));
        } finally {
            jdbc.update("DELETE FROM orcamento.proposta_orcamentaria WHERE exercicio = 2039");
        }
    }

    @Test
    void soAdministradorAlteraEExclui() throws Exception {
        long fonte = fonte("999.222.007");
        for (RequestPostProcessor perfil : new RequestPostProcessor[] {gestor(), operador()}) {
            mvc.perform(put("/api/v1/fontes-recurso/" + fonte).with(perfil).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"codigo\":\"999.222.007\",\"descricao\":\"X\"}")).andExpect(status().isForbidden());
            mvc.perform(delete("/api/v1/fontes-recurso/" + fonte).with(perfil)).andExpect(status().isForbidden());
            mvc.perform(delete("/api/v1/naturezas-receita/1").with(perfil)).andExpect(status().isForbidden());
        }
    }
}

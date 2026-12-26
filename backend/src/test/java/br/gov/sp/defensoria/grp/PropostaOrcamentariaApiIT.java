package br.gov.sp.defensoria.grp;

import static br.gov.sp.defensoria.grp.OrcamentoLoaApiIT.administrador;
import static br.gov.sp.defensoria.grp.OrcamentoLoaApiIT.gestor;
import static br.gov.sp.defensoria.grp.OrcamentoLoaApiIT.operador;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

/** POS e PLOA por dotação, comparadas com a LOA aprovada. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class PropostaOrcamentariaApiIT {

    @Autowired
    MockMvc mvc;

    private long id(String tipo, String codigo) throws Exception {
        String json = mvc.perform(get("/api/v1/classificacoes-despesa").param("tipo", tipo).with(operador()))
                .andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@.codigo == '" + codigo + "')].id");
        if (!ids.isEmpty()) return ids.getFirst();
        String criada = mvc.perform(post("/api/v1/classificacoes-despesa").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"%s\",\"codigo\":\"%s\",\"descricao\":\"Teste %s\"}".formatted(tipo, codigo, codigo)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Integer) JsonPath.read(criada, "$.id")).longValue();
    }

    @Test
    void gravaPosEPloaEComparaComALoa() throws Exception {
        int ano = 2045;
        long funcao = id("FUNCAO", "03");
        long subfuncao = id("SUBFUNCAO", "092");
        long programa = id("PROGRAMA", "4845");
        long acao = id("ACAO", "5845");
        long pessoal = id("NATUREZA", "3.1.90.11");
        long servicos = id("NATUREZA", "3.3.90.39");
        String chave = """
                "unidadeGestoraId":3,"funcaoId":%d,"subfuncaoId":%d,"programaId":%d,"acaoId":%d,"fonteId":11"""
                .formatted(funcao, subfuncao, programa, acao);

        // sem LOA ainda: a POS e a PLOA já podem ser lançadas
        mvc.perform(put("/api/v1/propostas-orcamentarias/{a}", ano).with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("{%s,\"naturezaId\":%d,\"pos\":1000000,\"ploa\":900000}".formatted(chave, pessoal)))
                .andExpect(status().isNoContent());
        mvc.perform(put("/api/v1/propostas-orcamentarias/{a}", ano).with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("{%s,\"naturezaId\":%d,\"pos\":200000}".formatted(chave, servicos)))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/propostas-orcamentarias/{a}", ano).with(jwt().authorities(
                        new SimpleGrantedAuthority("ROLE_CONSULTA"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.temLoa").value(false))
                .andExpect(jsonPath("$.linhas.length()").value(2))
                .andExpect(jsonPath("$.linhas[0].programaTrabalho").value("03.092.4845.5845"))
                .andExpect(jsonPath("$.linhas[0].natureza.codigo").value("3.1.90.11"))
                .andExpect(jsonPath("$.linhas[1].ploa").doesNotExist())
                .andExpect(jsonPath("$.totalPos").value(1200000))
                .andExpect(jsonPath("$.totalPloa").value(900000))
                .andExpect(jsonPath("$.totalLoa").value(0));

        // LOA aprovada: pessoal com 950.000 (a ALESP aumentou) e uma dotação nova que não estava na POS
        mvc.perform(post("/api/v1/loas").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"exercicio\":%d}".formatted(ano)))
                .andExpect(status().isCreated());
        long equipamentos = id("NATUREZA", "4.4.90.52");
        for (var nv : List.of(new long[] {pessoal, 950000}, new long[] {equipamentos, 30000})) {
            mvc.perform(post("/api/v1/loas/{a}/dotacoes", ano).with(gestor()).contentType(MediaType.APPLICATION_JSON)
                            .content("{%s,\"naturezaId\":%d,\"valor\":%d}".formatted(chave, nv[0], nv[1])))
                    .andExpect(status().isCreated());
        }

        mvc.perform(get("/api/v1/propostas-orcamentarias/{a}", ano).with(operador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.temLoa").value(true))
                .andExpect(jsonPath("$.situacaoLoa").value("EM_ELABORACAO"))
                .andExpect(jsonPath("$.linhas.length()").value(3))
                .andExpect(jsonPath("$.linhas[0].pos").value(1000000))
                .andExpect(jsonPath("$.linhas[0].ploa").value(900000))
                .andExpect(jsonPath("$.linhas[0].loa").value(950000))
                .andExpect(jsonPath("$.linhas[2].natureza.codigo").value("4.4.90.52"))
                .andExpect(jsonPath("$.linhas[2].propostaId").doesNotExist())
                .andExpect(jsonPath("$.linhas[2].loa").value(30000))
                .andExpect(jsonPath("$.totalLoa").value(980000));

        // alterar: PLOA da linha de serviços; apagar: os dois valores vazios
        mvc.perform(put("/api/v1/propostas-orcamentarias/{a}", ano).with(administrador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{%s,\"naturezaId\":%d,\"pos\":200000,\"ploa\":0}".formatted(chave, servicos)))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/propostas-orcamentarias/{a}", ano).with(operador()))
                .andExpect(jsonPath("$.linhas[1].ploa").value(0));
        mvc.perform(put("/api/v1/propostas-orcamentarias/{a}", ano).with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("{%s,\"naturezaId\":%d}".formatted(chave, servicos)))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/propostas-orcamentarias/{a}", ano).with(operador()))
                .andExpect(jsonPath("$.linhas.length()").value(2))
                .andExpect(jsonPath("$.totalPos").value(1000000));

        // telas POS e PLOA: grava uma etapa sem mexer na outra; vazio apaga só aquela etapa
        mvc.perform(put("/api/v1/propostas-orcamentarias/{a}/ploa", ano).with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("{%s,\"naturezaId\":%d,\"valor\":880000}".formatted(chave, pessoal)))
                .andExpect(status().isNoContent());
        mvc.perform(put("/api/v1/propostas-orcamentarias/{a}/pos", ano).with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("{%s,\"naturezaId\":%d,\"valor\":5000}".formatted(chave, equipamentos)))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/propostas-orcamentarias/{a}", ano).with(operador()))
                .andExpect(jsonPath("$.linhas[0].pos").value(1000000))
                .andExpect(jsonPath("$.linhas[0].ploa").value(880000))
                .andExpect(jsonPath("$.linhas[1].pos").value(5000))
                .andExpect(jsonPath("$.linhas[1].ploa").doesNotExist())
                .andExpect(jsonPath("$.linhas[1].loa").value(30000));
        mvc.perform(put("/api/v1/propostas-orcamentarias/{a}/pos", ano).with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("{%s,\"naturezaId\":%d}".formatted(chave, equipamentos)))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/propostas-orcamentarias/{a}", ano).with(operador()))
                .andExpect(jsonPath("$.linhas[1].pos").doesNotExist())
                .andExpect(jsonPath("$.linhas[1].propostaId").doesNotExist());
        mvc.perform(put("/api/v1/propostas-orcamentarias/{a}/loa", ano).with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("{%s,\"naturezaId\":%d,\"valor\":1}".formatted(chave, pessoal)))
                .andExpect(status().isNotFound());

        // validações e permissão
        mvc.perform(put("/api/v1/propostas-orcamentarias/{a}", ano).with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("{%s,\"naturezaId\":%d,\"pos\":-1}".formatted(chave, pessoal)))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/propostas-orcamentarias/{a}", ano).with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{%s,\"naturezaId\":%d,\"pos\":1}".formatted(chave, pessoal)))
                .andExpect(status().isForbidden());
    }
}

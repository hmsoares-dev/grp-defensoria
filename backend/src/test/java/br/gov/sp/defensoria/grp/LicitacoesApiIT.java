package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp;
import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Planejamento e Licitações: demanda da Unidade → PCA aprovado e publicado no PNCP → processo com pesquisa de
 * preços, ETP e TR → fases → resultado → homologação e sincronização com o PNCP (cliente falso).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({ClassificacaoApiIT.Banco.class, LicitacoesApiIT.PncpFalso.class})
class LicitacoesApiIT {

    /** Chamada recebida pelo PNCP falso. */
    record Chamada(String metodo, String caminho, String corpo) {
    }

    /** PNCP de mentira: guarda as chamadas e responde como o portal (201 com location). */
    static class ClienteFalso implements ClientePncp {
        final List<Chamada> chamadas = new ArrayList<>();
        int sequencial = 40;
        /** O que fazer na próxima chamada de envio, no lugar da resposta normal (uma vez só). */
        java.util.function.Supplier<Resposta> proxima;

        /** Anota a chamada; envio nunca pode acontecer com transação do banco aberta. */
        private Resposta receber(String metodo, String caminho, String corpo) {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            chamadas.add(new Chamada(metodo, caminho, corpo));
            var p = proxima;
            proxima = null;
            return p == null ? null : p.get();
        }

        public String ambiente() {
            return "TREINAMENTO";
        }

        public String enderecoBase() {
            return "https://treina.pncp.gov.br/api/pncp";
        }

        public boolean configurado() {
            return true;
        }

        public Resposta json(String metodo, String caminho, String json) {
            Resposta combinada = receber(metodo, caminho, json);
            if (combinada != null) {
                return combinada;
            }
            if ("POST".equals(metodo) && caminho.endsWith("/pca")) {
                return new Resposta(201, "", enderecoBase() + caminho + "/" + LocalDate.now().getYear() + "/" + (++sequencial));
            }
            return new Resposta(json != null && json.contains("\"FALHAR\"") ? 422 : 200,
                    json != null && json.contains("\"FALHAR\"") ? "{\"message\":\"Campo inválido\"}" : "", null);
        }

        public Resposta multipart(String caminho, List<Parte> partes, Map<String, String> cabecalhos) {
            Resposta combinada = receber("POST", caminho, new String(partes.getFirst().conteudo()));
            if (combinada != null) {
                return combinada;
            }
            if (caminho.endsWith("/compras")) {
                return new Resposta(201, "", enderecoBase() + caminho + "/2026/" + (++sequencial));
            }
            return new Resposta(201, "", enderecoBase() + caminho + "/2");
        }

        public Resposta consultar(String caminho) {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            chamadas.add(new Chamada("GET", caminho, null));
            // Só a tabela de modalidades muda; as outras voltam vazias (ficam como estão, para os outros testes)
            return new Resposta(200, caminho.startsWith("/v1/modalidades")
                    ? "[{\"id\":6,\"nome\":\"Pregão - Eletrônico\",\"statusAtivo\":true}]" : "[]", null);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class PncpFalso {
        @Bean
        @Primary
        ClienteFalso clientePncpFalso() {
            return new ClienteFalso();
        }
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ClienteFalso pncp;

    static RequestPostProcessor gestor() {
        return jwt().jwt(j -> j.subject("gestor.licitacoes")).authorities(new SimpleGrantedAuthority("ROLE_GESTOR"));
    }

    static RequestPostProcessor operador() {
        return jwt().jwt(j -> j.subject("operador.licitacoes")).authorities(new SimpleGrantedAuthority("ROLE_OPERADOR"));
    }

    static RequestPostProcessor requisitante() {
        return jwt().jwt(j -> j.subject("unidade.requisitante")).authorities(new SimpleGrantedAuthority("ROLE_REQUISITANTE"));
    }

    static RequestPostProcessor consulta() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CONSULTA"));
    }

    private RequestPostProcessor master() {
        return jwt().jwt(j -> j.subject("master")).authorities(new SimpleGrantedAuthority("ROLE_MASTER"));
    }

    @BeforeEach
    void limpar() {
        pncp.chamadas.clear();
    }

    private ResultActions enviar(MockHttpServletRequestBuilder r, RequestPostProcessor quem, String corpo) throws Exception {
        return mvc.perform(r.with(quem).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private String json(ResultActions r) throws Exception {
        return r.andReturn().getResponse().getContentAsString();
    }

    private long id(String json, String caminho) {
        return ((Number) JsonPath.read(json, caminho)).longValue();
    }

    private long idUg(String codigo) throws Exception {
        String json = json(mvc.perform(get("/api/v1/unidades-gestoras").with(consulta())));
        List<Integer> ids = JsonPath.read(json, "$[?(@.codigo == '" + codigo + "')].id");
        return ids.getFirst();
    }

    private void recusa(MockHttpServletRequestBuilder r, RequestPostProcessor quem, String corpo, String trecho) throws Exception {
        String detalhe = JsonPath.read(json(enviar(r, quem, corpo).andExpect(status().isUnprocessableContent())), "$.detail");
        assertThat(detalhe).contains(trecho);
    }

    @Test
    void daDemandaAoPncp() throws Exception {
        long ug = idUg("420030");
        int ano = LocalDate.now().getYear();

        // 1. A Unidade registra a demanda (DFD) e envia
        String demanda = """
                {"unidadeGestoraId":%d,"ano":%d,"unidadeRequisitante":"Regional Campinas","responsavel":"Maria Silva",
                 "objeto":"Aquisição de cadeiras ergonômicas","justificativa":"Cadeiras atuais quebradas",
                 "categoriaPca":1,"dataDesejada":"%d-11-30","prioridade":"ALTA",
                 "itens":[{"tipo":"MATERIAL","codigoCatalogo":"150741","descricao":"Cadeira giratória com braços",
                           "unidadeFornecimento":"Unidade","quantidade":40,"valorUnitario":850.50}]}
                """.formatted(ug, ano, ano);
        String dem = json(enviar(post("/api/v1/pca/demandas"), requisitante(), demanda).andExpect(status().isCreated()));
        long demId = id(dem, "$.id");
        assertThat(((Number) JsonPath.read(dem, "$.valorTotal")).doubleValue()).isEqualTo(34020.0);
        recusa(post("/api/v1/pca/demandas/" + demId + "/analise"), gestor(), "{\"decisao\":\"INCLUIR_NO_PCA\"}",
                "Só uma demanda enviada");
        mvc.perform(post("/api/v1/pca/demandas/" + demId + "/envio").with(requisitante()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("ENVIADA"));
        // Requisitante não analisa; enviada não muda mais
        enviar(post("/api/v1/pca/demandas/" + demId + "/analise"), requisitante(), "{\"decisao\":\"INCLUIR_NO_PCA\"}")
                .andExpect(status().isForbidden());
        recusa(put("/api/v1/pca/demandas/" + demId), requisitante(), demanda, "já foi enviada");

        // 2. A área de planejamento inclui no PCA: o plano do ano nasce com o item
        String analisada = json(enviar(post("/api/v1/pca/demandas/" + demId + "/analise"), gestor(),
                "{\"decisao\":\"INCLUIR_NO_PCA\",\"parecer\":\"Ok\"}").andExpect(status().isOk()));
        assertThat((String) JsonPath.read(analisada, "$.situacao")).isEqualTo("INCLUIDA_PCA");
        String pcas = json(mvc.perform(get("/api/v1/pca/planos").with(consulta())));
        List<Integer> idsPca = JsonPath.read(pcas, "$[?(@.ano == " + ano + " && @.unidadeGestora.codigo == '420030')].id");
        long pcaId = idsPca.getFirst();
        String pca = json(mvc.perform(get("/api/v1/pca/planos/" + pcaId).with(consulta())));
        List<Integer> itens = JsonPath.read(pca, "$.itens[?(@.demandaId == " + demId + ")].id");
        long itemPcaId = itens.getFirst();

        // 3. Aprova e publica no PNCP (precisa do CNPJ e da unidade)
        recusa(post("/api/v1/pca/planos/" + pcaId + "/pncp"), gestor(), "", "Aprove o PCA");
        enviar(post("/api/v1/pca/planos/" + pcaId + "/aprovacao"), operador(), "{\"data\":\"" + LocalDate.now() + "\",\"ato\":\"Ato DPG 1\"}")
                .andExpect(status().isForbidden());
        enviar(post("/api/v1/pca/planos/" + pcaId + "/aprovacao"), gestor(), "{\"data\":\"" + LocalDate.now() + "\",\"ato\":\"Ato DPG 1\"}")
                .andExpect(jsonPath("$.resumo.situacao").value("APROVADO"));
        recusa(post("/api/v1/pca/planos/" + pcaId + "/pncp"), gestor(), "", "Cadastre o CNPJ");
        enviar(put("/api/v1/licitacoes/pncp/unidades/" + ug), gestor(), "{\"cnpjOrgao\":\"08.036.157/0001-89\",\"codigoUnidade\":\"420030\"}")
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/pca/planos/" + pcaId + "/pncp").with(consulta()))
                .andExpect(jsonPath("$[0].metodo").value("POST"))
                .andExpect(jsonPath("$[0].endereco").value("/v1/orgaos/08036157000189/pca"));
        String r = json(mvc.perform(post("/api/v1/pca/planos/" + pcaId + "/pncp").with(gestor())).andExpect(status().isOk()));
        assertThat((Boolean) JsonPath.read(r, "$.sucesso")).isTrue();
        assertThat(pncp.chamadas.getFirst().corpo()).contains("\"codigoUnidade\":\"420030\"", "\"classificacaoCatalogo\":1");
        mvc.perform(get("/api/v1/pca/planos/" + pcaId).with(consulta()))
                .andExpect(jsonPath("$.resumo.pncpSequencial").value(pncp.sequencial))
                .andExpect(jsonPath("$.resumo.pncpPendente").value(false));

        // Publicado, o PCA fica fechado: nada entra nem muda; só o Administrador ou o Master reabre
        mvc.perform(get("/api/v1/pca/planos/" + pcaId).with(consulta()))
                .andExpect(jsonPath("$.resumo.situacao").value("PUBLICADO"));
        String item = """
                {"categoriaPca":1,"catalogo":1,"tipo":"MATERIAL","classificacaoSuperiorCodigo":"7110",
                 "classificacaoSuperiorNome":"Mobiliário","codigoItem":"150741","descricao":"Cadeira giratória com braços",
                 "unidadeFornecimento":"Unidade","quantidade":50,"valorUnitario":850.5,"dataDesejada":"%d-11-30"%s}
                """;
        recusa(put("/api/v1/pca/planos/" + pcaId + "/itens/" + itemPcaId), gestor(),
                item.formatted(ano, ",\"justificativa\":\"x\""), "fechado para inclusões");
        recusa(post("/api/v1/pca/planos/" + pcaId + "/itens"), gestor(), item.formatted(ano, ""), "fechado para inclusões");
        recusa(post("/api/v1/pca/planos/" + pcaId + "/reabertura"), gestor(), "", "perfil Master");
        enviar(post("/api/v1/pca/planos/" + pcaId + "/reabertura-publicado"), gestor(), "{\"motivo\":\"Nova Unidade\"}")
                .andExpect(status().isForbidden());
        recusa(post("/api/v1/pca/planos/" + pcaId + "/reabertura-publicado"), master(), "{\"motivo\":\"\"}", "motivo");
        enviar(post("/api/v1/pca/planos/" + pcaId + "/reabertura-publicado"), master(), "{\"motivo\":\"Nova Unidade inaugurada\"}")
                .andExpect(jsonPath("$.resumo.situacao").value("ELABORACAO"))
                .andExpect(jsonPath("$.reabertoPor").value("master"));

        // Reaberto: alteração de item já publicado exige justificativa; aprova de novo e vai como retificação (PATCH)
        recusa(put("/api/v1/pca/planos/" + pcaId + "/itens/" + itemPcaId), gestor(), item.formatted(ano, ""), "justificativa");
        enviar(put("/api/v1/pca/planos/" + pcaId + "/itens/" + itemPcaId), gestor(),
                item.formatted(ano, ",\"justificativa\":\"Nova Unidade inaugurada\"")).andExpect(status().isOk());
        recusa(post("/api/v1/pca/planos/" + pcaId + "/pncp"), gestor(), "", "Aprove o PCA");
        enviar(post("/api/v1/pca/planos/" + pcaId + "/aprovacao"), gestor(), "{\"data\":\"" + LocalDate.now() + "\",\"ato\":\"Ato DPG 2\"}")
                .andExpect(jsonPath("$.resumo.situacao").value("APROVADO"));
        pncp.chamadas.clear();
        mvc.perform(post("/api/v1/pca/planos/" + pcaId + "/pncp").with(gestor())).andExpect(jsonPath("$.sucesso").value(true));
        assertThat(pncp.chamadas).singleElement().satisfies(c -> {
            assertThat(c.metodo()).isEqualTo("PATCH");
            assertThat(c.corpo()).contains("Nova Unidade inaugurada");
        });
        mvc.perform(get("/api/v1/pca/planos/" + pcaId).with(consulta()))
                .andExpect(jsonPath("$.resumo.situacao").value("PUBLICADO"));

        // 4. Processo de contratação (pregão eletrônico) com o item do PCA
        String dados = """
                {"unidadeGestoraId":%d,"processoAdministrativo":"2026/0099001","forma":"LICITACAO",
                 "objeto":"Cadeiras ergonômicas","modalidade":6,"instrumentoConvocatorio":1,"modoDisputa":1,
                 "criterioJulgamento":1,"amparoLegal":1,"srp":false,"numeroCompra":"90012",
                 "dataAberturaProposta":"%sT09:00:00","dataEncerramentoProposta":"%sT10:00:00"}
                """.formatted(ug, LocalDate.now(), LocalDate.now().plusDays(10));
        recusa(post("/api/v1/licitacoes/processos"), operador(), dados.replace("\"modalidade\":6", "\"modalidade\":8"),
                "Licitação não usa");
        long proc = id(json(enviar(post("/api/v1/licitacoes/processos"), operador(), dados).andExpect(status().isCreated())), "$.resumo.id");
        String p = json(enviar(post("/api/v1/licitacoes/processos/" + proc + "/itens-pca"), operador(),
                "{\"itens\":[" + itemPcaId + "]}").andExpect(status().isOk()));
        long itemId = id(p, "$.itens[0].id");
        assertThat(((Number) JsonPath.read(p, "$.itens[0].quantidade")).intValue()).isEqualTo(50);
        // O mesmo item do PCA não entra em dois processos
        long outro = id(json(enviar(post("/api/v1/licitacoes/processos"), operador(), dados).andExpect(status().isCreated())), "$.resumo.id");
        recusa(post("/api/v1/licitacoes/processos/" + outro + "/itens-pca"), operador(), "{\"itens\":[" + itemPcaId + "]}", "já está no processo");
        mvc.perform(delete("/api/v1/licitacoes/processos/" + outro).with(gestor())).andExpect(status().isNoContent());

        // Pesquisa de preços: mediana das válidas; menos de 3 preços pede justificativa
        String base = "/api/v1/licitacoes/processos/" + proc + "/itens/" + itemId + "/cotacoes";
        String cot = "{\"fonte\":\"%s\",\"origem\":\"%s\",\"dataCotacao\":\"%s\",\"valorUnitario\":%s}";
        enviar(post(base), operador(), cot.formatted("PAINEL_PRECOS", "Painel de Preços", LocalDate.now(), "800")).andExpect(status().isCreated());
        p = json(enviar(post(base), operador(), cot.formatted("FORNECEDOR", "Móveis ABC", LocalDate.now(), "900")).andExpect(status().isCreated()));
        assertThat(((Number) JsonPath.read(p, "$.itens[0].valorUnitarioEstimado")).doubleValue()).isEqualTo(850.0);
        assertThat((String) JsonPath.read(p, "$.itens[0].pendenciaPesquisa")).contains("só 2 preço");
        p = json(enviar(post(base), operador(), cot.formatted("CONTRATACAO_SIMILAR", "TJSP, contrato 12/2026", LocalDate.now(), "3000"))
                .andExpect(status().isCreated()));
        assertThat(((Number) JsonPath.read(p, "$.itens[0].valorUnitarioEstimado")).doubleValue()).isEqualTo(900);
        assertThat((Boolean) JsonPath.read(p, "$.itens[0].cotacoes[2].destoa")).isTrue();

        // Ainda não sai da preparatória
        String avancar = "{\"fase\":\"DIVULGACAO\",\"data\":\"" + LocalDate.now() + "\"}";
        recusa(post("/api/v1/licitacoes/processos/" + proc + "/fase"), operador(), avancar, "Termo de Referência");

        // ETP dispensado com justificativa; TR com todas as seções
        enviar(post("/api/v1/licitacoes/processos/" + proc + "/documentos/ETP/dispensa"), operador(),
                "{\"justificativa\":\"Aquisição comum, sem complexidade\"}").andExpect(jsonPath("$.situacao").value("DISPENSADO"));
        enviar(put("/api/v1/licitacoes/processos/" + proc + "/documentos/TR"), operador(),
                "{\"responsavel\":\"João\",\"secoes\":{\"TR_OBJETO\":\"Cadeiras\"}}").andExpect(status().isOk());
        recusa(post("/api/v1/licitacoes/processos/" + proc + "/documentos/TR/conclusao"), operador(), "", "b - Fundamentação");
        StringBuilder secoes = new StringBuilder();
        for (String s : List.of("TR_OBJETO", "TR_FUNDAMENTACAO", "TR_SOLUCAO", "TR_REQUISITOS", "TR_EXECUCAO", "TR_GESTAO",
                "TR_MEDICAO", "TR_SELECAO", "TR_VALOR", "TR_ORCAMENTO")) {
            secoes.append(secoes.isEmpty() ? "" : ",").append("\"").append(s).append("\":\"Texto de ").append(s).append("\"");
        }
        enviar(put("/api/v1/licitacoes/processos/" + proc + "/documentos/TR"), operador(),
                "{\"responsavel\":\"João\",\"secoes\":{" + secoes + "}}").andExpect(status().isOk());
        mvc.perform(post("/api/v1/licitacoes/processos/" + proc + "/documentos/TR/conclusao").with(operador()))
                .andExpect(jsonPath("$.situacao").value("CONCLUIDO"));
        enviar(put("/api/v1/licitacoes/processos/" + proc + "/preparatoria"), operador(), """
                {"parecerJuridicoData":"%s","parecerJuridicoConclusao":"FAVORAVEL","disponibilidadeOrcamentaria":"Dotação 03.122.4100",
                 "autorizacaoData":"%s","autorizacaoAutoridade":"Defensor Público-Geral"}
                """.formatted(LocalDate.now(), LocalDate.now())).andExpect(status().isOk());
        // O preço que destoa é desconsiderado; com 2 preços, a pesquisa precisa de justificativa
        long cot3 = id(p, "$.itens[0].cotacoes[2].id");
        enviar(put(base + "/" + cot3), operador(), "{\"fonte\":\"CONTRATACAO_SIMILAR\",\"origem\":\"TJSP, contrato 12/2026\",\"dataCotacao\":\""
                + LocalDate.now() + "\",\"valorUnitario\":3000,\"descartada\":true,\"motivoDescarte\":\"Preço muito acima dos demais\"}")
                .andExpect(status().isOk());
        recusa(post("/api/v1/licitacoes/processos/" + proc + "/fase"), operador(), avancar, "só 2 preço");
        enviar(put("/api/v1/licitacoes/processos/" + proc + "/itens/" + itemId + "/calculo"), operador(),
                "{\"metodo\":\"MEDIANA\",\"justificativa\":\"Mercado restrito: só dois fornecedores responderam\"}").andExpect(status().isOk());
        mvc.perform(get("/api/v1/licitacoes/processos/" + proc).with(consulta()))
                .andExpect(jsonPath("$.pendencias[?(@.bloqueia == true)]", hasSize(0)));
        enviar(post("/api/v1/licitacoes/processos/" + proc + "/fase"), operador(), avancar)
                .andExpect(jsonPath("$.resumo.fase").value("DIVULGACAO"));
        // Na divulgação, itens e pesquisa ficam travados
        recusa(post(base), operador(), cot.formatted("FORNECEDOR", "X", LocalDate.now(), "1"), "fase preparatória");

        // 5. Publica no PNCP: precisa do edital
        recusa(post("/api/v1/licitacoes/processos/" + proc + "/pncp"), gestor(), "", "Anexe o edital");
        mvc.perform(multipart("/api/v1/licitacoes/processos/" + proc + "/arquivos")
                        .file(new MockMultipartFile("arquivo", "edital.pdf", "application/pdf", "%PDF-1.4 edital".getBytes()))
                        .param("titulo", "Edital PE 90012/2026").param("tipoDocumento", "2").with(operador()))
                .andExpect(status().isCreated());
        pncp.chamadas.clear();
        r = json(mvc.perform(post("/api/v1/licitacoes/processos/" + proc + "/pncp").with(gestor())));
        assertThat((Boolean) JsonPath.read(r, "$.sucesso")).isTrue();
        assertThat(pncp.chamadas.getFirst().caminho()).isEqualTo("/v1/orgaos/08036157000189/compras");
        assertThat(pncp.chamadas.getFirst().corpo()).contains("\"modalidadeId\":6", "\"numeroCompra\":\"90012\"",
                "\"valorUnitarioEstimado\":850", "\"dataAberturaProposta\":\"" + LocalDate.now() + "T09:00:00\"");
        int seqCompra = pncp.sequencial;

        // 6. Fases, resultado e homologação
        enviar(post("/api/v1/licitacoes/processos/" + proc + "/fase"), operador(),
                "{\"fase\":\"PROPOSTAS\",\"data\":\"" + LocalDate.now() + "\"}").andExpect(status().isOk());
        recusa(post("/api/v1/licitacoes/processos/" + proc + "/fase"), operador(),
                "{\"fase\":\"HOMOLOGACAO\",\"data\":\"" + LocalDate.now() + "\"}", "explique");
        long fornecedor = id(json(enviar(post("/api/v1/fornecedores"), operador(),
                "{\"tipoPessoa\":\"JURIDICA\",\"documento\":\"45.678.901/0001-75\",\"nome\":\"Cadeiras Brasil Ltda\",\"uf\":\"SP\"}")
                .andExpect(status().isCreated())), "$.id");
        enviar(put("/api/v1/licitacoes/processos/" + proc + "/itens/" + itemId + "/resultado"), operador(), """
                {"situacao":"HOMOLOGADO","fornecedorId":%d,"porteFornecedor":3,"valorUnitarioHomologado":810,"dataResultado":"%s"}
                """.formatted(fornecedor, LocalDate.now())).andExpect(jsonPath("$.itens[0].valorTotalHomologado").value(40500.0));
        recusa(post("/api/v1/licitacoes/processos/" + proc + "/encerramento"), operador(),
                "{\"situacao\":\"HOMOLOGADA\",\"data\":\"" + LocalDate.now() + "\"}", "Leve o processo");
        enviar(post("/api/v1/licitacoes/processos/" + proc + "/fase"), operador(),
                "{\"fase\":\"HOMOLOGACAO\",\"data\":\"" + LocalDate.now() + "\",\"observacao\":\"Sem recursos\"}")
                .andExpect(status().isOk());
        String fim = json(enviar(post("/api/v1/licitacoes/processos/" + proc + "/encerramento"), operador(),
                "{\"situacao\":\"HOMOLOGADA\",\"data\":\"" + LocalDate.now() + "\"}").andExpect(status().isOk()));
        assertThat((String) JsonPath.read(fim, "$.resumo.situacao")).isEqualTo("HOMOLOGADA");
        assertThat((List<String>) JsonPath.read(fim, "$.historico[*].fase")).containsExactly("PREPARATORIA", "DIVULGACAO",
                "PROPOSTAS", "HOMOLOGACAO", "ENCERRADA");

        // O PCA mostra o item como contratado
        mvc.perform(get("/api/v1/pca/planos/" + pcaId).with(consulta()))
                .andExpect(jsonPath("$.itens[?(@.id == " + itemPcaId + ")].execucao", hasItem("CONTRATADO")));

        // 7. Sincroniza com o PNCP: resultado do item
        pncp.chamadas.clear();
        r = json(mvc.perform(post("/api/v1/licitacoes/processos/" + proc + "/pncp").with(gestor())));
        assertThat((Boolean) JsonPath.read(r, "$.sucesso")).isTrue();
        assertThat(pncp.chamadas).extracting(Chamada::caminho)
                .contains("/v1/orgaos/08036157000189/compras/2026/" + seqCompra + "/itens/1/resultados");
        assertThat(pncp.chamadas.stream().filter(c -> c.caminho().endsWith("/resultados")).findFirst().orElseThrow().corpo())
                .contains("\"niFornecedor\":\"45678901000175\"", "\"tipoPessoaId\":\"PJ\"", "\"percentualDesconto\":4.7059");
        mvc.perform(get("/api/v1/licitacoes/processos/" + proc + "/pncp/envios").with(consulta()))
                .andExpect(jsonPath("$[0].sucesso").value(true));
        mvc.perform(get("/api/v1/licitacoes/painel").param("ano", String.valueOf(ano)).with(consulta()))
                .andExpect(jsonPath("$.execucao.CONTRATADO.itens").isNumber());

        // Consulta só lê
        enviar(post("/api/v1/licitacoes/processos"), consulta(), dados).andExpect(status().isForbidden());
    }

    /** Cria um PCA aprovado com um item, pronto para publicar. */
    private long pcaAprovado(long ug, int ano) throws Exception {
        enviar(put("/api/v1/licitacoes/pncp/unidades/" + ug), gestor(), "{\"cnpjOrgao\":\"08.036.157/0001-89\",\"codigoUnidade\":\"1\"}")
                .andExpect(status().isOk());
        long pca = id(json(enviar(post("/api/v1/pca/planos"), gestor(), "{\"unidadeGestoraId\":%d,\"ano\":%d}".formatted(ug, ano))
                .andExpect(status().isCreated())), "$.resumo.id");
        enviar(post("/api/v1/pca/planos/" + pca + "/itens"), gestor(), """
                {"categoriaPca":1,"catalogo":1,"tipo":"MATERIAL","classificacaoSuperiorCodigo":"7110",
                 "classificacaoSuperiorNome":"Mobiliário","codigoItem":"1","descricao":"Mesa","unidadeFornecimento":"Unidade",
                 "quantidade":5,"valorUnitario":10,"dataDesejada":"%d-11-30"}
                """.formatted(ano)).andExpect(status().is2xxSuccessful());
        enviar(post("/api/v1/pca/planos/" + pca + "/aprovacao"), gestor(), "{\"data\":\"" + LocalDate.now() + "\",\"ato\":\"Ato 1\"}")
                .andExpect(status().isOk());
        return pca;
    }

    /** A conexão cai depois do envio: nada se perde, nada é repetido sem alguém conferir no portal. */
    @Test
    void envioSemRespostaFicaParaConferir() throws Exception {
        long pca = pcaAprovado(idUg("420101"), LocalDate.now().getYear() + 2);
        String base = "/api/v1/pca/planos/" + pca + "/pncp";
        pncp.proxima = () -> {
            throw new ClientePncp.FalhaDeComunicacao("Não foi possível falar com o PNCP (timeout).", true);
        };
        String r = json(mvc.perform(post(base).with(gestor())).andExpect(status().isOk()));
        assertThat((Boolean) JsonPath.read(r, "$.sucesso")).isFalse();
        assertThat((String) JsonPath.read(r, "$.mensagem")).contains("Confira no portal");
        String envios = json(mvc.perform(get(base + "/envios").with(consulta())).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].situacao").value("INCERTO")).andExpect(jsonPath("$[0].aConferir").value(true)));
        String conferencia = base + "/envios/" + id(envios, "$[0].id") + "/conferencia";

        // Enquanto ninguém conferir, não reenvia nem reabre
        recusa(post(base), gestor(), "", "sem confirmação");
        recusa(post("/api/v1/pca/planos/" + pca + "/reabertura"), gestor(), "", "sem confirmação");
        assertThat(pncp.chamadas).hasSize(1);

        // Não recebeu: libera, e o reenvio em que o PNCP não devolve o número também fica para conferir
        enviar(post(conferencia), operador(), "{\"recebido\":false}").andExpect(status().isForbidden());
        enviar(post(conferencia), gestor(), "{\"recebido\":false}").andExpect(jsonPath("$.situacao").value("NAO_RECEBIDO"));
        recusa(post(conferencia), gestor(), "{\"recebido\":true,\"numero\":7}", "não está aguardando");
        pncp.proxima = () -> new ClientePncp.Resposta(201, "", null);
        r = json(mvc.perform(post(base).with(gestor())).andExpect(status().isOk()));
        assertThat((String) JsonPath.read(r, "$.mensagem")).contains("não devolveu o número");

        // Recebeu: com o número do portal, o PCA fica publicado sem nova chamada
        envios = json(mvc.perform(get(base + "/envios").with(consulta())));
        conferencia = base + "/envios/" + id(envios, "$[0].id") + "/conferencia";
        recusa(post(conferencia), gestor(), "{\"recebido\":true}", "Informe o número");
        enviar(post(conferencia), gestor(), "{\"recebido\":true,\"numero\":77}").andExpect(jsonPath("$.sucesso").value(true));
        mvc.perform(get("/api/v1/pca/planos/" + pca).with(consulta()))
                .andExpect(jsonPath("$.resumo.pncpSequencial").value(77))
                .andExpect(jsonPath("$.resumo.situacao").value("PUBLICADO"))
                .andExpect(jsonPath("$.itens[0].pncpSituacao").value("ENVIADO"));
        assertThat(pncp.chamadas).hasSize(2);
    }

    /** Uma etapa aceita continua gravada mesmo que a seguinte falhe, e o reenvio parte dali. */
    @Test
    void falhaNaSegundaEtapaNaoApagaAPrimeira() throws Exception {
        int ano = LocalDate.now().getYear() + 3;
        long pca = pcaAprovado(idUg("420101"), ano);
        String base = "/api/v1/pca/planos/" + pca + "/pncp";
        // Dois cliques ao mesmo tempo: o segundo é recusado enquanto o primeiro espera o PNCP
        pncp.proxima = () -> {
            try {
                recusa(post(base), gestor(), "", "em andamento");
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            return null;
        };
        mvc.perform(post(base).with(gestor())).andExpect(jsonPath("$.sucesso").value(true));

        // Reabre, muda o item e inclui outro: a retificação terá duas etapas
        enviar(post("/api/v1/pca/planos/" + pca + "/reabertura-publicado"), master(), "{\"motivo\":\"Ajuste\"}").andExpect(status().isOk());
        String item = """
                {"categoriaPca":1,"catalogo":1,"tipo":"MATERIAL","classificacaoSuperiorCodigo":"7110",
                 "classificacaoSuperiorNome":"Mobiliário","codigoItem":"1","descricao":"%s","unidadeFornecimento":"Unidade",
                 "quantidade":8,"valorUnitario":10,"dataDesejada":"%d-11-30","justificativa":"Ajuste"}
                """;
        long itemId = id(json(mvc.perform(get("/api/v1/pca/planos/" + pca).with(consulta()))), "$.itens[0].id");
        enviar(put("/api/v1/pca/planos/" + pca + "/itens/" + itemId), gestor(), item.formatted("Mesa grande", ano)).andExpect(status().isOk());
        enviar(post("/api/v1/pca/planos/" + pca + "/itens"), gestor(), item.formatted("Armário", ano)).andExpect(status().is2xxSuccessful());
        enviar(post("/api/v1/pca/planos/" + pca + "/aprovacao"), gestor(), "{\"data\":\"" + LocalDate.now() + "\",\"ato\":\"Ato 2\"}")
                .andExpect(status().isOk());
        pncp.chamadas.clear();
        pncp.proxima = () -> {
            // A primeira etapa (inclusão) é aceita; a conexão cai na segunda (retificação)
            pncp.proxima = () -> {
                throw new ClientePncp.FalhaDeComunicacao("Não foi possível falar com o PNCP (caiu).", true);
            };
            return new ClientePncp.Resposta(201, "", null);
        };
        String r = json(mvc.perform(post(base).with(gestor())).andExpect(status().isOk()));
        assertThat((Boolean) JsonPath.read(r, "$.sucesso")).isFalse();
        assertThat(pncp.chamadas).extracting(Chamada::metodo).containsExactly("POST", "PATCH");
        // Repetir a retificação é seguro: vai direto, e só ela
        pncp.chamadas.clear();
        mvc.perform(post(base).with(gestor())).andExpect(jsonPath("$.sucesso").value(true));
        assertThat(pncp.chamadas).extracting(Chamada::metodo).containsExactly("PATCH");
        mvc.perform(get("/api/v1/pca/planos/" + pca).with(consulta())).andExpect(jsonPath("$.resumo.situacao").value("PUBLICADO"));
    }

    @Test
    void atualizaTabelasDoPncp() throws Exception {
        mvc.perform(post("/api/v1/licitacoes/pncp/dominios").with(operador())).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/licitacoes/pncp/dominios").with(gestor())).andExpect(status().isOk());
        assertThat(pncp.chamadas).extracting(Chamada::caminho).contains("/v1/modalidades?statusAtivo=true");
        mvc.perform(get("/api/v1/licitacoes/dominios").with(consulta()))
                .andExpect(jsonPath("$.tabelas.MODALIDADE[?(@.codigo == 6)].ativo", hasItem(true)))
                .andExpect(jsonPath("$.tabelas.MODALIDADE[?(@.codigo == 8)].ativo", hasItem(false)))
                .andExpect(jsonPath("$.secoes[?(@.chave == 'ETP_NECESSIDADE')].obrigatoria", hasItem(true)));
    }

    /** Master: acesso completo a todos os módulos e tarefas, menos Tabelas (área nova precisa entrar no perfil). */
    @Test
    void masterTemTudoMenosTabelas() throws Exception {
        String u = json(mvc.perform(get("/api/v1/usuario-atual").with(master())).andExpect(status().isOk()));
        java.util.Map<String, String> acessos = JsonPath.read(u, "$.acessos");
        assertThat(acessos.keySet()).containsExactlyInAnyOrderElementsOf(java.util.Arrays.stream(
                br.gov.sp.defensoria.grp.comum.acesso.Area.values())
                .filter(a -> a != br.gov.sp.defensoria.grp.comum.acesso.Area.TABELAS)
                .map(br.gov.sp.defensoria.grp.comum.acesso.Area::chave).toList());
        assertThat(acessos.values()).containsOnly("COMPLETO");
        mvc.perform(post("/api/v1/unidades-gestoras").with(master()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    private static byte[] xlsx(ResultActions r) throws Exception {
        return r.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
    }

    /** Preenche a planilha modelo: apaga os exemplos e grava as linhas dadas a partir da segunda. */
    private static byte[] preencher(byte[] modelo, Object[][] linhas) throws Exception {
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(modelo));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet aba = wb.getSheet("Demandas");
            for (int i = aba.getLastRowNum(); i >= 1; i--) {
                if (aba.getRow(i) != null) {
                    aba.removeRow(aba.getRow(i));
                }
            }
            for (int l = 0; l < linhas.length; l++) {
                Row r = aba.createRow(l + 1);
                for (int c = 0; c < linhas[l].length; c++) {
                    Object v = linhas[l][c];
                    if (v instanceof Number n) {
                        r.createCell(c).setCellValue(n.doubleValue());
                    } else if (v != null) {
                        r.createCell(c).setCellValue(v.toString());
                    }
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    /** Importa demandas pela planilha modelo (tudo ou nada) e baixa as demandas e o PCA completo em Excel. */
    @Test
    void planilhasDoPca() throws Exception {
        long ug = idUg("420031");
        int ano = LocalDate.now().getYear() + 1;
        byte[] modelo = xlsx(mvc.perform(get("/api/v1/pca/demandas/planilha-modelo?ano=" + ano).with(requisitante())));
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(modelo))) {
            assertThat(wb.getSheet("Demandas").getRow(0).getCell(0).getStringCellValue()).isEqualTo("Nº da demanda *");
            assertThat(wb.getSheet("Demandas").getDataValidations()).isNotEmpty();
            assertThat(wb.getSheet("Instruções")).isNotNull();
        }

        Object[][] comErro = {
                {"A", "Regional Santos", "Ana", "Toner", "Impressoras", "Material", "15/03/" + ano, "Urgente", null,
                        "Material", "1234", "Toner preto", "Unidade", 10, "89,90"},
                {"B", "Regional Santos", "Ana", "Limpeza", "Sede nova", "Categoria X", "15/03/" + (ano - 1), "Alta",
                        null, "Serviço", null, "Limpeza", "Mês", 12, 0},
        };
        String r = json(mvc.perform(multipart("/api/v1/pca/demandas/importacao")
                .file(new MockMultipartFile("arquivo", "d.xlsx", null, preencher(modelo, comErro)))
                .param("unidadeGestoraId", String.valueOf(ug)).param("ano", String.valueOf(ano)).with(requisitante()))
                .andExpect(status().isOk()));
        List<String> erros = JsonPath.read(r, "$.erros");
        assertThat(erros).anyMatch(e -> e.startsWith("Linha 2, Prioridade"))
                .anyMatch(e -> e.startsWith("Linha 3, Categoria"))
                .anyMatch(e -> e.startsWith("Linha 3, Valor unitário estimado"));
        assertThat((List<?>) JsonPath.read(r, "$.criadas")).isEmpty();

        // Data fora do ano: o erro vem da própria demanda, com o número da linha
        Object[][] foraDoAno = {{"1", "Regional Santos", "Ana", "Toner", "Impressoras", "Material", "15/03/" + (ano - 1),
                "Alta", null, "Material", "1234", "Toner preto", "Unidade", 10, "89,90"}};
        r = json(mvc.perform(multipart("/api/v1/pca/demandas/importacao")
                .file(new MockMultipartFile("arquivo", "d.xlsx", null, preencher(modelo, foraDoAno)))
                .param("unidadeGestoraId", String.valueOf(ug)).param("ano", String.valueOf(ano)).with(requisitante())));
        assertThat((List<String>) JsonPath.read(r, "$.erros")).singleElement().asString()
                .startsWith("Demanda 1 (linha 2)").contains("dentro de " + ano);

        // Mesma demanda com dados diferentes na segunda linha: não escolhe por conta própria
        Object[][] divergente = {
                {"1", "Regional Santos", "Ana", "Toner", "Impressoras", "Material", "15/03/" + ano, "Alta", null,
                        "Material", "1234", "Toner preto", "Unidade", 10, "89,90"},
                {"1", "regional  santos", "Ana", "Toner", "Outra justificativa", "Material", "2027-03-15".replace("2027", "" + ano),
                        "Baixa", "Contrato 1", "Material", "1235", "Toner azul", "Unidade", 10, "89,90"}};
        r = json(mvc.perform(multipart("/api/v1/pca/demandas/importacao")
                .file(new MockMultipartFile("arquivo", "d.xlsx", null, preencher(modelo, divergente)))
                .param("unidadeGestoraId", String.valueOf(ug)).param("ano", String.valueOf(ano)).with(requisitante())));
        assertThat((List<String>) JsonPath.read(r, "$.erros")).hasSize(3)
                .anyMatch(e -> e.startsWith("Linha 3, Justificativa") && e.contains("diferente da linha 2"))
                .anyMatch(e -> e.startsWith("Linha 3, Prioridade")).anyMatch(e -> e.startsWith("Linha 3, Contratação vigente"));

        Object[][] certas = {
                {"1", "Regional Santos", "Ana Lima", "Suprimentos de impressão", "Impressoras novas", "Material",
                        "15/03/" + ano, "Alta", null, "Material", "1234", "Toner preto", "Unidade", 10, "89,90"},
                {"1", null, null, null, null, null, null, null, null, "M", "1235", "Toner colorido", "Unidade", 5, 120},
                {"2", "Sede", "Bruno", "Limpeza da sede nova", "Prédio novo", "Serviço", "01/02/" + ano, "Média",
                        "Contrato 1/2024", "Serviço", null, "Limpeza e conservação", "Mês", 12, "R$ 10.000,00"},
        };
        r = json(mvc.perform(multipart("/api/v1/pca/demandas/importacao")
                .file(new MockMultipartFile("arquivo", "d.xlsx", null, preencher(modelo, certas)))
                .param("unidadeGestoraId", String.valueOf(ug)).param("ano", String.valueOf(ano))
                .param("enviar", "true").with(requisitante())).andExpect(status().isOk()));
        assertThat((List<?>) JsonPath.read(r, "$.erros")).isEmpty();
        assertThat((List<?>) JsonPath.read(r, "$.criadas")).hasSize(2);
        assertThat((List<String>) JsonPath.read(r, "$.criadas[*].situacao")).containsOnly("ENVIADA");
        assertThat((List<Integer>) JsonPath.read(r, "$.criadas[*].numero")).containsExactly(1, 2);
        assertThat(((Number) JsonPath.read(r, "$.criadas[0].valorTotal")).doubleValue()).isEqualTo(1499.0);
        assertThat(((Number) JsonPath.read(r, "$.criadas[1].valorTotal")).doubleValue()).isEqualTo(120000.0);
        assertThat((String) JsonPath.read(r, "$.criadas[1].categoria")).isEqualTo("Serviço");

        // Sem as colunas opcionais também importa (noutra UG, para não mudar as contagens daqui); sem uma obrigatória, não
        for (String coluna : List.of("Contratação vigente", "Código CATMAT/CATSER", "Quantidade *")) {
            byte[] semColuna = preencher(modelo, new Object[][] {{"1", "Sede", "Ana", "Toner", "Impressoras", "Material",
                    "15/03/" + ano, "Alta", null, "Material", null, "Toner preto", "Unidade", 10, "89,90"}});
            try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(semColuna)); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                Row cab = wb.getSheet("Demandas").getRow(0);
                cab.forEach(c -> {
                    if (coluna.equals(c.getStringCellValue())) {
                        c.setCellValue("");
                    }
                });
                wb.write(out);
                semColuna = out.toByteArray();
            }
            String s = json(mvc.perform(multipart("/api/v1/pca/demandas/importacao")
                    .file(new MockMultipartFile("arquivo", "d.xlsx", null, semColuna))
                    .param("unidadeGestoraId", String.valueOf(idUg("420101"))).param("ano", String.valueOf(ano)).with(requisitante())));
            if (coluna.endsWith("*")) {
                assertThat((List<String>) JsonPath.read(s, "$.erros")).singleElement().asString().contains("Quantidade");
            } else {
                assertThat((List<?>) JsonPath.read(s, "$.criadas")).as(coluna).hasSize(1);
            }
        }

        // Baixar as demandas lançadas
        byte[] demandas = xlsx(mvc.perform(get("/api/v1/pca/demandas/planilha?ano=" + ano + "&unidadeGestoraId=" + ug)
                .with(requisitante())));
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(demandas))) {
            Sheet aba = wb.getSheet("Demandas");
            assertThat(aba.getLastRowNum()).isEqualTo(4);
            assertThat(List.of(aba.getRow(3).getCell(4).getStringCellValue(), aba.getRow(4).getCell(4).getStringCellValue()))
                    .containsExactlyInAnyOrder("Suprimentos de impressão", "Limpeza da sede nova");
            assertThat(wb.getSheet("Itens das demandas").getLastRowNum()).isEqualTo(5);
        }

        // Baixar o PCA completo
        String pca = json(enviar(post("/api/v1/pca/planos"), gestor(),
                "{\"unidadeGestoraId\":%d,\"ano\":%d}".formatted(ug, ano)).andExpect(status().isCreated()));
        long pcaId = id(pca, "$.resumo.id");
        long demId = ((Number) JsonPath.read(r, "$.criadas[0].id")).longValue();
        enviar(post("/api/v1/pca/demandas/" + demId + "/analise"), gestor(), "{\"decisao\":\"INCLUIR_NO_PCA\"}")
                .andExpect(status().isOk());
        var resposta = mvc.perform(get("/api/v1/pca/planos/" + pcaId + "/planilha").with(consulta()))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertThat(resposta.getHeader("Content-Disposition")).contains("pca-" + ano + "-420031.xlsx");
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(resposta.getContentAsByteArray()))) {
            assertThat(wb.getSheet("PCA").getRow(0).getCell(0).getStringCellValue()).contains(String.valueOf(ano));
            Sheet itens = wb.getSheet("Itens do PCA");
            assertThat(itens.getLastRowNum()).isEqualTo(4);
            assertThat(itens.getRow(3).getCell(9).getStringCellValue()).isEqualTo("Toner preto");
            assertThat(itens.getRow(4).getCell(19).getStringCellValue()).isEqualTo("1/" + ano);
        }
    }

    /** O PCA é um módulo à parte: quem só registra demandas não entra em Licitações. */
    @Test
    void requisitanteSoVeOPca() throws Exception {
        mvc.perform(get("/api/v1/pca/planos").with(requisitante())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/licitacoes/processos").with(requisitante())).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/licitacoes/dominios").with(requisitante())).andExpect(status().isOk());
        mvc.perform(post("/api/v1/pca/planos").with(requisitante()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }
}

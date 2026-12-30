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
        /** Mesmo formato dos dados abertos do Compras.gov.br; as classes vêm em duas páginas. */
        @Bean
        @Primary
        br.gov.sp.defensoria.grp.licitacoes.pncp.ClienteCompras clienteComprasFalso() {
            return caminho -> caminho.contains("modulo-pesquisa-preco") ? precos(caminho)
                    : caminho.contains("consultarPdmMaterial") ? pdms(caminho)
                    : new br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp.Resposta(200, caminho.contains("consultarGrupoServico")
                    ? "{\"resultado\":[{\"codigoGrupo\":164,\"nomeGrupo\":\"SERVIÇOS  DE COMPUTAÇÃO EM NUVEM\",\"statusGrupo\":true}],\"paginasRestantes\":0}"
                    : caminho.endsWith("pagina=1")
                    ? "{\"resultado\":[{\"codigoClasse\":7025,\"nomeClasse\":\"EQUIPAMENTOS DE ENTRADA DE DADOS\",\"statusClasse\":true}],\"paginasRestantes\":1}"
                    : "{\"resultado\":[{\"codigoClasse\":8115,\"nomeClasse\":\"CAIXAS, CAIXOTES E ENGRADADOS\",\"statusClasse\":true}],\"paginasRestantes\":0}", null);
        }

        static final List<String> buscasDePreco = new java.util.concurrent.CopyOnWriteArrayList<>();

        /** Em São Paulo, um preço só e uma linha sem valor; no Brasil, três. */
        private static br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp.Resposta precos(String caminho) {
            buscasDePreco.add(caminho);
            if (caminho.contains("codigo=999")) {
                return new br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp.Resposta(500, "", null);
            }
            boolean sp = caminho.contains("estado=SP");
            String corpo = preco("A1", LocalDate.now().minusDays(40), "850.5", "SP") + "," + preco("A0", LocalDate.now(), "0", "SP")
                    + (sp ? "" : "," + preco("B2", LocalDate.now().minusDays(10), "790", "MG") + "," + preco("C3", LocalDate.now().minusDays(90), "910", "PR"));
            return new br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp.Resposta(200, "{\"resultado\":[" + corpo
                    + "],\"totalRegistros\":" + (sp ? 2 : 4) + ",\"paginasRestantes\":0}", null);
        }

        private static String preco(String compra, LocalDate data, String valor, String uf) {
            return """
                    {"idCompra":123,"numeroItemCompra":7,"idItemCompra":"%s","dataCompra":"%s","dataResultado":null,"niFornecedor":"90550101000129",
                     "nomeFornecedor":"Móveis Ltda","marca":"Boa","descricaoItem":"CADEIRA","quantidade":10.0,"precoUnitario":%s,
                     "nomeUnidadeFornecimento":"CAIXA","capacidadeUnidadeFornecimento":2.0,"siglaUnidadeMedida":"UN",
                     "nomeUasg":"TRIBUNAL %s","municipio":"X","estado":"%s"}""".formatted(compra, data, valor, uf, uf);
        }

        /** PDMs em duas páginas; a segunda falha uma vez, para provar que a leitura tenta de novo. */
        private final java.util.concurrent.atomic.AtomicInteger falhas = new java.util.concurrent.atomic.AtomicInteger();
        static volatile int totalDePdms = 5;

        private br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp.Resposta pdms(String caminho) {
            boolean primeira = caminho.endsWith("pagina=1");
            if (!primeira && falhas.getAndIncrement() == 0) {
                return new br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp.Resposta(503, "", null);
            }
            String corpo = primeira
                    ? pdm(13836, "EQUIPAMENTO VIDEOCONFERÊNCIA", 7025, "EQUIPAMENTOS DE ENTRADA DE DADOS", true) + ","
                            + pdm(239, "\\\"SERVIDOR IMPRESSÃO\\\"", 7025, "EQUIPAMENTOS DE ENTRADA DE DADOS", false) + ","
                            + pdm(283, "\\\"CABO  EQUIPAMENTO\\\"", 8115, "CAIXAS, CAIXOTES E ENGRADADOS", true)
                    : pdm(500, "CAIXA 100% ALGODÃO", 8115, "CAIXAS, CAIXOTES E ENGRADADOS", true) + ","
                            + pdm(501, "CAIXA PAPELÃO", 8115, "CAIXAS, CAIXOTES E ENGRADADOS", true);
            return new br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp.Resposta(200, "{\"resultado\":[" + corpo
                    + "],\"totalRegistros\":" + totalDePdms + ",\"paginasRestantes\":" + (primeira ? 1 : 0) + "}", null);
        }

        private static String pdm(int codigo, String nome, int classe, String nomeClasse, boolean ativo) {
            return "{\"codigoPdm\":" + codigo + ",\"nomePdm\":\"" + nome + "\",\"codigoClasse\":" + classe
                    + ",\"nomeClasse\":\"" + nomeClasse + "\",\"statusPdm\":" + ativo + "}";
        }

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

    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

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
                {"unidadeGestoraId":%d,"ano":%d,"numeroDfd":"40/%d","unidadeRequisitante":"Regional Campinas",
                 "responsaveis":[{"nome":"Maria Silva","cargo":"Coordenadora"}],
                 "objeto":"Aquisição de cadeiras ergonômicas","justificativa":"Cadeiras atuais quebradas",
                 "dataDesejada":"%d-11-30","prioridade":"ALTA",
                 "itens":[{"tipo":"MATERIAL","classificacaoSuperiorNome":"Mobiliário para escritório","codigoCatalogo":"150741","descricao":"Cadeira giratória com braços",
                           "unidadeFornecimento":"Unidade","quantidade":40,"valorUnitario":850.50}]}
                """.formatted(ug, ano, ano - 1, ano);
        String dem = json(enviar(post("/api/v1/pca/demandas"), requisitante(), demanda).andExpect(status().isCreated()));
        long demId = id(dem, "$.id");
        assertThat(((Number) JsonPath.read(dem, "$.valorTotal")).doubleValue()).isEqualTo(34020.0);
        // O número é o do DFD (ano do documento), não o do PCA; o mesmo número não entra duas vezes
        assertThat((String) JsonPath.read(dem, "$.numeroAno")).isEqualTo("40/" + (ano - 1));
        assertThat((String) JsonPath.read(dem, "$.uasg")).isEqualTo("990037");
        recusa(post("/api/v1/pca/demandas"), requisitante(), demanda, "Já existe o DFD 40/");
        // Salvar de novo regrava os mesmos itens
        enviar(put("/api/v1/pca/demandas/" + demId), requisitante(), demanda).andExpect(status().isOk())
                .andExpect(jsonPath("$.itens.length()").value(1)).andExpect(jsonPath("$.responsaveis[0].cargo").value("Coordenadora"));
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
        enviar(post("/api/v1/pca/planos/" + pcaId + "/aprovacao"), operador(), "{\"data\":\"" + LocalDate.now() + "\",\"ato\":\"Ato DPG 1\",\"autoridade\":\"Defensora Pública-Geral\"}")
                .andExpect(status().isForbidden());
        // Sem o código da classe o PNCP recusa: não dá para aprovar até completar
        String aprovacao = "{\"data\":\"" + LocalDate.now() + "\",\"ato\":\"Ato DPG 1\",\"autoridade\":\"Defensora Pública-Geral\"}";
        recusa(post("/api/v1/pca/planos/" + pcaId + "/aprovacao"), gestor(), aprovacao, "falta o código da classe");
        enviar(put("/api/v1/pca/planos/" + pcaId + "/itens/" + itemPcaId), gestor(), """
                {"categoriaPca":1,"catalogo":1,"tipo":"MATERIAL","classificacaoSuperiorCodigo":"7110",
                 "classificacaoSuperiorNome":"Mobiliário para escritório","quantidade":40,"valorUnitario":850.5,
                 "dataDesejada":"%d-11-30","grupoContratacaoCodigo":"990037-40/%d"}
                """.formatted(ano, ano - 1)).andExpect(status().isOk());
        recusa(post("/api/v1/pca/planos/" + pcaId + "/aprovacao"), gestor(), aprovacao.replace("Defensora Pública-Geral", ""),
                "autoridade competente");
        enviar(post("/api/v1/pca/planos/" + pcaId + "/aprovacao"), gestor(), "{\"data\":\"" + LocalDate.now() + "\",\"ato\":\"Ato DPG 1\",\"autoridade\":\"Defensora Pública-Geral\"}")
                .andExpect(jsonPath("$.resumo.situacao").value("APROVADO"));
        recusa(post("/api/v1/pca/planos/" + pcaId + "/pncp"), gestor(), "", "Cadastre o CNPJ");
        enviar(put("/api/v1/licitacoes/pncp/unidades/" + ug), gestor(), "{\"cnpjOrgao\":\"08.036.157/0001-89\",\"codigoUnidade\":\"420030\"}")
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/pca/planos/" + pcaId + "/pncp").with(consulta()))
                .andExpect(jsonPath("$[0].metodo").value("POST"))
                .andExpect(jsonPath("$[0].endereco").value("/v1/orgaos/08036157000189/pca"));
        String r = json(mvc.perform(post("/api/v1/pca/planos/" + pcaId + "/pncp").with(gestor())).andExpect(status().isOk()));
        assertThat((Boolean) JsonPath.read(r, "$.sucesso")).isTrue();
        assertThat(pncp.chamadas.getFirst().corpo()).contains("\"codigoUnidade\":\"420030\"", "\"classificacaoCatalogo\":1",
                "\"classificacaoSuperiorCodigo\":\"7110\"", "\"unidadeFornecimento\":\"Unidade\"", "\"grupoContratacaoCodigo\":\"990037-40/" + (ano - 1))
                .doesNotContain("null", "\"descricao\"");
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
        enviar(post("/api/v1/pca/planos/" + pcaId + "/aprovacao"), gestor(), "{\"data\":\"" + LocalDate.now() + "\",\"ato\":\"Ato DPG 2\",\"autoridade\":\"Defensora Pública-Geral\"}")
                .andExpect(jsonPath("$.resumo.situacao").value("APROVADO"));
        pncp.chamadas.clear();
        mvc.perform(post("/api/v1/pca/planos/" + pcaId + "/pncp").with(gestor())).andExpect(jsonPath("$.sucesso").value(true));
        assertThat(pncp.chamadas).singleElement().satisfies(c -> {
            assertThat(c.metodo()).isEqualTo("PATCH");
            assertThat(c.corpo()).contains("Nova Unidade inaugurada");
        });
        mvc.perform(get("/api/v1/pca/planos/" + pcaId).with(consulta()))
                .andExpect(jsonPath("$.resumo.situacao").value("PUBLICADO"));

        // Item sem processo: o painel avisa com a antecedência da regra
        long antecedencia = Math.max(1, 1 + java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.of(ano, 11, 30)));
        String avisoPca = "$.avisos[?(@.tipo == 'PCA')].mensagem";
        RegraDeTeste.com(jdbc, "PCA_AVISO_SEM_PROCESSO", String.valueOf(antecedencia), () ->
                assertThat(JsonPath.<List<String>>read(json(mvc.perform(get("/api/v1/licitacoes/painel").param("ano", String.valueOf(ano))
                        .with(consulta()))), avisoPca)).anyMatch(m -> m.contains("nos próximos " + antecedencia + " dias")));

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
        assertThat((Boolean) JsonPath.read(p, "$.itens[0].cotacoes[0].destoa")).isFalse();
        // 800 está 11% abaixo da mediana de 900
        RegraDeTeste.com(jdbc, "LICITACAO_PRECO_FORA_DA_MEDIA", "10", () ->
                mvc.perform(get("/api/v1/licitacoes/processos/" + proc).with(consulta()))
                        .andExpect(jsonPath("$.foraDaMedia").value(10))
                        .andExpect(jsonPath("$.itens[0].cotacoes[0].destoa").value(true)));

        // Busca automática: São Paulo primeiro; com menos preços que o mínimo, o Brasil. Nada é gravado sem escolha
        String buscaPrecos = "/api/v1/licitacoes/processos/" + proc + "/itens/" + itemId + "/precos-publicos?por=PDM&codigo=13836";
        PncpFalso.buscasDePreco.clear();
        String achados = json(mvc.perform(get(buscaPrecos).with(operador())).andExpect(status().isOk())
                .andExpect(jsonPath("$.brasil").value(true)).andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.precos", hasSize(3)))
                .andExpect(jsonPath("$.precos[0].valorUnitario").value(790))
                .andExpect(jsonPath("$.precos[0].unidade").value("CAIXA 2 UN"))
                .andExpect(jsonPath("$.precos[0].origem").value("TRIBUNAL MG (MG), fornecedor Móveis Ltda"))
                .andExpect(jsonPath("$.precos[0].incluido").value(false)));
        assertThat(PncpFalso.buscasDePreco).hasSize(2).allMatch(b -> b.contains("tipo=codigoPdm&codigo=13836")
                && b.contains("dataCompraInicio=" + LocalDate.now().minusMonths(12)));
        assertThat(PncpFalso.buscasDePreco.getFirst()).contains("estado=SP");
        RegraDeTeste.com(jdbc, "LICITACAO_PRECOS_ABRANGENCIA", "SP", () ->
                mvc.perform(get(buscaPrecos + "&brasil=true").with(operador())).andExpect(jsonPath("$.precos", hasSize(1)))
                        .andExpect(jsonPath("$.brasil").value(false)).andExpect(jsonPath("$.podeAmpliar").value(false)));
        mvc.perform(get(buscaPrecos.replace("13836", "999")).with(operador())).andExpect(status().isUnprocessableContent());
        mvc.perform(get(buscaPrecos.replace("13836", "1%26a=2")).with(operador())).andExpect(status().isUnprocessableContent());

        String referencia = JsonPath.read(achados, "$.precos[0].referencia");
        String escolhido = """
                [{"fonte":"PAINEL_PRECOS","origem":"TRIBUNAL MG (MG)","documento":"90550101000129","dataCotacao":"%s","valorUnitario":790,"referencia":"%s"}]
                """.formatted(LocalDate.now().minusDays(10), referencia);
        String comLote = json(enviar(post(base + "/lote"), operador(), escolhido).andExpect(status().isCreated())
                .andExpect(jsonPath("$.itens[0].cotacoes", hasSize(4))));
        recusa(post(base + "/lote"), operador(), escolhido, "já está na pesquisa");
        recusa(post(base + "/lote"), operador(), "[]", "ao menos um preço");
        enviar(post(base + "/lote"), consulta(), escolhido).andExpect(status().isForbidden());
        mvc.perform(get(buscaPrecos).with(operador())).andExpect(jsonPath("$.precos[0].incluido").value(true));
        List<Integer> incluida = JsonPath.read(comLote, "$.itens[0].cotacoes[?(@.valorUnitario == 790)].id");
        mvc.perform(delete(base + "/" + incluida.getFirst()).with(gestor())).andExpect(status().isNoContent());

        // Ainda não sai da preparatória
        String avancar = "{\"fase\":\"DIVULGACAO\",\"data\":\"" + LocalDate.now() + "\"}";
        recusa(post("/api/v1/licitacoes/processos/" + proc + "/fase"), operador(), avancar, "Termo de Referência");
        // Exigência em Tabelas: só avisa, não se aplica, ou muda só para outra forma de contratação
        String trPendente = "$.pendencias[?(@.aba == 'tr')].bloqueia";
        var consultar = get("/api/v1/licitacoes/processos/" + proc).with(consulta());
        RegraDeTeste.com(jdbc, "LICITACAO_EXIGE_TR_LICITACAO", "AVISO", () ->
                mvc.perform(consultar).andExpect(jsonPath(trPendente).value(false)));
        RegraDeTeste.com(jdbc, "LICITACAO_EXIGE_TR_LICITACAO", "NAO_SE_APLICA", () ->
                mvc.perform(consultar).andExpect(jsonPath(trPendente, hasSize(0))));
        RegraDeTeste.com(jdbc, "LICITACAO_EXIGE_TR_DISPENSA", "NAO_SE_APLICA", () ->
                mvc.perform(consultar).andExpect(jsonPath(trPendente).value(true)));
        // Seção do ETP exigida além das da lei
        String etp = "/api/v1/licitacoes/processos/" + proc + "/documentos/ETP";
        enviar(put(etp), operador(), """
                {"responsavel":"João","secoes":{"ETP_NECESSIDADE":"a","ETP_QUANTIDADES":"b","ETP_VALOR":"c",
                 "ETP_PARCELAMENTO":"d","ETP_VIABILIDADE":"e"}}""").andExpect(status().isOk())
                .andExpect(jsonPath("$.obrigatorias", hasSize(5)));
        RegraDeTeste.com(jdbc, "LICITACAO_SECAO_ETP_MERCADO", "OBRIGATORIO", () -> {
            recusa(post(etp + "/conclusao"), operador(), "", "V - Levantamento de mercado");
            mvc.perform(get(etp).with(consulta())).andExpect(jsonPath("$.obrigatorias", hasItem("ETP_MERCADO")));
        });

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

        administradorGeralMexeNoEncerrado(proc, itemId, "/v1/orgaos/08036157000189/compras/2026/" + seqCompra);
        administradorGeralMexeNoPcaPublicado(pcaId);
    }

    // ---------- Administrador Geral ----------

    private static RequestPostProcessor geral() {
        return jwt().jwt(j -> j.subject("geral.licitacoes"));
    }

    /** Quem não é geral é recusado; o geral é avisado; com a justificativa, passa. */
    private ResultActions liberando(java.util.function.Supplier<MockHttpServletRequestBuilder> r, String corpo, String... travas) throws Exception {
        enviar(r.get(), gestor(), corpo).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.liberar").doesNotExist());
        enviar(r.get(), geral(), corpo).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.liberar").value(travas[0]));
        return enviar(r.get().header("X-GRP-Liberar", String.join(",", travas)).header("X-GRP-Justificativa", "Erro%20de%20registro%20no%20processo"),
                geral(), corpo).andExpect(status().is2xxSuccessful());
    }

    private List<Chamada> sincronizar(String base) throws Exception {
        pncp.chamadas.clear();
        enviar(post(base + "/pncp"), gestor(), "").andExpect(jsonPath("$.sucesso").value(true));
        return List.copyOf(pncp.chamadas);
    }

    private void administradorGeralMexeNoEncerrado(long proc, long itemId, String compra) throws Exception {
        jdbc.update("INSERT INTO comum.usuario (login, nome) VALUES ('geral.licitacoes', 'Geral') ON CONFLICT DO NOTHING");
        jdbc.update("""
                INSERT INTO comum.usuario_perfil (usuario_id, perfil_id)
                SELECT u.id, p.id FROM comum.usuario u, comum.perfil p WHERE u.login = 'geral.licitacoes' AND p.administrador_geral
                ON CONFLICT DO NOTHING""");
        String base = "/api/v1/licitacoes/processos/" + proc;
        assertThat(sincronizar(base)).isEmpty();

        // Item e resultado do processo homologado: o PNCP recebe a retificação, não um segundo resultado
        String item = "{\"tipo\":\"MATERIAL\",\"descricao\":\"Cadeira giratória corrigida\",\"unidadeMedida\":\"Unidade\",\"quantidade\":%s}";
        String recusado = json(enviar(put(base + "/itens/" + itemId).header("X-GRP-Liberar", "LICITACAO_ENCERRADA")
                .header("X-GRP-Justificativa", "Erro%20de%20registro"), geral(), item.formatted("10")).andExpect(status().isUnprocessableContent()));
        assertThat((String) JsonPath.read(recusado, "$.detail")).contains("menor que a homologada");
        liberando(() -> put(base + "/itens/" + itemId), item.formatted("60"), "LICITACAO_ENCERRADA")
                .andExpect(jsonPath("$.resumo.situacao").value("HOMOLOGADA")).andExpect(jsonPath("$.resumo.pncpPendente").value(true));
        long fornecedor = jdbc.queryForObject("SELECT fornecedor_id FROM licitacoes.processo_item WHERE id = ?", Long.class, itemId);
        String resultado = "{\"situacao\":\"HOMOLOGADO\",\"fornecedorId\":" + fornecedor + ",\"porteFornecedor\":3,\"quantidadeHomologada\":55,"
                + "\"valorUnitarioHomologado\":800,\"dataResultado\":\"" + LocalDate.now() + "\"}";
        liberando(() -> put(base + "/itens/" + itemId + "/resultado"), resultado, "LICITACAO_ENCERRADA");
        List<Chamada> c = sincronizar(base);
        assertThat(c).extracting(x -> x.metodo() + " " + x.caminho()).containsExactly("PATCH " + compra + "/itens/1",
                "PUT " + compra + "/itens/1/resultados/1");
        assertThat(c.get(0).corpo()).contains("corrigida", "\"justificativa\"").doesNotContain("situacaoCompraItemId");
        assertThat(c.get(1).corpo()).contains("\"quantidadeHomologada\":55", "\"situacaoCompraItemResultadoId\":1");
        assertThat(sincronizar(base)).isEmpty();

        // Reabre: fica em andamento na fase escolhida; desfazer o vencedor cancela o resultado no PNCP
        liberando(() -> post(base + "/fase/volta"), "{\"fase\":\"HOMOLOGACAO\",\"observacao\":\"Recurso provido\"}", "LICITACAO_ENCERRADA")
                .andExpect(jsonPath("$.resumo.situacao").value("EM_ANDAMENTO")).andExpect(jsonPath("$.resumo.fase").value("HOMOLOGACAO"));
        enviar(put(base + "/itens/" + itemId + "/resultado"), operador(), "{\"situacao\":\"FRACASSADO\",\"dataResultado\":\"" + LocalDate.now() + "\"}")
                .andExpect(status().isOk());
        // Item novo depois da preparatória também vai para a contratação já publicada
        liberando(() -> post(base + "/itens"), item.formatted("3"), "LICITACAO_FORA_DA_PREPARATORIA");
        long novo = jdbc.queryForObject("SELECT max(id) FROM licitacoes.processo_item WHERE processo_id = ?", Long.class, proc);
        c = sincronizar(base);
        assertThat(c).extracting(x -> x.metodo() + " " + x.caminho()).containsExactly("PATCH " + compra,
                "PUT " + compra + "/itens/1/resultados/1", "PATCH " + compra + "/itens/1", "POST " + compra + "/itens");
        assertThat(c.get(1).corpo()).contains("\"niFornecedor\":\"45678901000175\"", "\"situacaoCompraItemResultadoId\":2", "\"dataCancelamento\"");
        assertThat(c.get(3).corpo()).startsWith("[{\"numeroItem\":2");
        String naoSai = json(enviar(delete(base + "/itens/" + novo).header("X-GRP-Liberar", "LICITACAO_FORA_DA_PREPARATORIA")
                .header("X-GRP-Justificativa", "Erro%20de%20registro"), geral(), "").andExpect(status().isUnprocessableContent()));
        assertThat((String) JsonPath.read(naoSai, "$.detail")).contains("não exclui item");

        // Documento publicado: sai do portal e do GRP. Se o PNCP recusar, nada muda aqui
        mvc.perform(multipart(base + "/arquivos").file(new MockMultipartFile("arquivo", "ata.pdf", "application/pdf", "%PDF-1.4 ata".getBytes()))
                .param("titulo", "Ata errada").param("tipoDocumento", "2").with(operador())).andExpect(status().isCreated());
        sincronizar(base);
        long arquivo = jdbc.queryForObject("SELECT id FROM licitacoes.arquivo WHERE processo_id = ? AND titulo = 'Ata errada'", Long.class, proc);
        recusa(delete(base + "/arquivos/" + arquivo), gestor(), "", "já foi publicado");
        pncp.proxima = () -> new ClientePncp.Resposta(422, "{\"message\":\"Documento em uso\"}", null);
        liberando(() -> post(base + "/pncp/arquivos/" + arquivo + "/exclusao"), "", "PNCP_PUBLICADO").andExpect(jsonPath("$.sucesso").value(false));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM licitacoes.arquivo WHERE id = ?", Integer.class, arquivo)).isEqualTo(1);
        pncp.chamadas.clear();
        liberando(() -> post(base + "/pncp/arquivos/" + arquivo + "/exclusao"), "", "PNCP_PUBLICADO").andExpect(jsonPath("$.sucesso").value(true));
        assertThat(pncp.chamadas).containsExactly(new Chamada("DELETE", compra + "/arquivos/2", "{\"justificativa\":\"Erro de registro no processo\"}"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM licitacoes.arquivo WHERE id = ?", Integer.class, arquivo)).isZero();

        // Publicado não se exclui do GRP; primeiro a publicação sai do PNCP, e o que era dela volta a ser inédito
        recusa(delete(base), geral(), "", "Exclua primeiro a publicação");
        pncp.chamadas.clear();
        liberando(() -> post(base + "/pncp/exclusao"), "", "PNCP_PUBLICADO").andExpect(jsonPath("$.sucesso").value(true));
        assertThat(pncp.chamadas).extracting(x -> x.metodo() + " " + x.caminho()).containsExactly("DELETE " + compra);
        mvc.perform(get(base).with(consulta())).andExpect(jsonPath("$.resumo.publicadoPncp").value(false));

        // Correção só do registro, sem envio
        pncp.chamadas.clear();
        liberando(() -> post(base + "/pncp/correcao"), "{\"ano\":2026,\"numero\":777}", "PNCP_PUBLICADO");
        mvc.perform(get(base).with(consulta())).andExpect(jsonPath("$.pncpSequencial").value(777));
        liberando(() -> post(base + "/pncp/correcao"), "{}", "PNCP_PUBLICADO");
        assertThat(pncp.chamadas).isEmpty();

        liberando(() -> delete(base), "", "EXCLUSAO_LICITACAO");
        mvc.perform(get(base).with(consulta())).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM comum.evento_auditoria WHERE tipo = 'LIBERACAO' AND usuario = 'geral.licitacoes'",
                Integer.class)).isGreaterThanOrEqualTo(10);
    }

    private void administradorGeralMexeNoPcaPublicado(long pca) throws Exception {
        String base = "/api/v1/pca/planos/" + pca;
        int numero = jdbc.queryForObject("SELECT pncp_sequencial FROM licitacoes.pca WHERE id = ?", Integer.class, pca);
        pncp.chamadas.clear();
        liberando(() -> post(base + "/pncp/exclusao"), "", "PNCP_PUBLICADO").andExpect(jsonPath("$.sucesso").value(true));
        assertThat(pncp.chamadas).hasSize(1);
        assertThat(pncp.chamadas.getFirst().metodo()).isEqualTo("DELETE");
        assertThat(pncp.chamadas.getFirst().caminho()).endsWith("/pca/" + LocalDate.now().getYear() + "/" + numero);
        mvc.perform(get(base).with(consulta())).andExpect(jsonPath("$.resumo.pncpSequencial").doesNotExist())
                .andExpect(jsonPath("$.resumo.situacao").value("APROVADO"));
        liberando(() -> post(base + "/pncp/correcao"), "{\"numero\":" + numero + "}", "PNCP_PUBLICADO");
        mvc.perform(get(base).with(consulta())).andExpect(jsonPath("$.resumo.pncpSequencial").value(numero))
                .andExpect(jsonPath("$.resumo.situacao").value("PUBLICADO"));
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
        enviar(post("/api/v1/pca/planos/" + pca + "/aprovacao"), gestor(), "{\"data\":\"" + LocalDate.now() + "\",\"ato\":\"Ato 1\",\"autoridade\":\"Defensora Pública-Geral\"}")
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
        enviar(post("/api/v1/pca/planos/" + pca + "/aprovacao"), gestor(), "{\"data\":\"" + LocalDate.now() + "\",\"ato\":\"Ato 2\",\"autoridade\":\"Defensora Pública-Geral\"}")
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
                .andExpect(jsonPath("$.secoes[?(@.chave == 'ETP_NECESSIDADE')].titulo", hasSize(1)));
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
            assertThat(wb.getSheet("Demandas").getRow(0).getCell(0).getStringCellValue()).isEqualTo("Nº do DFD *");
            assertThat(wb.getSheet("Demandas").getDataValidations()).isNotEmpty();
            assertThat(wb.getSheet("Instruções")).isNotNull();
        }

        // Nº, área, conclusão, objeto, justificativa, prioridade, responsáveis, vigente, tipo, classe, código da classe,
        // PDM, descrição, código, categoria, unidade, qtd, valor
        Object[][] comErro = {
                {"A", "Regional Santos", "15/03/" + ano, "Toner", "Impressoras", "Urgente", "Ana", null, "Material",
                        "Suprimentos", "7045", null, "Toner preto", "1234", null, "Unidade", 10, "89,90"},
                {"B", "Regional Santos", "15/03/" + (ano - 1), "Limpeza", "Sede nova", "Alta", "Ana", null, "Serviço",
                        "Serviços de limpeza", "853", null, "Limpeza", null, "Categoria X", "Mês", 12, 0},
        };
        String r = json(mvc.perform(multipart("/api/v1/pca/demandas/importacao")
                .file(new MockMultipartFile("arquivo", "d.xlsx", null, preencher(modelo, comErro)))
                .param("unidadeGestoraId", String.valueOf(ug)).param("ano", String.valueOf(ano)).with(requisitante()))
                .andExpect(status().isOk()));
        List<String> erros = JsonPath.read(r, "$.erros");
        assertThat(erros).anyMatch(e -> e.startsWith("Linha 2, Prioridade"))
                .anyMatch(e -> e.startsWith("Linha 3, Categoria"))
                .anyMatch(e -> e.startsWith("Linha 3, Val. unit."));
        assertThat((List<?>) JsonPath.read(r, "$.criadas")).isEmpty();

        // Data fora do ano: o erro vem da própria demanda, com o número da linha
        Object[][] foraDoAno = {{"1", "Regional Santos", "15/03/" + (ano - 1), "Toner", "Impressoras", "Alta", "Ana",
                null, "Material", "Suprimentos", "7045", null, "Toner preto", "1234", null, "Unidade", 10, "89,90"}};
        r = json(mvc.perform(multipart("/api/v1/pca/demandas/importacao")
                .file(new MockMultipartFile("arquivo", "d.xlsx", null, preencher(modelo, foraDoAno)))
                .param("unidadeGestoraId", String.valueOf(ug)).param("ano", String.valueOf(ano)).with(requisitante())));
        assertThat((List<String>) JsonPath.read(r, "$.erros")).singleElement().asString()
                .startsWith("Demanda 1 (linha 2)").contains("dentro de " + ano);

        // Mesma demanda com dados diferentes na segunda linha: não escolhe por conta própria
        Object[][] divergente = {
                {"1", "Regional Santos", "15/03/" + ano, "Toner", "Impressoras", "Alta", "Ana", null, "Material",
                        "Suprimentos", "7045", null, "Toner preto", "1234", null, "Unidade", 10, "89,90"},
                {"1", "regional  santos", ano + "-03-15", "Toner", "Outra justificativa", "Baixa", "Ana", "Contrato 1",
                        "Material", "Suprimentos", "7045", null, "Toner azul", "1235", null, "Unidade", 10, "89,90"}};
        r = json(mvc.perform(multipart("/api/v1/pca/demandas/importacao")
                .file(new MockMultipartFile("arquivo", "d.xlsx", null, preencher(modelo, divergente)))
                .param("unidadeGestoraId", String.valueOf(ug)).param("ano", String.valueOf(ano)).with(requisitante())));
        assertThat((List<String>) JsonPath.read(r, "$.erros")).hasSize(3)
                .anyMatch(e -> e.startsWith("Linha 3, Justificativa") && e.contains("diferente da linha 2"))
                .anyMatch(e -> e.startsWith("Linha 3, Prioridade")).anyMatch(e -> e.startsWith("Linha 3, Contratação vigente"));

        Object[][] certas = {
                {"1", "Regional Santos", "15/03/" + ano, "Suprimentos de impressão", "Impressoras novas", "Alta",
                        "Ana Lima, Diretora; Rui", null, "Material", "Suprimentos", "7045", null, "Toner preto", "1234",
                        null, "Unidade", 10, "89,90"},
                {"1", null, null, null, null, null, null, null, "M", "Suprimentos", "7045", "Toner", null, "1235", null, null, 5, 120},
                {"18/" + (ano - 1), "Sede", "01/02/" + ano, "Limpeza da sede nova", "Prédio novo", "Média", null,
                        "Contrato 1/2024", "Serviço", "Serviços de limpeza", "853", null, "Limpeza e conservação", null,
                        null, "Mês", 12, "R$ 10.000,00"},
        };
        r = json(mvc.perform(multipart("/api/v1/pca/demandas/importacao")
                .file(new MockMultipartFile("arquivo", "d.xlsx", null, preencher(modelo, certas)))
                .param("unidadeGestoraId", String.valueOf(ug)).param("ano", String.valueOf(ano))
                .param("enviar", "true").with(requisitante())).andExpect(status().isOk()));
        assertThat((List<?>) JsonPath.read(r, "$.erros")).isEmpty();
        assertThat((List<?>) JsonPath.read(r, "$.criadas")).hasSize(2);
        assertThat((List<String>) JsonPath.read(r, "$.criadas[*].situacao")).containsOnly("ENVIADA");
        assertThat((List<Integer>) JsonPath.read(r, "$.criadas[*].numero")).containsExactly(18, 19);
        assertThat((List<String>) JsonPath.read(r, "$.criadas[1].responsaveis[*].nome")).containsExactly("Ana Lima", "Rui");
        assertThat(((Number) JsonPath.read(r, "$.criadas[1].valorTotal")).doubleValue()).isEqualTo(1499.0);
        assertThat(((Number) JsonPath.read(r, "$.criadas[0].valorTotal")).doubleValue()).isEqualTo(120000.0);
        assertThat((String) JsonPath.read(r, "$.criadas[0].categoria")).isEqualTo("Serviço");

        // Sem as colunas opcionais também importa (noutra UG, para não mudar as contagens daqui); sem uma obrigatória, não
        for (String coluna : List.of("Contratação vigente", "Código CATMAT/CATSER", "Qtd *")) {
            byte[] semColuna = preencher(modelo, new Object[][] {{"1", "Sede", "15/03/" + ano, "Toner", "Impressoras",
                    "Alta", "Ana", null, "Material", "Suprimentos", null, null, "Toner preto", null, null, "Unidade", 10, "89,90"}});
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
                assertThat((List<String>) JsonPath.read(s, "$.erros")).singleElement().asString().contains("Qtd");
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
            assertThat(List.of(aba.getRow(3).getCell(5).getStringCellValue(), aba.getRow(4).getCell(5).getStringCellValue()))
                    .containsExactlyInAnyOrder("Suprimentos de impressão", "Limpeza da sede nova");
            assertThat(wb.getSheet("Itens das demandas").getLastRowNum()).isEqualTo(5);
        }

        // Baixar o PCA completo
        String pca = json(enviar(post("/api/v1/pca/planos"), gestor(),
                "{\"unidadeGestoraId\":%d,\"ano\":%d}".formatted(ug, ano)).andExpect(status().isCreated()));
        long pcaId = id(pca, "$.resumo.id");
        long demId = ((Number) JsonPath.read(r, "$.criadas[1].id")).longValue();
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
            assertThat(itens.getRow(4).getCell(19).getStringCellValue()).isIn("18/" + (ano - 1), "19/" + LocalDate.now().getYear());
        }
    }

    /** PDMs copiados do Compras.gov.br, pesquisa e preenchimento do código pelo nome (ou do nome pelo código). */
    @Test
    void pesquisaDePdm() throws Exception {
        String base = "/api/v1/pca/catalogo/pdm";
        mvc.perform(post(base).with(requisitante())).andExpect(status().isForbidden());
        mvc.perform(get(base + "/situacao").with(requisitante())).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        mvc.perform(post(base).with(gestor())).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.atualizadoEm").isNotEmpty());

        // Palavras em qualquer ordem, sem acento; o PDM inativo não aparece
        assertThat(codigos(base, "videoconferencia EQUIP", null)).containsExactly("13836");
        assertThat(codigos(base, "impressao", null)).isEmpty();
        assertThat(codigos(base, "138", null)).containsExactly("13836");
        assertThat(codigos(base, "100%", null)).containsExactly("500");
        // Os da classe vêm primeiro; sem texto, só os da classe
        assertThat(codigos(base, "equipamento", null)).containsExactly("13836", "283");
        assertThat(codigos(base, "equipamento", "8115")).containsExactly("283", "13836");
        assertThat(codigos(base, "", "7025")).containsExactly("13836");
        assertThat(codigos(base, "", null)).isEmpty();
        mvc.perform(get(base).param("busca", "283").with(requisitante())).andExpect(jsonPath("$[0].nome").value("CABO EQUIPAMENTO"))
                .andExpect(jsonPath("$[0].classeNome").value("CAIXAS, CAIXOTES E ENGRADADOS"));

        // DFD: só o nome ganha o código, só o código (também na coluna do nome, como na planilha) ganha o nome
        int ano = LocalDate.now().getYear() + 2;
        String item = "{\"tipo\":\"MATERIAL\",\"classificacaoSuperiorNome\":\"Equipamentos de entrada de dados\",\"quantidade\":1,\"valorUnitario\":1,";
        String dem = json(enviar(post("/api/v1/pca/demandas"), requisitante(), """
                {"unidadeGestoraId":%d,"ano":%d,"unidadeRequisitante":"CTI","objeto":"PDM","justificativa":"x",
                 "dataDesejada":"%d-12-31","prioridade":"MEDIA","itens":[%s"pdmDescricao":"Equipamento videoconferencia"},
                 %s"pdmCodigo":"13836"},%s"pdmDescricao":"13836"},%s"pdmDescricao":"Fora do catálogo"}]}
                """.formatted(idUg("420101"), ano, ano, item, item, item, item)).andExpect(status().isCreated()));
        assertThat((List<String>) JsonPath.read(dem, "$.itens[*].pdmCodigo")).containsExactly("13836", "13836", "13836", null);
        assertThat((List<String>) JsonPath.read(dem, "$.itens[*].pdmDescricao")).containsExactly("EQUIPAMENTO VIDEOCONFERÊNCIA",
                "EQUIPAMENTO VIDEOCONFERÊNCIA", "EQUIPAMENTO VIDEOCONFERÊNCIA", "Fora do catálogo");

        // Leitura incompleta não apaga nem troca o que já havia
        PncpFalso.totalDePdms = 6;
        try {
            recusa(post(base), gestor(), "", "incompleta");
        } finally {
            PncpFalso.totalDePdms = 5;
        }
        assertThat(codigos(base, "papelao", null)).containsExactly("501");
    }

    private List<String> codigos(String base, String busca, String classe) throws Exception {
        return JsonPath.read(json(mvc.perform(get(base).param("busca", busca).param("classe", classe == null ? "" : classe)
                .with(requisitante())).andExpect(status().isOk())), "$[*].codigo");
    }

    /** Catálogo do Compras.gov.br, relacionamentos, acompanhamento e PCA maior que o limite do PNCP por envio. */
    @Test
    void dfdComoNoComprasEPcaEmLotes() throws Exception {
        mvc.perform(post("/api/v1/pca/catalogo").with(requisitante())).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/pca/catalogo").with(gestor())).andExpect(status().isOk())
                .andExpect(jsonPath("$.MATERIAL").value(2)).andExpect(jsonPath("$.SERVICO").value(1));
        mvc.perform(get("/api/v1/pca/catalogo").with(requisitante())).andExpect(jsonPath("$.length()").value(3));

        long ug = idUg("420031");
        int ano = LocalDate.now().getYear() + 2;
        String dfd = """
                {"unidadeGestoraId":%d,"ano":%d,"unidadeRequisitante":"Coordenadoria de Tecnologia da Informação",
                 "objeto":"Soluções de colaboração","justificativa":"Ampliar a colaboração","dataDesejada":"%d-12-31",
                 "prioridade":"MEDIA","relacionadas":[%s],
                 "itens":[{"tipo":"SERVICO","classificacaoSuperiorNome":"Serviços de computação em nuvem","quantidade":1,"valorUnitario":470000},
                          {"tipo":"MATERIAL","classificacaoSuperiorNome":"Equipamentos de entrada de dados","quantidade":1,"valorUnitario":210000}]}
                """;
        String um = json(enviar(post("/api/v1/pca/demandas"), requisitante(), dfd.formatted(ug, ano, ano, "")).andExpect(status().isCreated()));
        // Materiais e serviços numerados em separado, com o código achado pelo nome no catálogo
        assertThat((List<Integer>) JsonPath.read(um, "$.itens[*].numero")).containsExactly(1, 1);
        assertThat((List<String>) JsonPath.read(um, "$.itens[*].classificacaoSuperiorCodigo")).containsExactly("7025", "164");
        assertThat((String) JsonPath.read(um, "$.numeroAno")).endsWith("/" + LocalDate.now().getYear());
        long idUm = id(um, "$.id");
        String dois = json(enviar(post("/api/v1/pca/demandas"), requisitante(), dfd.formatted(ug, ano, ano, idUm)).andExpect(status().isCreated()));
        long idDois = id(dois, "$.id");
        mvc.perform(get("/api/v1/pca/demandas/" + idUm).with(requisitante())).andExpect(jsonPath("$.relacionadaPor[0].id").value(idDois));
        recusa(put("/api/v1/pca/demandas/" + idUm), requisitante(), dfd.formatted(ug, ano, ano, idUm), "ele mesmo");
        recusa(post("/api/v1/pca/demandas"), requisitante(), dfd.formatted(ug, ano, ano, "").replace("Soluções", "x".repeat(200)), "objeto");
        mvc.perform(post("/api/v1/pca/demandas/" + idUm + "/envio").with(requisitante())).andExpect(status().isOk());
        enviar(post("/api/v1/pca/demandas/" + idUm + "/acompanhamentos"), requisitante(), "{\"texto\":\"Aguardando cotação\"}")
                .andExpect(jsonPath("$.acompanhamentos[0].texto").value("DFD enviado para análise."))
                .andExpect(jsonPath("$.acompanhamentos[1].texto").value("Aguardando cotação"))
                .andExpect(jsonPath("$.acompanhamentos[1].em").isNotEmpty());
        enviar(post("/api/v1/pca/demandas/" + idUm + "/analise"), gestor(), "{\"decisao\":\"INCLUIR_NO_PCA\"}").andExpect(status().isOk());
        String pcas = json(mvc.perform(get("/api/v1/pca/planos").with(consulta())));
        long pca = ((List<Integer>) JsonPath.read(pcas, "$[?(@.ano == " + ano + " && @.unidadeGestora.codigo == '420031')].id")).getFirst();

        // Mais itens do que o PNCP aceita num envio, com um buraco na numeração
        jdbc.update("""
                INSERT INTO licitacoes.pca_item (pca_id, numero_item, categoria_pca, catalogo, tipo, classificacao_superior_codigo,
                    classificacao_superior_nome, unidade_fornecimento, quantidade, valor_unitario, valor_total,
                    valor_orcamento_exercicio, data_desejada, criado_por)
                SELECT ?, n, 1, 1, 'MATERIAL', '7025', 'Equipamentos', 'Unidade', 1, 1, 1, 1, make_date(?, 6, 30), 'teste'
                  FROM generate_series(4, 1006) n""", pca, ano);
        enviar(put("/api/v1/licitacoes/pncp/unidades/" + ug), gestor(), "{\"cnpjOrgao\":\"08.036.157/0001-89\",\"codigoUnidade\":\"990099\"}")
                .andExpect(status().isOk());
        enviar(post("/api/v1/pca/planos/" + pca + "/aprovacao"), gestor(), "{\"data\":\"" + LocalDate.now()
                + "\",\"ato\":\"Ato 3\",\"autoridade\":\"Defensora Pública-Geral\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.resumo.autoridadeAprovacao").value("Defensora Pública-Geral"))
                .andExpect(jsonPath("$.itens[1004].numeroItem").value(1005));
        mvc.perform(get("/api/v1/pca/planos/" + pca + "/pncp").with(consulta())).andExpect(jsonPath("$.length()").value(2));
        pncp.chamadas.clear();
        String r = json(mvc.perform(post("/api/v1/pca/planos/" + pca + "/pncp").with(gestor())).andExpect(status().isOk()));
        assertThat((Boolean) JsonPath.read(r, "$.sucesso")).isTrue();
        assertThat(pncp.chamadas).hasSize(2);
        assertThat((List<?>) JsonPath.read(pncp.chamadas.get(0).corpo(), "$.itensPlano")).hasSize(1000);
        assertThat((List<Integer>) JsonPath.read(pncp.chamadas.get(1).corpo(), "$[*].numeroItem")).containsExactly(1001, 1002, 1003, 1004, 1005);
        assertThat(pncp.chamadas.get(1).caminho()).endsWith("/" + pncp.sequencial + "/itens");
        mvc.perform(get("/api/v1/pca/planos/" + pca).with(consulta())).andExpect(jsonPath("$.resumo.situacao").value("PUBLICADO"));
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

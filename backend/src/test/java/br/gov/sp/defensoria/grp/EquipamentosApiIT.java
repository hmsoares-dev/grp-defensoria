package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Licenças de software, equipamentos de cada tipo, os termos e a assinatura deles no GRP. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class EquipamentosApiIT {

    private static final String URL = "/api/v1/equipamentos";

    /** Tipos que a migração cria. */
    private static final int CELULAR = 1;
    private static final int MODEM = 2;

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;

    private static RequestPostProcessor como(String papel) {
        return jwt().jwt(j -> j.subject("equip." + papel.toLowerCase())).authorities(new SimpleGrantedAuthority("ROLE_" + papel));
    }

    private ResultActions enviar(MockHttpServletRequestBuilder r, String corpo) throws Exception {
        return mvc.perform(r.contentType(MediaType.APPLICATION_JSON).content(corpo).with(como("ADMINISTRADOR")));
    }

    private void recusa(MockHttpServletRequestBuilder r, String corpo, String mensagem) throws Exception {
        enviar(r, corpo).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.detail").value(containsString(mensagem)));
    }

    private long criar(String caminho, String corpo, String id) throws Exception {
        return ((Number) ler(enviar(post(URL + caminho), corpo).andExpect(status().isCreated()), id)).longValue();
    }

    private static <T> T ler(ResultActions r, String caminho) throws Exception {
        return JsonPath.read(r.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8), caminho);
    }

    /** IMEI sorteado, com o algarismo de conferência certo. */
    private static String imei() {
        String n = "35%012d".formatted(ThreadLocalRandom.current().nextLong(1_000_000_000_000L));
        int soma = 0;
        for (int i = 0; i < 14; i++) {
            int v = (n.charAt(i) - '0') * (i % 2 == 0 ? 1 : 2);
            soma += v > 9 ? v - 9 : v;
        }
        return n + (10 - soma % 10) % 10;
    }

    private static String linha() {
        return "119%08d".formatted(ThreadLocalRandom.current().nextInt(100_000_000));
    }

    private static String aparelho(int tipo, String imei, String linha) {
        return """
                {"tipoId":%s,"modelo":"Galaxy A55","imei":"%s","linha":"%s","operadora":"VIVO"}""".formatted(tipo, imei, linha);
    }

    private static String entrega(String data, String extra) {
        return """
                {"responsavel":"Ana Lima","matricula":"12345","cargo":"Defensora Pública",%s"dataEntrega":"%s",
                 "acessorios":"Carregador, Cabo USB","estado":"Novo"}""".formatted(extra, data);
    }

    private static String devolucao(String desfecho, String data, String extra) {
        return """
                {"desfecho":"%s","data":"%s","recebedor":"Rui Alves","acessorios":"Carregador","estado":"Usado, em bom estado"%s}"""
                .formatted(desfecho, data, extra);
    }

    @Test
    void cadastroConfereImeiELinha() throws Exception {
        String imei = imei();
        String linha = linha();
        String formatado = imei.substring(0, 6) + "-" + imei.substring(6, 14) + "/" + imei.substring(14);
        long id = criar("/aparelhos", aparelho(CELULAR, formatado, "(11) " + linha.substring(2, 7) + "-" + linha.substring(7)), "$.aparelho.id");
        enviar(get(URL + "/aparelhos/" + id), "").andExpect(jsonPath("$.aparelho.imei").value(imei))
                .andExpect(jsonPath("$.aparelho.linha").value(linha)).andExpect(jsonPath("$.aparelho.operadoraNome").value("Vivo"))
                .andExpect(jsonPath("$.aparelho.situacao").value("DISPONIVEL"));

        String trocado = imei.substring(0, 14) + (imei.charAt(14) == '9' ? '0' : (char) (imei.charAt(14) + 1));
        recusa(post(URL + "/aparelhos"), aparelho(CELULAR, trocado, linha()), "não confere");
        recusa(post(URL + "/aparelhos"), aparelho(CELULAR, "123", linha()), "15 algarismos");
        recusa(post(URL + "/aparelhos"), aparelho(MODEM, imei, linha()), "Já existe um equipamento com esse IMEI: telefone celular");
        recusa(post(URL + "/aparelhos"), aparelho(MODEM, imei(), linha), "Tire a linha de lá");
        recusa(post(URL + "/aparelhos"), aparelho(MODEM, imei(), "999"), "com DDD");
        recusa(post(URL + "/aparelhos"), aparelho(MODEM, imei(), linha()).replace("VIVO", "INVENTADA"), "operadora na lista");

        // a linha do aparelho baixado pode ir para outro, e então ele não volta com ela
        recusa(put(URL + "/aparelhos/" + id + "/situacao"), "{\"situacao\":\"BAIXADO\"}", "Informe o motivo");
        enviar(put(URL + "/aparelhos/" + id + "/situacao"), "{\"situacao\":\"BAIXADO\",\"motivo\":\"Troca do contrato\"}").andExpect(status().isOk());
        long modem = criar("/aparelhos", aparelho(MODEM, imei(), linha), "$.aparelho.id");
        recusa(put(URL + "/aparelhos/" + id + "/situacao"), "{\"situacao\":\"DISPONIVEL\",\"motivo\":\"Engano\"}", "está em outro equipamento: modem");
        enviar(get(URL + "/aparelhos?tipo=2"), "").andExpect(jsonPath("$[*].id", hasItem((int) modem)))
                .andExpect(jsonPath("$[*].id", not(hasItem((int) id))));
        recusa(post(URL + "/aparelhos/" + id + "/entregas"), entrega("2026-01-10", ""), "Só o equipamento disponível");
        recusa(put(URL + "/aparelhos/" + modem), aparelho(MODEM, imei, linha), "Já existe um equipamento com esse IMEI: telefone celular");
        enviar(delete(URL + "/aparelhos/" + modem), "").andExpect(status().isNoContent());
    }

    @Test
    void daEntregaADevolucaoComOsTermos() throws Exception {
        long id = criar("/aparelhos", aparelho(CELULAR, imei(), linha()), "$.aparelho.id");
        String url = URL + "/aparelhos/" + id;
        recusa(post(url + "/entregas"), entrega(LocalDate.now().plusDays(1).toString(), ""), "não pode ser futura");
        recusa(post(url + "/entregas"), entrega("2026-01-10", "").replace("Ana Lima", " "), "Informe o responsável");
        long e = criar("/aparelhos/" + id + "/entregas", entrega("2026-01-10", ""), "$.entregas[0].id");
        String entrega = URL + "/entregas/" + e;
        recusa(post(url + "/entregas"), entrega("2026-02-10", ""), "está com Ana Lima");
        recusa(put(url + "/situacao"), "{\"situacao\":\"BAIXADO\",\"motivo\":\"x\"}", "Registre a devolução");

        ResultActions r = enviar(get(url), "").andExpect(jsonPath("$.aparelho.situacao").value("EM_USO"))
                .andExpect(jsonPath("$.aparelho.atual.responsavel").value("Ana Lima"))
                .andExpect(jsonPath("$.aparelho.faltaTermo").value("ATRASADO"));
        String termo = ler(r, "$.entregas[0].termoRecebimento");
        assertThat(termo).startsWith("TERMO DE RECEBIMENTO").contains("Eu, Ana Lima, matrícula 12345", "Modelo: Galaxy A55",
                "Operadora: Vivo", "(11) 9", "em 10/01/2026", "Patrimônio: não consta\nAcessórios:").doesNotContain("{");

        // corrigir os dados refaz o termo; com o número do SEI, ele não muda mais
        enviar(put(entrega), entrega("2026-01-12", "")).andExpect(jsonPath("$.entregas[0].termoRecebimento").value(containsString("12/01/2026")));
        enviar(put(entrega), entrega("2026-01-12", "\"sei\":\"0012345\",")).andExpect(jsonPath("$.aparelho.faltaTermo").value((Object) null));
        enviar(put(entrega), entrega("2026-01-13", "\"sei\":\"0012345\","))
                .andExpect(jsonPath("$.entregas[0].dataEntrega").value("2026-01-13"))
                .andExpect(jsonPath("$.entregas[0].termoRecebimento").value(containsString("12/01/2026")));
        byte[] word = enviar(get(entrega + "/termos/RECEBIMENTO/word"), "").andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (XWPFWordExtractor x = new XWPFWordExtractor(new XWPFDocument(new ByteArrayInputStream(word)))) {
            assertThat(x.getText()).contains("Eu, Ana Lima", "Comprometo-me a:");
        }
        enviar(get(entrega + "/termos/DEVOLUCAO/word"), "").andExpect(status().isNotFound());

        recusa(post(entrega + "/devolucao"), devolucao("DEVOLVIDO", "2026-01-01", ",\"destino\":\"DISPONIVEL\""), "anterior à entrega");
        recusa(post(entrega + "/devolucao"), devolucao("DEVOLVIDO", "2026-03-01", ""), "Escolha como o equipamento fica");
        recusa(post(entrega + "/devolucao"), devolucao("DEVOLVIDO", "2026-03-01", ",\"destino\":\"DISPONIVEL\"").replace("Rui Alves", ""), "quem recebeu");
        enviar(post(entrega + "/devolucao"), devolucao("DEVOLVIDO", "2026-03-01", ",\"destino\":\"DISPONIVEL\"")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.aparelho.situacao").value("DISPONIVEL")).andExpect(jsonPath("$.aparelho.atual").value((Object) null))
                .andExpect(jsonPath("$.entregas[0].termoDevolucaoEstado.falta").value("ATRASADO"))
                .andExpect(jsonPath("$.entregas[0].termoDevolucao").value(containsString("Recebido por: Rui Alves")));
        recusa(delete(entrega), "", "já foi encerrada");
        enviar(put(entrega + "/devolucao"), devolucao("DEVOLVIDO", "2026-03-02", ",\"sei\":\"0099\""))
                .andExpect(jsonPath("$.aparelho.faltaTermo").value((Object) null))
                .andExpect(jsonPath("$.entregas[0].termoDevolucao").value(containsString("02/03/2026")));

        recusa(post(url + "/entregas"), entrega("2026-02-20", ""), "não pode ser anterior à devolução");
        long segunda = criar("/aparelhos/" + id + "/entregas", entrega("2026-03-05", "").replace("Ana Lima", "Bia Reis"), "$.entregas[0].id");
        recusa(delete(entrega + "/devolucao"), "", "entregue de novo");
        recusa(delete(url), "", "tem histórico");
        // entrega registrada por engano
        enviar(delete(URL + "/entregas/" + segunda), "").andExpect(status().isNoContent());
        enviar(delete(entrega + "/devolucao"), "").andExpect(status().isNoContent());
        enviar(get(url), "").andExpect(jsonPath("$.aparelho.situacao").value("EM_USO")).andExpect(jsonPath("$.entregas", hasSize(1)))
                .andExpect(jsonPath("$.entregas[0].termoDevolucao").value((Object) null));

        recusa(post(entrega + "/devolucao"), devolucao("EXTRAVIADO", "2026-04-01", ""), "boletim de ocorrência");
        enviar(post(entrega + "/devolucao"), devolucao("EXTRAVIADO", "2026-04-01", ",\"observacao\":\"Furto, BO 123/2026\""))
                .andExpect(jsonPath("$.aparelho.situacao").value("EXTRAVIADO")).andExpect(jsonPath("$.aparelho.motivoSituacao").value("Furto, BO 123/2026"))
                .andExpect(jsonPath("$.entregas[0].termoDevolucao").value((Object) null)).andExpect(jsonPath("$.aparelho.faltaTermo").value((Object) null));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM comum.evento_auditoria WHERE modulo = 'equipamentos'", Long.class)).isPositive();
    }

    private static final String TIPOS = "/api/v1/tipos-equipamento";

    private static String tipo(String nome, String inicio) {
        return """
                {"nome":"%s","plural":"%ss","usaImei":false,"usaLinha":false,"inicio":"%s","motivo":"Pedido da área"}""".formatted(nome, nome, inicio);
    }

    private static String campo(String formato, String nome, int ordem, String extra) {
        return """
                {"formato":"%s","nome":"%s","ordem":%d,"noTermo":true,"inicio":"%s","motivo":"Pedido da área"%s%s}"""
                .formatted(formato, nome, ordem, LocalDate.now(), extra, extra.contains("unico") ? "" : ",\"obrigatorio\":false,\"unico\":false");
    }

    /** Inclui o campo e devolve o número dele. */
    private long criarCampo(long tipo, String corpo) throws Exception {
        List<Integer> ids = ler(enviar(post(TIPOS + "/" + tipo + "/campos"), corpo).andExpect(status().isCreated()), "$.campos[*].id");
        return ids.getLast();
    }

    @Test
    void tipoNovoComCamposProprios() throws Exception {
        String hoje = LocalDate.now().toString();
        String nome = "Notebook " + ThreadLocalRandom.current().nextInt(1_000_000);
        recusa(post(TIPOS), tipo(nome, "2026-01-01"), "a partir de hoje");
        recusa(post(TIPOS), tipo("modem", hoje), "Já existe um tipo");
        long tipo = ((Number) ler(enviar(post(TIPOS), tipo(nome, hoje)).andExpect(status().isCreated()), "$.id")).longValue();

        long serie = criarCampo(tipo, campo("TEXTO", "Número de série", 1, ",\"obrigatorio\":true,\"unico\":true"));
        long memoria = criarCampo(tipo, campo("NUMERO", "Memória (GB)", 2, ""));
        long garantia = criarCampo(tipo, campo("DATA", "Garantia até", 3, ""));
        long tela = criarCampo(tipo, campo("LISTA", "Tela", 4, ",\"opcoes\":[\"14 pol.\",\"15 pol.\"]"));
        long interno = criarCampo(tipo, campo("SIM_NAO", "Tem trava", 5, "").replace("\"noTermo\":true", "\"noTermo\":false"));
        recusa(post(TIPOS + "/" + tipo + "/campos"), campo("TEXTO", "tela", 9, ""), "já tem um campo");
        recusa(post(TIPOS + "/" + tipo + "/campos"), campo("LISTA", "Cor", 9, ",\"opcoes\":[\"Azul\"]"), "duas opções");
        recusa(post(TIPOS + "/" + tipo + "/campos"), campo("TEXTO", "Cor", 0, ""), "posição na tela");

        String corpo = """
                {"tipoId":%d,"modelo":"Latitude","patrimonio":"P1","valores":{"%d":"%s","%d":"%s","%d":"%s","%d":"%s","%d":"SIM"}}""";
        recusa(post(URL + "/aparelhos"), corpo.formatted(tipo, serie, "", memoria, "16", garantia, "2028-01-31", tela, "14 pol.", interno), "Número de série");
        recusa(post(URL + "/aparelhos"), corpo.formatted(tipo, serie, "S1", memoria, "muita", garantia, "2028-01-31", tela, "14 pol.", interno), "só o número");
        recusa(post(URL + "/aparelhos"), corpo.formatted(tipo, serie, "S1", memoria, "16", garantia, "31/01/2028", tela, "14 pol.", interno), "data válida");
        recusa(post(URL + "/aparelhos"), corpo.formatted(tipo, serie, "S1", memoria, "16", garantia, "2028-01-31", tela, "20 pol.", interno), "Escolha na lista: Tela");
        String certo = corpo.formatted(tipo, serie, "S1", memoria, "1.024,50", garantia, "2028-01-31", tela, "14 pol.", interno);
        long id = criar("/aparelhos", certo, "$.aparelho.id");
        enviar(get(URL + "/aparelhos?tipo=" + tipo), "").andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].imei").value((Object) null))
                .andExpect(jsonPath("$[0].valores['" + memoria + "']").value("1024.5"));
        recusa(post(URL + "/aparelhos"), certo.replace("S1", "s1"), "Número de série s1 já está em outro equipamento: notebook");

        // o termo tem os campos do tipo e não fala de IMEI nem de linha; a entrega é de antes de o campo existir
        ResultActions r = enviar(post(URL + "/aparelhos/" + id + "/entregas"), entrega("2026-01-10", "")).andExpect(status().isCreated());
        String termo = ler(r, "$.entregas[0].termoRecebimento");
        assertThat(termo).contains("Equipamento: n" + nome.substring(1) + "\nModelo: Latitude\nPatrimônio: P1\n"
                + "Número de série: S1\nMemória (GB): 1024,5\nGarantia até: 31/01/2028\nTela: 14 pol.\nAcessórios:")
                .doesNotContain("IMEI", "Número da linha", "Operadora", "Tem trava");

        // mudança marcada fica no histórico e pode ser cancelada; no mesmo dia, corrige
        String amanha = LocalDate.now().plusDays(1).toString();
        enviar(post(TIPOS + "/campos/" + tela + "/periodos"), campo("LISTA", "Tamanho da tela", 4, ",\"opcoes\":[\"13 pol.\",\"15 pol.\"]").replace(hoje, amanha))
                .andExpect(jsonPath("$.campos[3].periodos", hasSize(2))).andExpect(jsonPath("$.campos[3].periodos[1].fim").value(hoje));
        recusa(post(TIPOS + "/campos/" + tela + "/fim"), "{\"aPartirDe\":\"" + LocalDate.now().plusDays(9) + "\",\"motivo\":\"x\"}", "mudança marcada");
        enviar(delete(TIPOS + "/campos/" + tela + "/marcada"), "").andExpect(status().isNoContent());
        enviar(post(TIPOS + "/campos/" + tela + "/periodos"), campo("LISTA", "Tamanho da tela", 4, ",\"opcoes\":[\"13 pol.\",\"15 pol.\"]"))
                .andExpect(jsonPath("$.campos[3].periodos", hasSize(1))).andExpect(jsonPath("$.campos[3].periodos[0].fim").value((Object) null));
        // a opção que saiu da lista continua valendo para quem já a tinha
        enviar(put(URL + "/aparelhos/" + id), certo).andExpect(status().isOk())
                .andExpect(jsonPath("$.entregas[0].termoRecebimento").value(containsString("Tamanho da tela: 14 pol.")));
        recusa(delete(TIPOS + "/campos/" + tela), "", "já foi preenchido");
        recusa(delete(TIPOS + "/" + tipo), "", "Já há equipamentos deste tipo");
        enviar(post(TIPOS + "/" + tipo + "/fim"), "{\"aPartirDe\":\"" + amanha + "\",\"motivo\":\"Não se usa mais\"}")
                .andExpect(jsonPath("$.periodos[0].motivoFim").value("Não se usa mais"));
        enviar(delete(TIPOS + "/" + tipo + "/marcada"), "").andExpect(status().isNoContent());
        // campo encerrado: sai da tela, mas o valor fica
        jdbc.update("UPDATE equipamentos.vigencia_campo SET inicio = inicio - 9, fim = inicio - 1 WHERE campo_id = ?", memoria);
        enviar(put(URL + "/aparelhos/" + id), certo.replace("1.024,50", "8")).andExpect(jsonPath("$.aparelho.valores['" + memoria + "']").value("1024.5"));

        long engano = ((Number) ler(enviar(post(TIPOS), tipo(nome + " engano", hoje)), "$.id")).longValue();
        long campo = criarCampo(engano, campo("TEXTO", "Cor", 1, ""));
        enviar(delete(TIPOS + "/campos/" + campo), "").andExpect(status().isNoContent());
        enviar(delete(TIPOS + "/" + engano), "").andExpect(status().isNoContent());
        enviar(get(TIPOS), "").andExpect(jsonPath("$.podeAlterar").value(true)).andExpect(jsonPath("$.tipos[*].id", hasItem((int) tipo)))
                .andExpect(jsonPath("$.tipos[*].id", not(hasItem((int) engano))));
        mvc.perform(get(TIPOS).with(como("GESTOR"))).andExpect(jsonPath("$.podeAlterar").value(false));
        mvc.perform(post(TIPOS).contentType(MediaType.APPLICATION_JSON).content(tipo("Outro", hoje)).with(como("GESTOR"))).andExpect(status().isForbidden());
    }

    private static RequestPostProcessor pessoa(String login) {
        return jwt().jwt(j -> j.subject(login)).authorities();
    }

    private ResultActions responder(long envio, String acao, String corpo, String login) throws Exception {
        return mvc.perform(post("/api/v1/meus-termos/" + envio + "/" + acao).contentType(MediaType.APPLICATION_JSON).content(corpo).with(pessoa(login)));
    }

    @Test
    void termoEnviadoEAssinadoNoGrp() throws Exception {
        String ana = "ana.lima" + ThreadLocalRandom.current().nextInt(1_000_000);
        long id = criar("/aparelhos", aparelho(CELULAR, imei(), linha()), "$.aparelho.id");
        long e = criar("/aparelhos/" + id + "/entregas", entrega("2026-01-10", ""), "$.entregas[0].id");
        String entrega = URL + "/entregas/" + e;
        String termo = entrega + "/termos/RECEBIMENTO";
        enviar(get(URL + "/aparelhos/" + id), "").andExpect(jsonPath("$.entregas[0].termoRecebimentoEstado.situacao").value("A_ENVIAR"))
                .andExpect(jsonPath("$.entregas[0].termoRecebimentoEstado.falta").value("ATRASADO"));
        recusa(post(termo + "/envio"), "{\"login\":\"Ana Lima\"}", "não tem espaço");
        recusa(post(entrega + "/termos/DEVOLUCAO/envio"), "{\"login\":\"ana\"}", "não tem termo de devolução");
        jdbc.update("INSERT INTO comum.usuario (login, nome, ativo, criado_por) VALUES (?, 'Inativa', FALSE, 'teste')", "x" + ana);
        recusa(post(termo + "/envio"), "{\"login\":\"x" + ana + "\"}", "está inativo");

        ResultActions r = enviar(post(termo + "/envio"), "{\"login\":\"" + ana.toUpperCase() + "\"}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.entregas[0].termoRecebimentoEstado.situacao").value("AGUARDANDO"))
                .andExpect(jsonPath("$.entregas[0].envios[0].nome").value("Ana Lima"));
        long primeiro = ((Number) ler(r, "$.entregas[0].envios[0].id")).longValue();
        recusa(post(termo + "/envio"), "{\"login\":\"outro\"}", "Cancele esse envio");
        // com o termo na mão da pessoa, o texto não muda
        recusa(put(entrega), entrega("2026-01-11", ""), "altera o texto");
        recusa(delete(entrega), "", "Cancele o envio antes de excluir");
        recusa(post(termo + "/cancelamento"), "{}", "Informe o motivo");
        enviar(post(termo + "/cancelamento"), "{\"motivo\":\"Data errada\"}").andExpect(jsonPath("$.entregas[0].termoRecebimentoEstado.situacao").value("A_ENVIAR"));
        responder(primeiro, "assinatura", "{\"concordo\":true}", ana).andExpect(status().isUnprocessableContent());
        enviar(put(entrega), entrega("2026-01-11", "")).andExpect(status().isOk());

        long segundo = ((Number) ler(enviar(post(termo + "/envio"), "{\"login\":\"" + ana + "\"}"), "$.entregas[0].envios[0].id")).longValue();
        responder(segundo, "recusa", "{}", ana).andExpect(status().isUnprocessableContent());
        responder(segundo, "recusa", "{\"motivo\":\"Não recebi o cabo\"}", ana).andExpect(status().isOk());
        enviar(get(URL + "/termos"), "").andExpect(jsonPath("$[?(@.entregaId == " + e + ")].estado.situacao", hasItem("RECUSADO")))
                .andExpect(jsonPath("$[?(@.entregaId == " + e + ")].estado.envio.motivo", hasItem("Não recebi o cabo")));

        long terceiro = ((Number) ler(enviar(post(termo + "/envio"), "{\"login\":\"" + ana + "\"}"), "$.entregas[0].envios[0].id")).longValue();
        // só a própria pessoa vê e assina, mesmo sem perfil nenhum no GRP
        mvc.perform(get("/api/v1/meus-termos").with(pessoa(ana))).andExpect(status().isOk()).andExpect(jsonPath("$.semLogin").value(false))
                .andExpect(jsonPath("$.termos", hasSize(2))).andExpect(jsonPath("$.termos[0].id").value((int) terceiro));
        mvc.perform(get("/api/v1/meus-termos").with(pessoa("curioso"))).andExpect(jsonPath("$.termos", hasSize(0)));
        responder(terceiro, "assinatura", "{\"concordo\":true}", "curioso").andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/meus-termos/" + terceiro + "/word").with(como("ADMINISTRADOR"))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/meus-termos")).andExpect(status().isUnauthorized());
        responder(terceiro, "assinatura", "{\"concordo\":false}", ana).andExpect(status().isUnprocessableContent());
        responder(terceiro, "assinatura", "{\"concordo\":true}", ana).andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("ASSINADO"))
                .andExpect(jsonPath("$.assinatura").value(containsString("Assinado eletronicamente no GRP por Ana Lima (" + ana + ")")));
        responder(terceiro, "assinatura", "{\"concordo\":true}", ana).andExpect(status().isUnprocessableContent());

        // assinado: resolvido, no Word com a assinatura, e não muda mais
        enviar(get(URL + "/aparelhos/" + id), "").andExpect(jsonPath("$.aparelho.faltaTermo").value((Object) null))
                .andExpect(jsonPath("$.entregas[0].termoRecebimentoEstado.envio.identidadeConfirmada").value(true));
        byte[] word = mvc.perform(get("/api/v1/meus-termos/" + terceiro + "/word").with(pessoa(ana))).andReturn().getResponse().getContentAsByteArray();
        try (XWPFWordExtractor x = new XWPFWordExtractor(new XWPFDocument(new ByteArrayInputStream(word)))) {
            assertThat(x.getText()).contains("Eu, Ana Lima", "Código de conferência: ");
        }
        enviar(put(entrega), entrega("2026-01-12", "")).andExpect(jsonPath("$.entregas[0].termoRecebimento").value(containsString("11/01/2026")));
        recusa(delete(entrega), "", "já foi assinado");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM equipamentos.envio_termo WHERE entrega_id = ?", Long.class, e)).isEqualTo(3);

        // a recusa do termo de uma devolução cancelada não passa para a devolução seguinte
        enviar(post(entrega + "/devolucao"), devolucao("DEVOLVIDO", "2026-03-01", ",\"destino\":\"DISPONIVEL\"")).andExpect(status().isCreated());
        long volta = ((Number) ler(enviar(post(entrega + "/termos/DEVOLUCAO/envio"), "{\"login\":\"rui\"}")
                .andExpect(jsonPath("$.entregas[0].envios[0].nome").value("Rui Alves")), "$.entregas[0].envios[0].id")).longValue();
        recusa(delete(entrega + "/devolucao"), "", "Cancele o envio antes de cancelar a devolução");
        responder(volta, "recusa", "{\"motivo\":\"Não fui eu\"}", "rui").andExpect(status().isOk());
        enviar(delete(entrega + "/devolucao"), "").andExpect(status().isNoContent());
        enviar(post(entrega + "/devolucao"), devolucao("DEVOLVIDO", "2026-03-01", ",\"destino\":\"DISPONIVEL\""))
                .andExpect(jsonPath("$.entregas[0].termoDevolucaoEstado.situacao").value("A_ENVIAR"));
    }

    /** A regra de onde assinar vale pela data do termo. */
    @Test
    void ondeOTermoEAssinadoEhRegraDeTabelas() throws Exception {
        String regra = "/api/v1/regras-sistema/EQUIPAMENTO_ASSINATURA/vigencias";
        long id = criar("/aparelhos", aparelho(MODEM, imei(), linha()), "$.aparelho.id");
        long e = criar("/aparelhos/" + id + "/entregas", entrega(LocalDate.now().toString(), ""), "$.entregas[0].id");
        enviar(post(URL + "/entregas/" + e + "/termos/RECEBIMENTO/envio"), "{\"login\":\"bia\"}").andExpect(status().isCreated());
        jdbc.update("UPDATE comum.regra_vigencia SET valor = 'SEI' WHERE regra = 'EQUIPAMENTO_ASSINATURA'");
        try {
            enviar(post(URL + "/entregas/" + e + "/termos/RECEBIMENTO/cancelamento"), "{\"motivo\":\"Agora é no SEI\"}")
                    .andExpect(jsonPath("$.entregas[0].termoRecebimentoEstado.situacao").value("FALTA_SEI"))
                    .andExpect(jsonPath("$.entregas[0].termoRecebimentoEstado.podeEnviar").value(false));
            recusa(post(URL + "/entregas/" + e + "/termos/RECEBIMENTO/envio"), "{\"login\":\"bia\"}", "só no SEI");
            jdbc.update("UPDATE comum.regra_vigencia SET valor = 'GRP_E_SEI' WHERE regra = 'EQUIPAMENTO_ASSINATURA'");
            long envio = ((Number) ler(enviar(post(URL + "/entregas/" + e + "/termos/RECEBIMENTO/envio"), "{\"login\":\"bia\"}"), "$.entregas[0].envios[0].id")).longValue();
            responder(envio, "assinatura", "{\"concordo\":true}", "bia").andExpect(status().isOk());
            enviar(get(URL + "/aparelhos/" + id), "").andExpect(jsonPath("$.entregas[0].termoRecebimentoEstado.situacao").value("FALTA_SEI"));
            enviar(put(URL + "/entregas/" + e), entrega(LocalDate.now().toString(), "\"sei\":\"001\","))
                    .andExpect(jsonPath("$.entregas[0].termoRecebimentoEstado.situacao").value("ASSINADO"));
        } finally {
            jdbc.update("UPDATE comum.regra_vigencia SET valor = 'GRP' WHERE regra = 'EQUIPAMENTO_ASSINATURA'");
        }
        recusa(post(regra), "{\"valor\":\"PAPEL\",\"inicio\":\"" + LocalDate.now().plusDays(1) + "\",\"motivo\":\"x\"}", "");
    }

    @Test
    void licencasComSaldo() throws Exception {
        String licenca = """
                {"produto":"Pacote de escritório","fabricante":"Fabricante","tipo":"ASSINATURA","quantidade":%d,"inicio":"2026-01-01","fim":"%s"}""";
        LocalDate hoje = LocalDate.now();
        recusa(post(URL + "/licencas"), licenca.formatted(0, "2027-01-01"), "quantas licenças");
        recusa(post(URL + "/licencas"), licenca.formatted(3, "2025-01-01"), "fim da validade");
        long id = criar("/licencas", licenca.formatted(3, hoje.plusDays(30)), "$.licenca.id");
        String url = URL + "/licencas/" + id;
        long unidade = jdbc.queryForObject("SELECT min(id) FROM unidades.unidade_atual WHERE NOT eh_regional", Long.class);
        String para = "{\"responsavel\":\"%s\",\"unidadeId\":%s,\"dataEntrega\":\"2026-02-01\",\"quantidade\":%d,\"conta\":\"ana@exemplo\"}";
        recusa(post(url + "/distribuicoes"), para.formatted("", "null", 1), "responsável ou a Unidade");
        long ana = criar("/licencas/" + id + "/distribuicoes", para.formatted("Ana Lima", "null", 1), "$.distribuicoes[0].id");
        enviar(post(url + "/distribuicoes"), para.formatted("", unidade, 2)).andExpect(jsonPath("$.licenca.saldo").value(0));
        recusa(post(url + "/distribuicoes"), para.formatted("Rui", "null", 1), "Não há licenças suficientes");
        recusa(put(url), licenca.formatted(2, "2027-01-01"), "Já há 3 licenças distribuídas");
        recusa(put(URL + "/licencas/distribuicoes/" + ana), para.formatted("Ana Lima", "null", 2), "Não há licenças suficientes");
        enviar(get(URL + "/licencas"), "").andExpect(jsonPath("$[?(@.id == " + id + ")].validade").value(hasItem("VENCENDO")))
                .andExpect(jsonPath("$[?(@.id == " + id + ")].com[*]").value(hasItem("ana@exemplo")));

        recusa(put(URL + "/licencas/distribuicoes/" + ana + "/retirada"), "{\"data\":\"2026-01-01\"}", "anterior à entrega");
        enviar(put(URL + "/licencas/distribuicoes/" + ana + "/retirada"), "{\"data\":\"2026-03-01\",\"motivo\":\"Desligamento\"}")
                .andExpect(jsonPath("$.licenca.saldo").value(1)).andExpect(jsonPath("$.distribuicoes[1].motivoRetirada").value("Desligamento"));
        criar("/licencas/" + id + "/distribuicoes", para.formatted("Rui", "null", 1), "$.licenca.id");
        recusa(delete(URL + "/licencas/distribuicoes/" + ana + "/retirada"), "", "Não há licenças suficientes");
        enviar(delete(URL + "/licencas/distribuicoes/" + ana), "").andExpect(status().isNoContent());
        recusa(delete(url), "", "tem histórico");
    }

    @Test
    void modeloDoTermoFicaEmTabelas() throws Exception {
        // o texto da migração é o mesmo do código
        for (RegraSistema r : new RegraSistema[] {RegraSistema.EQUIPAMENTO_TERMO_RECEBIMENTO, RegraSistema.EQUIPAMENTO_TERMO_DEVOLUCAO}) {
            assertThat(jdbc.queryForObject("SELECT valor FROM comum.regra_vigencia WHERE regra = ? AND inicio = DATE '2000-01-01'", String.class, r.name()))
                    .isEqualTo(r.padrao());
        }
        String regra = "/api/v1/regras-sistema/EQUIPAMENTO_TERMO_DEVOLUCAO";
        String mudanca = "{\"valor\":\"%s\",\"inicio\":\"" + LocalDate.now() + "\",\"motivo\":\"Orientação jurídica\"}";
        recusa(post(regra + "/vigencias"), mudanca.formatted("Devolvido por {nome}"), "{nome}");
        recusa(post(regra + "/vigencias"), mudanca.formatted("Devolvido por {responsavel"), "chave sem par");
        enviar(post(regra + "/vigencias"), mudanca.formatted("TERMO\\nDevolvido por {responsavel}")).andExpect(status().isCreated());
        // erro de escrita pode ser corrigido no mesmo dia
        enviar(post(regra + "/vigencias"), mudanca.formatted("TERMO NOVO\\nDevolvido por {responsavel}\\n{cargo}")).andExpect(status().isCreated());

        long id = criar("/aparelhos", aparelho(MODEM, imei(), linha()), "$.aparelho.id");
        long e = criar("/aparelhos/" + id + "/entregas", entrega("2026-01-10", "").replace("Defensora Pública", ""), "$.entregas[0].id");
        enviar(post(URL + "/entregas/" + e + "/devolucao"), devolucao("DEVOLVIDO", LocalDate.now().toString(), ",\"destino\":\"MANUTENCAO\""))
                .andExpect(jsonPath("$.entregas[0].termoDevolucao").value("TERMO NOVO\nDevolvido por Ana Lima"))
                .andExpect(jsonPath("$.aparelho.situacao").value("MANUTENCAO"));
        // devolução de antes da mudança usa o modelo da época
        enviar(put(URL + "/entregas/" + e + "/devolucao"), devolucao("DEVOLVIDO", "2026-02-10", ""))
                .andExpect(jsonPath("$.entregas[0].termoDevolucao").value(containsString("TERMO DE DEVOLUÇÃO DE EQUIPAMENTO")));
    }

    @Test
    void quemPodeUsar() throws Exception {
        String corpo = aparelho(CELULAR, imei(), linha());
        mvc.perform(get(URL + "/aparelhos?tipo=1").with(como("CONSULTA"))).andExpect(status().isOk());
        mvc.perform(post(URL + "/aparelhos").contentType(MediaType.APPLICATION_JSON).content(corpo).with(como("CONSULTA"))).andExpect(status().isForbidden());
        mvc.perform(get(URL + "/licencas").with(como("OPERADOR"))).andExpect(status().isForbidden());
        mvc.perform(post(URL + "/aparelhos").contentType(MediaType.APPLICATION_JSON).content(corpo).with(como("GESTOR"))).andExpect(status().isCreated());
    }
}

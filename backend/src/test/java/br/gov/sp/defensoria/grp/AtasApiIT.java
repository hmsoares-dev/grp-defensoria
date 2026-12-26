package br.gov.sp.defensoria.grp;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Atas de Registro de Preço: cadastro, itens com saldo, pedidos (consumo), contratos vinculados e anexos. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class AtasApiIT {

    @Autowired
    MockMvc mvc;
    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    static RequestPostProcessor operador() {
        return jwt().jwt(j -> j.subject("operador.atas")).authorities(new SimpleGrantedAuthority("ROLE_OPERADOR"));
    }

    static RequestPostProcessor gestor() {
        return jwt().jwt(j -> j.subject("gestor.atas")).authorities(new SimpleGrantedAuthority("ROLE_GESTOR"));
    }

    static RequestPostProcessor consulta() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CONSULTA"));
    }

    private long idApoio(String tipo, String descricao) throws Exception {
        String json = mvc.perform(get("/api/v1/apoio-contratos").param("tipo", tipo).with(consulta()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@.descricao == '" + descricao + "')].id");
        return ids.getFirst();
    }

    private long idUg(String codigo) throws Exception {
        String json = mvc.perform(get("/api/v1/unidades-gestoras").with(consulta()))
                .andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@.codigo == '" + codigo + "')].id");
        return ids.getFirst();
    }

    private long criar(String url, RequestPostProcessor quem, String corpo) throws Exception {
        String json = mvc.perform(post(url).with(quem).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Integer) JsonPath.read(json, "$.id")).longValue();
    }

    private long fornecedor(String cnpj, String nome) throws Exception {
        return criar("/api/v1/fornecedores", operador(), """
                {"tipoPessoa":"JURIDICA","documento":"%s","nome":"%s"}
                """.formatted(cnpj, nome));
    }

    private String ata(long ug, int numero, String fornecedores, LocalDate inicio) throws Exception {
        long modalidade = idApoio("MODALIDADE", "Pregão Eletrônico");
        return """
                {"unidadeGestoraId":%d,"numero":%d,"ano":2026,"processoAdministrativo":"2026/0026099",
                 "tipo":"FORNECIMENTO","situacao":"EM_EXECUCAO","objeto":"Registro de preços de carimbos",
                 "formaContratacao":"LICITACAO","modalidadeId":%d,"numeroLicitacao":"90012/2026",
                 "dataInicioVigencia":"%s","prazoVigencia":12,"unidadePrazo":"MESES","fornecedorIds":[%s]}
                """.formatted(ug, numero, modalidade, inicio, fornecedores);
    }

    private String item(long fornecedor, String descricao, String quantidade, String valor) throws Exception {
        long unidade = idApoio("UNIDADE_FORNECIMENTO", "UNIDADE");
        return """
                {"fornecedorId":%d,"codigoSiafisico":"3468","descricao":"%s","especificacao":"Carimbo autoentintado",
                 "unidadeFornecimentoId":%d,"marca":"14x38","quantidade":%s,"valorUnitario":%s}
                """.formatted(fornecedor, descricao, unidade, quantidade, valor);
    }

    @Test
    void ataComItensPedidosESaldo() throws Exception {
        long ug = idUg("420101");
        long f1 = fornecedor("71.834.092/0001-53", "Planet Carimbos Ltda");
        long f2 = fornecedor("58.392.147/0001-54", "Outro Fornecedor Ltda");
        LocalDate hoje = LocalDate.now();
        LocalDate inicio = hoje.minusMonths(11).plusDays(10);

        String json = mvc.perform(post("/api/v1/atas").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(ata(ug, 28, f1 + "," + f2, inicio)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.numeroFormatado").value("0000000028/2026"))
                .andExpect(jsonPath("$.dataFinal").value(inicio.plusMonths(12).minusDays(1).toString()))
                .andExpect(jsonPath("$.alerta").value("FAIXA_2"))
                .andExpect(jsonPath("$.fornecedores", hasSize(2)))
                .andReturn().getResponse().getContentAsString();
        long ata = ((Integer) JsonPath.read(json, "$.id")).longValue();

        // as faixas da ata são regras próprias, separadas das do contrato
        RegraDeTeste.com(jdbc, "ATA_AVISO_VENCIMENTO_1", "60", () -> mvc.perform(get("/api/v1/atas/" + ata).with(consulta()))
                .andExpect(jsonPath("$.alerta").value("FAIXA_1")));

        // não repete número/ano/UG
        mvc.perform(post("/api/v1/atas").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(ata(ug, 28, String.valueOf(f1), inicio)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Já existe a ARP 28/2026 nessa Unidade Gestora."));

        long i1 = criar("/api/v1/atas/" + ata + "/itens", operador(), item(f1, "CARIMBO", "300", "23.80"));
        long i2 = criar("/api/v1/atas/" + ata + "/itens", operador(), item(f1, "CARIMBO DATADOR", "25", "23.87"));
        long i3 = criar("/api/v1/atas/" + ata + "/itens", operador(), item(f2, "REFIL", "10", "5"));

        // fornecedor do item precisa estar na ARP
        long f3 = fornecedor("92.610.438/0001-00", "Fora da Ata Ltda");
        mvc.perform(post("/api/v1/atas/" + ata + "/itens").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(item(f3, "X", "1", "1")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("O fornecedor do item precisa ser um dos fornecedores da ARP."));

        // pedido com itens de dois fornecedores: bloqueado
        mvc.perform(post("/api/v1/atas/" + ata + "/pedidos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"dataPedido":"%s","itens":[{"itemId":%d,"quantidade":1},{"itemId":%d,"quantidade":1}]}
                                """.formatted(hoje, i1, i3)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Um pedido só pode ter itens de um mesmo fornecedor."));

        // pedido além do saldo: bloqueado
        mvc.perform(post("/api/v1/atas/" + ata + "/pedidos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"dataPedido":"%s","itens":[{"itemId":%d,"quantidade":26}]}
                                """.formatted(hoje, i2)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("A quantidade pedida de “CARIMBO DATADOR” passa do saldo (25)."));

        // pedido válido baixa o saldo
        String pedido = mvc.perform(post("/api/v1/atas/" + ata + "/pedidos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"dataPedido":"%s","notaEmpenho":"2026NE02152",
                                 "itens":[{"itemId":%d,"quantidade":100},{"itemId":%d,"quantidade":5}]}
                                """.formatted(hoje, i1, i2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fornecedor.nome").value("Planet Carimbos Ltda"))
                .andExpect(jsonPath("$.valorTotal").value(2499.35))
                .andReturn().getResponse().getContentAsString();
        long pedidoId = ((Integer) JsonPath.read(pedido, "$.id")).longValue();

        mvc.perform(get("/api/v1/atas/" + ata + "/itens").with(consulta()))
                .andExpect(jsonPath("$[0].saldo").value(200))
                .andExpect(jsonPath("$[0].valorTotal").value(7140.00))
                .andExpect(jsonPath("$[1].saldo").value(20));

        // fora da vigência: bloqueado
        mvc.perform(post("/api/v1/atas/" + ata + "/pedidos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"dataPedido":"%s","itens":[{"itemId":%d,"quantidade":1}]}
                                """.formatted(inicio.minusDays(1), i1)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("A data do pedido precisa estar dentro da vigência da ARP."));

        // item com pedido: não exclui e não reduz abaixo do pedido
        mvc.perform(delete("/api/v1/itens-ata/" + i1).with(gestor()))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(put("/api/v1/itens-ata/" + i1).with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(item(f1, "CARIMBO", "50", "23.80")))
                .andExpect(status().isUnprocessableContent());

        // pesquisa: totais e filtros
        mvc.perform(get("/api/v1/atas").param("fornecedor", "planet").with(consulta()))
                .andExpect(jsonPath("$[?(@.id == " + ata + ")].quantidadeItens").value(contains(3)))
                .andExpect(jsonPath("$[?(@.id == " + ata + ")].valorRegistrado").value(contains(7786.75)))
                .andExpect(jsonPath("$[?(@.id == " + ata + ")].valorPedido").value(contains(2499.35)));

        // excluir pedido: só Gestor/Administrador; devolve o saldo
        mvc.perform(delete("/api/v1/pedidos-ata/" + pedidoId).with(operador())).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/pedidos-ata/" + pedidoId).with(gestor())).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/atas/" + ata + "/itens").with(consulta()))
                .andExpect(jsonPath("$[0].saldo").value(300));

        // encerrada não recebe pedido
        mvc.perform(put("/api/v1/atas/" + ata).with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(ata(ug, 28, f1 + "," + f2, inicio).replace("EM_EXECUCAO", "ENCERRADA")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alerta").doesNotExist());
        mvc.perform(post("/api/v1/atas/" + ata + "/pedidos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"dataPedido":"%s","itens":[{"itemId":%d,"quantidade":1}]}
                                """.formatted(hoje, i1)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("A ARP está encerrada e não recebe pedidos."));

        // não tira fornecedor que tem itens
        mvc.perform(put("/api/v1/atas/" + ata).with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(ata(ug, 28, String.valueOf(f1), inicio)))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void contratosVinculadosEAnexos() throws Exception {
        long ug = idUg("420101");
        long f = fornecedor("37.481.526/0001-40", "Fornecedor ARP e Contrato Ltda");
        long modalidade = idApoio("MODALIDADE", "Pregão Eletrônico");
        long ata = criar("/api/v1/atas", operador(), ata(ug, 41, String.valueOf(f), LocalDate.now()));
        long contrato = criar("/api/v1/contratos", operador(), """
                {"unidadeGestoraId":%d,"numero":4101,"ano":2026,"processoAdministrativo":"2026/0026099",
                 "situacao":"EM_EXECUCAO","objeto":"Contrato da ARP","formaContratacao":"LICITACAO",
                 "modalidadeId":%d,"valorOriginal":1000,"dataInicioVigencia":"%s","prazoVigencia":12,
                 "unidadePrazo":"MESES","fornecedorIds":[%d]}
                """.formatted(ug, modalidade, LocalDate.now(), f));

        mvc.perform(post("/api/v1/atas/" + ata + "/contratos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contratoId\":" + contrato + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].numeroFormatado").value("0000004101/2026"));

        // o mesmo contrato não vai para outra ARP
        long outra = criar("/api/v1/atas", operador(), ata(ug, 42, String.valueOf(f), LocalDate.now()));
        mvc.perform(post("/api/v1/atas/" + outra + "/contratos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contratoId\":" + contrato + "}"))
                .andExpect(status().isUnprocessableContent());

        // ARP sem itens/contratos/anexos pode ser excluída pelo Gestor
        mvc.perform(delete("/api/v1/atas/" + outra).with(operador())).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/atas/" + outra).with(gestor())).andExpect(status().isNoContent());
        // com contrato vinculado, não
        mvc.perform(delete("/api/v1/atas/" + ata).with(gestor())).andExpect(status().isUnprocessableContent());

        // desvincular é exclusão: o Operador (inclui e altera) não pode; o Gestor (acesso completo) pode
        mvc.perform(delete("/api/v1/atas/" + ata + "/contratos/" + contrato).with(operador())).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/atas/" + ata + "/contratos/" + contrato).with(gestor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        long tipo = idApoio("TIPO_ANEXO", "Ata de Registro de Preço assinada");
        mvc.perform(multipart("/api/v1/atas/" + ata + "/anexos")
                        .file(new MockMultipartFile("arquivo", "ata.pdf", "application/pdf", "%PDF-1.4 ata".getBytes()))
                        .param("titulo", "ARP assinada").param("tipoAnexoId", String.valueOf(tipo)).with(operador()))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/v1/atas/" + ata + "/anexos").with(consulta()))
                .andExpect(jsonPath("$[0].titulo").value("ARP assinada"))
                .andExpect(jsonPath("$[0].tamanho").value(12));
        // os anexos da ARP não aparecem no contrato
        mvc.perform(get("/api/v1/contratos/" + contrato + "/anexos").with(consulta()))
                .andExpect(jsonPath("$", hasSize(0)));
    }
}

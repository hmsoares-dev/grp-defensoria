package br.gov.sp.defensoria.grp.comum.consulta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.consulta.ClienteConsulta.Resposta;
import br.gov.sp.defensoria.grp.comum.consulta.ClienteConsulta.Site;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ConsultasServiceTest {

    private static final String CNPJ = "90550101000129";

    private final Map<Site, Resposta> respostas = new EnumMap<>(Site.class);
    private final List<String> pedidos = new ArrayList<>();
    private final RegrasDoSistema regras = mock(RegrasDoSistema.class);
    private final ConsultasService servico = new ConsultasService((site, caminho) -> {
        pedidos.add(site + caminho);
        if (!respostas.containsKey(site)) {
            throw new IOException("fora do ar");
        }
        return respostas.get(site);
    }, regras, JsonMapper.builder().build());

    @BeforeEach
    void ligadas() {
        when(regras.valor(any(), any())).thenReturn(RegraSistema.PERMITE);
    }

    @Test
    void trazOsDadosDaEmpresaEAvisaQuandoEstaBaixada() {
        respostas.put(Site.BRASIL_API, new Resposta(200, """
                {"razao_social":"LIMPEZA  LTDA","nome_fantasia":"","descricao_situacao_cadastral":"BAIXADA",
                 "data_situacao_cadastral":"2024-05-10","cep":"1310100","descricao_tipo_de_logradouro":"AVENIDA","logradouro":"PAULISTA",
                 "numero":"1000","complemento":null,"bairro":"BELA VISTA","municipio":"SAO PAULO","uf":"SP",
                 "email":"CONTATO@LIMPEZA.EXAMPLE","ddd_telefone_1":"1130000000"}"""));
        var e = servico.cnpj("90.550.101/0001-29");
        assertThat(pedidos).containsExactly("BRASIL_API/cnpj/v1/" + CNPJ);
        assertThat(e.razaoSocial()).isEqualTo("LIMPEZA LTDA");
        assertThat(e.nomeFantasia()).isNull();
        assertThat(e.situacao()).isEqualTo("BAIXADA");
        assertThat(e.situacaoDesde()).isEqualTo("2024-05-10");
        assertThat(e.ativa()).isFalse();
        assertThat(e.email()).isEqualTo("contato@limpeza.example");
        assertThat(e.endereco()).isEqualTo(new ConsultasService.Endereco("01310100", "AVENIDA PAULISTA", "1000", null, "BELA VISTA",
                "SAO PAULO", "SP"));
    }

    @Test
    void cnpjInvalidoNemSaiDoGrp() {
        assertThatExceptionOfType(RegraNegocioException.class).isThrownBy(() -> servico.cnpj("90550101000128"));
        assertThat(pedidos).isEmpty();
    }

    @Test
    void siteForaDoArOuCnpjInexistente() {
        assertThatExceptionOfType(RegraNegocioException.class).isThrownBy(() -> servico.cnpj(CNPJ)).withMessageContaining("à mão");
        respostas.put(Site.BRASIL_API, new Resposta(404, "{\"message\":\"não encontrado\"}"));
        assertThatExceptionOfType(RecursoNaoEncontradoException.class).isThrownBy(() -> servico.cnpj(CNPJ));
        respostas.put(Site.BRASIL_API, new Resposta(200, "<html>"));
        assertThatExceptionOfType(RegraNegocioException.class).isThrownBy(() -> servico.cnpj(CNPJ)).withMessageContaining("à mão");
    }

    @Test
    void cepUsaOSegundoSiteQuandoOPrimeiroFalha() {
        respostas.put(Site.BRASIL_API, new Resposta(200,
                "{\"cep\":\"01310100\",\"state\":\"SP\",\"city\":\"São Paulo\",\"neighborhood\":\"Bela Vista\",\"street\":\"Avenida Paulista\"}"));
        assertThat(servico.endereco("01310-100").logradouro()).isEqualTo("Avenida Paulista");
        assertThat(pedidos).containsExactly("VIA_CEP/01310100/json/", "BRASIL_API/cep/v2/01310100");

        respostas.put(Site.VIA_CEP, new Resposta(200,
                "{\"cep\":\"01310-100\",\"logradouro\":\"\",\"bairro\":\"\",\"localidade\":\"Pequena\",\"uf\":\"SP\"}"));
        var e = servico.endereco("01310100");
        assertThat(e.logradouro()).isNull();
        assertThat(e.municipio()).isEqualTo("Pequena");
    }

    @Test
    void cepInexistente() {
        respostas.put(Site.VIA_CEP, new Resposta(200, "{\"erro\":\"true\"}"));
        respostas.put(Site.BRASIL_API, new Resposta(404, "{}"));
        assertThatExceptionOfType(RecursoNaoEncontradoException.class).isThrownBy(() -> servico.endereco("00000001"));
        assertThatExceptionOfType(RegraNegocioException.class).isThrownBy(() -> servico.endereco("123"));
    }

    @Test
    void desligadoEmTabelasNaoConsultaNada() {
        when(regras.valor(eq(RegraSistema.CONSULTA_CNPJ), any())).thenReturn(RegraSistema.NAO_PERMITE);
        assertThatExceptionOfType(RegraNegocioException.class).isThrownBy(() -> servico.cnpj(CNPJ)).withMessageContaining("desligado");
        assertThat(pedidos).isEmpty();
    }
}

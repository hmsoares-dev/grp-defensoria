package br.gov.sp.defensoria.grp.comum.nota;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class LeitorNotaFiscalTest {

    private static final String NFE = """
            <infNFe Id="NFe35261190550101000129550010000004561000004567" versao="4.00">
              <ide><mod>55</mod><serie>1</serie><nNF>456</nNF><dhEmi>2026-11-30T23:30:00-03:00</dhEmi></ide>
              <emit><CNPJ>90550101000129</CNPJ><xNome>Papelaria  Boa Ltda</xNome></emit>
              <dest><CNPJ>08036157000189</CNPJ><xNome>DEFENSORIA</xNome></dest>
              <det nItem="1"><prod><vProd>1200.00</vProd></prod></det>
              <total><ICMSTot><vProd>1200.00</vProd><vNF>1234.50</vNF></ICMSTot></total>
            </infNFe>""";

    private static NotaFiscal ler(String xml) {
        return LeitorNotaFiscal.ler(xml.getBytes(StandardCharsets.UTF_8));
    }

    private static void recusa(String xml, String mensagem) {
        assertThatExceptionOfType(RegraNegocioException.class).isThrownBy(() -> ler(xml)).withMessageContaining(mensagem);
    }

    @Test
    void recusaNotasDeModelosDiferentesNoMesmoArquivo() {
        recusa("<lote>" + NFE + "<InfNfse><Numero>99</Numero></InfNfse></lote>", "mais de uma nota fiscal");
    }

    @Test
    void recusaChaveSolta() {
        recusa("<ChaveNFe><NumeroNFe>1</NumeroNFe></ChaveNFe>", "não é o XML de uma nota fiscal que o GRP conhece");
    }

    @Test
    void notaDeProduto() {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><nfeProc xmlns=\"http://www.portalfiscal.inf.br/nfe\"><NFe>"
                + NFE + "</NFe><protNFe/></nfeProc>";
        assertThat(ler(xml)).isEqualTo(new NotaFiscal("NF-e", "456", LocalDate.of(2026, 11, 30), new BigDecimal("1234.50"),
                "90550101000129", "Papelaria Boa Ltda", "08036157000189", "DEFENSORIA",
                "35261190550101000129550010000004561000004567", false));
    }

    @Test
    void notaDeServicoNacional() {
        NotaFiscal n = ler("""
                <NFSe xmlns="http://www.sped.fazenda.gov.br/nfse"><infNFSe Id="NFS123">
                  <nNFSe>77</nNFSe><emit><CNPJ>12ABC34501DE35</CNPJ><xNome>Limpeza</xNome></emit>
                  <valores><vLiq>900.00</vLiq></valores>
                  <DPS><infDPS><dhEmi>2026-12-01T08:00:00-03:00</dhEmi><toma><CPF>52998224725</CPF><xNome>Ana</xNome></toma>
                    <valores><vServPrest><vServ>1000</vServ></vServPrest></valores></infDPS></DPS>
                </infNFSe></NFSe>""");
        assertThat(n.numero()).isEqualTo("77");
        assertThat(n.emissao()).isEqualTo("2026-12-01");
        assertThat(n.valor()).isEqualByComparingTo("1000");
        assertThat(n.emitenteDocumento()).isEqualTo("12ABC34501DE35");
        assertThat(n.tomadorDocumento()).isEqualTo("52998224725");
        assertThat(n.chave()).isEqualTo("123");
    }

    @Test
    void notaDeServicoDaCidadeDeSaoPaulo() {
        NotaFiscal n = ler("""
                <RetornoConsulta xmlns="http://www.prefeitura.sp.gov.br/nfe"><Cabecalho xmlns="" Versao="1"/><NFe xmlns="">
                  <ChaveNFe><InscricaoPrestador>1</InscricaoPrestador><NumeroNFe>88</NumeroNFe><CodigoVerificacao>ABCD1234</CodigoVerificacao></ChaveNFe>
                  <DataEmissaoNFe>2026-11-15T10:00:00</DataEmissaoNFe><CPFCNPJPrestador><CNPJ>90550101000129</CNPJ></CPFCNPJPrestador>
                  <RazaoSocialPrestador>Limpeza</RazaoSocialPrestador><StatusNFe>C</StatusNFe><ValorServicos>500.5</ValorServicos>
                </NFe></RetornoConsulta>""");
        assertThat(n.numero()).isEqualTo("88");
        assertThat(n.valor()).isEqualByComparingTo("500.50");
        assertThat(n.emitenteDocumento()).isEqualTo("90550101000129");
        assertThat(n.tomadorDocumento()).isNull();
        assertThat(n.cancelada()).isTrue();
    }

    @Test
    void notaDeServicoNoPadraoDasPrefeituras() {
        NotaFiscal n = ler("""
                <CompNfse xmlns="http://www.abrasf.org.br/nfse.xsd"><Nfse><InfNfse><Numero>202600000000099</Numero>
                  <CodigoVerificacao>X</CodigoVerificacao><DataEmissao>2026-11-20T09:00:00</DataEmissao>
                  <Servico><Valores><ValorServicos>300.00</ValorServicos></Valores></Servico>
                  <PrestadorServico><IdentificacaoPrestador><CpfCnpj><Cnpj>90550101000129</Cnpj></CpfCnpj></IdentificacaoPrestador>
                    <RazaoSocial>Limpeza</RazaoSocial></PrestadorServico>
                  <TomadorServico><IdentificacaoTomador><CpfCnpj><Cnpj>08036157000189</Cnpj></CpfCnpj></IdentificacaoTomador></TomadorServico>
                </InfNfse></Nfse></CompNfse>""");
        assertThat(n.numero()).isEqualTo("202600000000099");
        assertThat(n.emissao()).isEqualTo("2026-11-20");
        assertThat(n.valor()).isEqualByComparingTo("300");
        assertThat(n.emitenteNome()).isEqualTo("Limpeza");
        assertThat(n.tomadorDocumento()).isEqualTo("08036157000189");
        assertThat(n.cancelada()).isFalse();
    }

    @Test
    void recusaOQueNaoEhUmaNota() {
        recusa("", "vazio");
        recusa("não é xml", "Não foi possível ler");
        recusa("<procEventoNFe><evento/></procEventoNFe>", "não é o XML de uma nota fiscal");
        recusa("<lote>" + NFE + NFE + "</lote>", "mais de uma nota");
        recusa("<NFe><infNFe/></NFe>", "incompleto");
    }

    @Test
    void naoLeArquivosDoServidorNemExpandeEntidades() {
        recusa("<!DOCTYPE a [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><NFe><infNFe><ide><nNF>&x;</nNF></ide></infNFe></NFe>",
                "Não foi possível ler");
    }

    @Test
    void valorAbsurdoNaoEhLido() {
        NotaFiscal n = ler("<NFe>" + NFE.replace("1234.50", "1e999999999") + "</NFe>");
        assertThat(n.valor()).isNull();
        assertThat(n.numero()).isEqualTo("456");
    }
}

package br.gov.sp.defensoria.grp.comum.nota;

import br.gov.sp.defensoria.grp.comum.Documento;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Lê o XML da nota fiscal: NF-e (produtos), NFS-e do padrão nacional, NFS-e da cidade de São Paulo e NFS-e no padrão
 * ABRASF, usado por boa parte das outras prefeituras. Só lê o que está escrito: não confere a assinatura digital nem se
 * a nota continua válida na Fazenda ou na prefeitura.
 */
public final class LeitorNotaFiscal {

    private static final int TAMANHO_MAXIMO = 5 * 1024 * 1024;

    /** O elemento que marca a nota em cada modelo: NF-e, NFS-e nacional, NFS-e de São Paulo e ABRASF. */
    private static final List<String> MODELOS = List.of("infNFe", "infNFSe", "ChaveNFe", "InfNfse");

    private LeitorNotaFiscal() {
    }

    public static NotaFiscal ler(byte[] conteudo) {
        Document xml = abrir(conteudo);
        Element e = unica(xml);
        switch (e == null ? "" : e.getLocalName()) {
            case "infNFe" -> {
                return nfe(e);
            }
            case "infNFSe" -> {
                return nacional(e);
            }
            case "ChaveNFe" -> {
                if (e.getParentNode() instanceof Element nota) {
                    return saoPaulo(nota);
                }
            }
            case "InfNfse" -> {
                return abrasf(e, xml.getElementsByTagNameNS("*", "NfseCancelamento").getLength() > 0);
            }
            default -> {
            }
        }
        throw new RegraNegocioException("O arquivo não é o XML de uma nota fiscal que o GRP conhece (NF-e ou NFS-e). "
                + "Digite os dados da nota.");
    }

    private static NotaFiscal nfe(Element n) {
        String emissao = texto(n, "ide/dhEmi");
        return nota("NF-e", texto(n, "ide/nNF"), emissao == null ? texto(n, "ide/dEmi") : emissao, texto(n, "total/ICMSTot/vNF"),
                documento(n, "emit"), texto(n, "emit/xNome"), documento(n, "dest"), texto(n, "dest/xNome"),
                n.getAttribute("Id").replaceFirst("^NFe", ""), false);
    }

    private static NotaFiscal nacional(Element n) {
        Element dps = elemento(n, "DPS/infDPS");
        return nota("NFS-e nacional", texto(n, "nNFSe"), texto(dps, "dhEmi"), texto(dps, "valores/vServPrest/vServ"),
                documento(n, "emit"), texto(n, "emit/xNome"), documento(dps, "toma"), texto(dps, "toma/xNome"),
                n.getAttribute("Id").replaceFirst("^NFS", ""), false);
    }

    private static NotaFiscal saoPaulo(Element n) {
        return nota("NFS-e São Paulo", texto(n, "ChaveNFe/NumeroNFe"), texto(n, "DataEmissaoNFe"), texto(n, "ValorServicos"),
                documento(n, "CPFCNPJPrestador"), texto(n, "RazaoSocialPrestador"), documento(n, "CPFCNPJTomador"),
                texto(n, "RazaoSocialTomador"), texto(n, "ChaveNFe/CodigoVerificacao"), "C".equals(texto(n, "StatusNFe")));
    }

    /** As versões do padrão mudam o lugar do valor, do prestador e do tomador. */
    private static NotaFiscal abrasf(Element n, boolean cancelada) {
        Element prestador = primeiro(n, "PrestadorServico", "Prestador");
        Element tomador = primeiro(n, "TomadorServico", "Tomador");
        Element valor = primeiro(n, "ValorServicos");
        return nota("NFS-e", texto(n, "Numero"), texto(n, "DataEmissao"), valor == null ? null : limpo(valor),
                documentoEm(prestador), textoEm(prestador, "RazaoSocial"), documentoEm(tomador), textoEm(tomador, "RazaoSocial"),
                texto(n, "CodigoVerificacao"), cancelada);
    }

    private static NotaFiscal nota(String modelo, String numero, String emissao, String valor, String emitente,
                                      String nomeEmitente, String tomador, String nomeTomador, String chave, boolean cancelada) {
        NotaFiscal nota = new NotaFiscal(modelo, numero, data(emissao), numero(valor), emitente, nomeEmitente, tomador,
                nomeTomador, chave == null || chave.isBlank() ? null : chave, cancelada);
        if (nota.numero() == null && nota.valor() == null && nota.emitenteDocumento() == null) {
            throw new RegraNegocioException("O XML da nota está incompleto: não traz número, valor nem CNPJ de quem emitiu.");
        }
        return nota;
    }

    /** Sem DTD nem entidades externas: um XML preparado para isso leria arquivos do servidor ou esgotaria a memória. */
    private static Document abrir(byte[] conteudo) {
        if (conteudo == null || conteudo.length == 0) {
            throw new RegraNegocioException("O arquivo XML está vazio.");
        }
        if (conteudo.length > TAMANHO_MAXIMO) {
            throw new RegraNegocioException("O arquivo é grande demais para ser o XML de uma nota fiscal.");
        }
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            f.setXIncludeAware(false);
            f.setExpandEntityReferences(false);
            f.setNamespaceAware(true);
            DocumentBuilder leitor = f.newDocumentBuilder();
            leitor.setErrorHandler(new DefaultHandler());
            return leitor.parse(new ByteArrayInputStream(conteudo));
        } catch (SAXException | IOException e) {
            throw new RegraNegocioException("Não foi possível ler o arquivo. Envie o XML da nota como foi baixado do site que a emitiu.");
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A nota do arquivo, de qualquer modelo; nulo se não houver. */
    private static Element unica(Document xml) {
        Element achada = null;
        for (String modelo : MODELOS) {
            NodeList notas = xml.getElementsByTagNameNS("*", modelo);
            if (notas.getLength() > 1 || notas.getLength() == 1 && achada != null) {
                throw new RegraNegocioException("O arquivo tem mais de uma nota fiscal. Envie o XML de uma nota só.");
            }
            achada = notas.getLength() == 1 ? (Element) notas.item(0) : achada;
        }
        return achada;
    }

    /** O elemento no caminho informado, filho a filho; nulo se faltar algum. */
    private static Element elemento(Element de, String caminho) {
        Element atual = de;
        for (String nome : caminho.split("/")) {
            Element achado = null;
            for (Node n = atual == null ? null : atual.getFirstChild(); n != null && achado == null; n = n.getNextSibling()) {
                if (n instanceof Element e && nome.equals(e.getLocalName())) {
                    achado = e;
                }
            }
            atual = achado;
        }
        return atual;
    }

    private static Element primeiro(Element de, String... nomes) {
        for (String nome : nomes) {
            if (de != null && de.getElementsByTagNameNS("*", nome).item(0) instanceof Element e) {
                return e;
            }
        }
        return null;
    }

    private static String texto(Element de, String caminho) {
        Element e = elemento(de, caminho);
        return e == null ? null : limpo(e);
    }

    private static String textoEm(Element de, String nome) {
        Element e = primeiro(de, nome);
        return e == null ? null : limpo(e);
    }

    private static String limpo(Element e) {
        String s = e.getTextContent().replaceAll("\\s+", " ").strip();
        return s.isEmpty() ? null : s;
    }

    private static String documento(Element de, String caminho) {
        Element e = elemento(de, caminho);
        String cnpj = texto(e, "CNPJ");
        return so(cnpj == null ? texto(e, "CPF") : cnpj);
    }

    private static String documentoEm(Element de) {
        String cnpj = textoEm(de, "Cnpj");
        return so(cnpj == null ? textoEm(de, "Cpf") : cnpj);
    }

    private static String so(String documento) {
        String d = Documento.somenteAlfanumericos(documento);
        return d.isEmpty() ? null : d;
    }

    private static LocalDate data(String s) {
        try {
            return s == null || s.length() < 10 ? null : LocalDate.parse(s.substring(0, 10));
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static BigDecimal numero(String s) {
        // o limite de tamanho evita um expoente enorme, que ocuparia a memória ao ser escrito por extenso
        return s == null || !s.matches("\\d{1,13}([.,]\\d{1,10})?") ? null : new BigDecimal(s.replace(',', '.')).setScale(2, java.math.RoundingMode.HALF_UP);
    }
}

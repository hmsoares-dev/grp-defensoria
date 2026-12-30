package br.gov.sp.defensoria.grp.comum.consulta;

import br.gov.sp.defensoria.grp.comum.Documento;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.consulta.ClienteConsulta.Resposta;
import br.gov.sp.defensoria.grp.comum.consulta.ClienteConsulta.Site;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Dados públicos de uma empresa (cadastro do CNPJ na Receita Federal) e de um CEP, para preencher formulários. Só o
 * número consultado sai do GRP, e nada do que volta é gravado aqui.
 */
@Service
@Transactional(propagation = Propagation.NEVER)
public class ConsultasService {

    private static final Logger log = LoggerFactory.getLogger(ConsultasService.class);

    /** Campo que o site não informou vem nulo. */
    public record Endereco(String cep, String logradouro, String numero, String complemento, String bairro, String municipio,
                           String uf) {
    }

    /**
     * @param situacao situação no cadastro da Receita, como ATIVA ou BAIXADA
     * @param ativa falso quando a empresa está baixada, inapta, suspensa ou nula
     */
    public record Empresa(String cnpj, String razaoSocial, String nomeFantasia, String situacao, LocalDate situacaoDesde,
                          boolean ativa, String email, String telefone, Endereco endereco) {
    }

    private final ClienteConsulta cliente;
    private final RegrasDoSistema regras;
    private final JsonMapper json;

    ConsultasService(ClienteConsulta cliente, RegrasDoSistema regras, JsonMapper json) {
        this.cliente = cliente;
        this.regras = regras;
        this.json = json;
    }

    public Empresa cnpj(String informado) {
        String cnpj = Documento.somenteAlfanumericos(informado);
        if (!Documento.cnpjValido(cnpj)) {
            throw new RegraNegocioException("CNPJ inválido.");
        }
        exigirLigada(RegraSistema.CONSULTA_CNPJ);
        Optional<JsonNode> achado;
        try {
            achado = consultar(Site.BRASIL_API, "/cnpj/v1/" + cnpj);
        } catch (IOException e) {
            log.warn("Consulta de CNPJ falhou: {}", e.toString());
            throw new RegraNegocioException("Não foi possível consultar o CNPJ agora. Preencha os dados à mão.");
        }
        JsonNode n = achado.orElseThrow(() -> new RecursoNaoEncontradoException("CNPJ não encontrado no cadastro da Receita Federal. Confira o número."));
        String situacao = texto(n, "descricao_situacao_cadastral");
        return new Empresa(cnpj, texto(n, "razao_social"), texto(n, "nome_fantasia"), situacao,
                data(texto(n, "data_situacao_cadastral")), situacao == null || "ATIVA".equalsIgnoreCase(situacao),
                minusculas(texto(n, "email")), texto(n, "ddd_telefone_1"),
                new Endereco(cep(texto(n, "cep")), juntar(texto(n, "descricao_tipo_de_logradouro"), texto(n, "logradouro")),
                        texto(n, "numero"), texto(n, "complemento"), texto(n, "bairro"), texto(n, "municipio"), texto(n, "uf")));
    }

    /** Pergunta ao ViaCEP e, se ele não responder ou não tiver o CEP, à BrasilAPI. */
    public Endereco endereco(String informado) {
        String cep = Documento.somenteDigitos(informado);
        if (!cep.matches("\\d{8}")) {
            throw new RegraNegocioException("O CEP tem 8 números.");
        }
        exigirLigada(RegraSistema.CONSULTA_CEP);
        boolean respondeu = false;
        for (Site site : new Site[] {Site.VIA_CEP, Site.BRASIL_API}) {
            try {
                boolean viaCep = site == Site.VIA_CEP;
                Optional<JsonNode> achado = consultar(site, viaCep ? "/" + cep + "/json/" : "/cep/v2/" + cep);
                respondeu = true;
                if (achado.isPresent()) {
                    JsonNode n = achado.get();
                    return viaCep
                            ? new Endereco(cep, texto(n, "logradouro"), null, null, texto(n, "bairro"), texto(n, "localidade"), texto(n, "uf"))
                            : new Endereco(cep, texto(n, "street"), null, null, texto(n, "neighborhood"), texto(n, "city"), texto(n, "state"));
                }
            } catch (IOException e) {
                log.warn("Consulta de CEP falhou em {}: {}", site, e.toString());
            }
        }
        if (respondeu) {
            throw new RecursoNaoEncontradoException("CEP não encontrado. Confira o número ou preencha o endereço à mão.");
        }
        throw new RegraNegocioException("Não foi possível consultar o CEP agora. Preencha o endereço à mão.");
    }

    private void exigirLigada(RegraSistema regra) {
        if (!RegraSistema.PERMITE.equals(regras.valor(regra, LocalDate.now()))) {
            throw new RegraNegocioException("O preenchimento automático está desligado em Tabelas, Regras do sistema.");
        }
    }

    /** Vazio se o site respondeu que o número não existe. */
    private Optional<JsonNode> consultar(Site site, String caminho) throws IOException {
        Resposta r = cliente.consultar(site, caminho);
        if (r.status() == 404) {
            return Optional.empty();
        }
        if (r.status() != 200) {
            throw new IOException(site + " respondeu HTTP " + r.status());
        }
        try {
            JsonNode n = json.readTree(r.corpo());
            if (!n.isObject()) {
                throw new IOException(site + " respondeu fora do formato esperado");
            }
            return n.path("erro").asBoolean(false) ? Optional.empty() : Optional.of(n);
        } catch (JacksonException e) {
            throw new IOException(site + " respondeu fora do formato esperado", e);
        }
    }

    private static String texto(JsonNode n, String campo) {
        String s = n.path(campo).asString("").replaceAll("\\s+", " ").strip();
        return s.isEmpty() ? null : s;
    }

    private static String juntar(String... partes) {
        String s = Stream.of(partes).filter(p -> p != null).collect(Collectors.joining(" "));
        return s.isEmpty() ? null : s;
    }

    private static String minusculas(String s) {
        return s == null ? null : s.toLowerCase(Locale.ROOT);
    }

    /** O CEP às vezes vem como número, sem os zeros do começo (os de São Paulo começam com 0). */
    private static String cep(String s) {
        String d = Documento.somenteDigitos(s);
        return d.isEmpty() || d.length() > 8 ? null : "0".repeat(8 - d.length()) + d;
    }

    private static LocalDate data(String s) {
        try {
            return s == null ? null : LocalDate.parse(s);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}

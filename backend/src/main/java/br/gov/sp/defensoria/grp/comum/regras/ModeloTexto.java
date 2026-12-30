package br.gov.sp.defensoria.grp.comum.regras;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Textos de documentos que o Administrador escreve em Tabelas. Os {marcadores} são trocados pelos dados do registro. O
 * texto pronto é guardado no registro: mudar o modelo não altera documento já feito.
 */
public enum ModeloTexto {

    TERMO_RECEBIMENTO(marcadores(false), """
            TERMO DE RECEBIMENTO DE EQUIPAMENTO

            Eu, {responsavel}, matrícula {matricula}, cargo {cargo}, Unidade {unidade}, declaro que recebi da Defensoria Pública do Estado de São Paulo, em {data_entrega}, o equipamento descrito abaixo, para uso em serviço.

            Equipamento: {equipamento}
            Modelo: {modelo}
            IMEI: {imei}
            Número da linha: {linha}
            Operadora: {operadora}
            Patrimônio: {patrimonio}
            Acessórios: {acessorios}
            Estado do equipamento: {estado}
            Observação: {observacao}

            Comprometo-me a:
            1. usar o equipamento e a linha no interesse do serviço;
            2. cuidar da conservação do equipamento e dos acessórios e não os ceder a outra pessoa;
            3. comunicar imediatamente defeito, perda, furto ou roubo, com o boletim de ocorrência quando for o caso;
            4. devolver o equipamento e os acessórios quando solicitado e também em caso de afastamento, mudança de Unidade ou desligamento.

            {responsavel}
            {cargo}"""),

    TERMO_DEVOLUCAO(marcadores(true), """
            TERMO DE DEVOLUÇÃO DE EQUIPAMENTO

            Declaro que recebi de {responsavel}, matrícula {matricula}, cargo {cargo}, Unidade {unidade}, em {data_devolucao}, a devolução do equipamento descrito abaixo, que estava com essa pessoa desde {data_entrega}.

            Equipamento: {equipamento}
            Modelo: {modelo}
            IMEI: {imei}
            Número da linha: {linha}
            Operadora: {operadora}
            Patrimônio: {patrimonio}
            Acessórios entregues: {acessorios}
            Acessórios devolvidos: {acessorios_devolvidos}
            Estado na devolução: {estado_devolucao}
            Observação: {observacao_devolucao}

            Recebido por: {recebedor}
            Devolvido por: {responsavel}""");

    /** O que aparece no lugar do marcador sem informação. */
    static final String VAZIO = "não consta";

    private static final Pattern MARCADOR = Pattern.compile("\\{([^{}\\n]*)}");

    private final Map<String, String> marcadores;
    private final String padrao;

    ModeloTexto(Map<String, String> marcadores, String padrao) {
        this.marcadores = marcadores;
        this.padrao = padrao;
    }

    private static Map<String, String> marcadores(boolean devolucao) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("responsavel", "Quem recebeu o aparelho");
        m.put("matricula", "Matrícula");
        m.put("cargo", "Cargo");
        m.put("unidade", "Unidade da Defensoria");
        m.put("data_entrega", "Data da entrega");
        m.put("equipamento", "Telefone celular ou modem");
        m.put("modelo", "Modelo");
        m.put("imei", "IMEI (os dois, se houver)");
        m.put("linha", "Número da linha");
        m.put("operadora", "Operadora");
        m.put("patrimonio", "Número de patrimônio");
        m.put("contrato", "Contrato do aparelho ou da linha");
        m.put("acessorios", "Acessórios entregues");
        m.put("estado", "Estado do aparelho na entrega");
        m.put("observacao", "Observação da entrega");
        if (devolucao) {
            m.put("data_devolucao", "Data da devolução");
            m.put("recebedor", "Quem recebeu de volta");
            m.put("acessorios_devolvidos", "Acessórios devolvidos");
            m.put("estado_devolucao", "Estado do aparelho na devolução");
            m.put("observacao_devolucao", "Observação da devolução");
        }
        return m;
    }

    /** Nome e explicação de cada marcador aceito. */
    public Map<String, String> marcadores() {
        return marcadores;
    }

    public String padrao() {
        return padrao;
    }

    /** Marcadores que não existem, ou uma chave solta, em ordem de aparição. */
    Set<String> desconhecidos(String texto) {
        Set<String> d = new LinkedHashSet<>();
        Matcher m = MARCADOR.matcher(texto);
        while (m.find()) {
            if (!marcadores.containsKey(m.group(1))) {
                d.add(m.group());
            }
        }
        String resto = MARCADOR.matcher(texto).replaceAll("");
        if (resto.contains("{") || resto.contains("}")) {
            d.add("chave sem par");
        }
        return d;
    }

    /** Troca os marcadores. A linha que só tem marcadores, todos sem informação, sai do texto. */
    public String preencher(String modelo, Map<String, String> dados) {
        List<String> linhas = new ArrayList<>();
        for (String linha : modelo.split("\n", -1)) {
            boolean soMarcadores = !linha.isBlank() && MARCADOR.matcher(linha).replaceAll("").isBlank();
            if (soMarcadores && MARCADOR.matcher(linha).results().allMatch(r -> vazio(dados.get(r.group(1))))) {
                continue;
            }
            linhas.add(MARCADOR.matcher(linha).replaceAll(r -> {
                String v = dados.get(r.group(1));
                return Matcher.quoteReplacement(vazio(v) ? VAZIO : v);
            }));
        }
        return String.join("\n", linhas);
    }

    private static boolean vazio(String v) {
        return v == null || v.isBlank();
    }
}

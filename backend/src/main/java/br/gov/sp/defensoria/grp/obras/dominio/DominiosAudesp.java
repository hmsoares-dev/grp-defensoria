package br.gov.sp.defensoria.grp.obras.dominio;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Listas de valores (domínios) do Audesp usadas nas obras, com os códigos oficiais.
 * Fonte: planilha "Novo Modelo da Fase IV", versão 2026_v05 (TCE-SP, 26/11/2026).
 * Quando o TCE-SP publicar nova versão, atualizar aqui.
 */
public final class DominiosAudesp {

    public record Item(int codigo, String descricao) {
    }

    private DominiosAudesp() {
    }

    private static Map<Integer, String> mapa(Object... pares) {
        Map<Integer, String> m = new LinkedHashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            m.put((Integer) pares[i], (String) pares[i + 1]);
        }
        return m;
    }

    /** Categoria do processo (domínio do PNCP), só as de obra. */
    public static final Map<Integer, String> CATEGORIA = mapa(
            7, "Obras",
            9, "Serviços de Engenharia");

    /** Tipo de objeto do contrato, só as opções de "Obras e Serviços de Engenharia". */
    public static final Map<Integer, String> TIPO_OBJETO = mapa(
            18, "Implantação de aterro sanitário",
            19, "Outras obras e serviços de engenharia");

    /** Tipo de contrato (domínio do PNCP), sem os revogados. */
    public static final Map<Integer, String> TIPO_CONTRATO = mapa(
            1, "Contrato (termo inicial)",
            2, "Comodato",
            3, "Arrendamento",
            4, "Concessão",
            5, "Termo de Adesão",
            7, "Empenho (nota de empenho com força de contrato)",
            8, "Outros",
            12, "Carta Contrato");

    public static final Map<Integer, String> REGIME_EXECUCAO = mapa(
            1, "Empreitada por preço unitário",
            2, "Empreitada por preço global",
            3, "Empreitada integral",
            4, "Contratação por tarefa",
            5, "Contratação integrada",
            6, "Contratação semi-integrada",
            7, "Execução direta",
            8, "Fornecimento e prestação de serviço associado",
            9, "Concessão pública com obra de engenharia",
            10, "Não se aplica");

    public static final Map<Integer, String> AREA_ATUACAO = mapa(
            1, "Assistência social",
            2, "Educação e cultura",
            3, "Energia",
            4, "Energia elétrica",
            5, "Esporte",
            6, "Habitação",
            7, "Infraestrutura de saneamento",
            8, "Infraestrutura viária",
            9, "Meio ambiente",
            10, "Portos e aeroportos",
            11, "Saúde",
            12, "Segurança",
            13, "Transporte público",
            14, "Turismo");

    public static final Map<Integer, String> TIPO_OBRA_SERVICO = mapa(
            101, "Obras: barragens",
            102, "Obras: edificações - escolas e creches",
            103, "Obras: edificações - hospitais e unidades básicas de saúde",
            104, "Obras: edificações - residências",
            105, "Obras: edificações - outras",
            106, "Obras: iluminação pública",
            107, "Obras: mobilidade urbana",
            108, "Obras: pavimentação",
            109, "Obras: pontes e viadutos",
            110, "Obras: praças, parques e campos",
            111, "Obras: saneamento - água",
            112, "Obras: saneamento - drenagem",
            113, "Obras: saneamento - esgoto",
            114, "Obras: saneamento - resíduos sólidos",
            115, "Obras: terminal rodoviário",
            116, "Obras: trilhos e veículos sobre trilhos",
            199, "Obras: outras",
            201, "Serviços de engenharia: consultoria",
            202, "Serviços de engenharia: elaboração de projetos",
            203, "Serviços de engenharia: elevadores e escadas rolantes",
            204, "Serviços de engenharia: fiscalização",
            205, "Serviços de engenharia: gerenciamento e supervisão",
            206, "Serviços de engenharia: instalações elétricas, de iluminação, hidrossanitárias, de águas pluviais, de sonorização, de comunicação e dados",
            207, "Serviços de engenharia: limpeza urbana",
            208, "Serviços de engenharia: paisagismo",
            209, "Serviços de engenharia: recapeamento e tapa-buracos",
            210, "Serviços de engenharia: sinalização horizontal e vertical de vias públicas ou rodovias",
            211, "Serviços de engenharia: sistemas de alarmes em edificações",
            212, "Serviços de engenharia: sistemas de climatização e ar condicionado",
            213, "Serviços de engenharia: sistemas de combate a incêndio",
            214, "Serviços de engenharia: sistemas de controle de acesso ou circuito fechado de televisão",
            215, "Serviços de engenharia: sistemas de proteção contra descargas atmosféricas",
            216, "Serviços de engenharia: sistemas de supervisão e automação predial",
            217, "Serviços de engenharia: sistemas de telefonia e comunicação de dados",
            218, "Serviços de engenharia: sistemas de ventilação e exaustão",
            299, "Serviços de engenharia: outros");

    /** Situação da obra ou serviço de engenharia (atualização semestral). */
    public static final Map<Integer, String> SITUACAO_OBRA = mapa(
            10, "Em execução",
            20, "Em execução - atrasada",
            30, "Paralisada - atrasos no repasse - Governo Estadual",
            31, "Paralisada - atrasos no repasse - Governo Federal",
            32, "Paralisada - bloqueios no repasse - Governo Estadual",
            33, "Paralisada - bloqueios no repasse - Governo Federal",
            34, "Paralisada - suspensão no repasse - Governo Estadual",
            35, "Paralisada - suspensão no repasse - Governo Federal",
            36, "Paralisada - ação judicial",
            37, "Paralisada - caso fortuito ou força maior",
            38, "Paralisada - contingenciamento de recursos próprios",
            39, "Paralisada - deficiências/insuficiências do projeto básico",
            40, "Paralisada - inadimplemento/descumprimento de obrigações pela contratada",
            41, "Paralisada - irregularidades nos preços e serviços contratados",
            42, "Paralisada - pendências com desapropriações",
            43, "Paralisada - pendências ou falta de licenciamento ambiental ou outras licenças",
            49, "Paralisada - outros motivos",
            90, "Encerrada - cumprimento integral",
            91, "Encerrada - rescisão com imposição de sanção",
            92, "Encerrada - rescisão sem imposição de sanção",
            93, "Encerrada - anulada");

    /** Fonte de recursos do Audesp (Anexo II - Tabelas de Escrituração Contábil). */
    public static final Map<Integer, String> FONTE_RECURSO = mapa(
            1, "Tesouro",
            2, "Transferências e convênios estaduais - vinculados",
            3, "Recursos próprios de fundos especiais de despesa - vinculados",
            4, "Recursos próprios da administração indireta",
            5, "Transferências e convênios federais - vinculados",
            6, "Outras fontes de recursos",
            7, "Operações de crédito",
            8, "Emendas parlamentares individuais",
            91, "Tesouro - exercícios anteriores",
            92, "Transferências e convênios estaduais - exercícios anteriores",
            93, "Fundos especiais de despesa - exercícios anteriores",
            94, "Administração indireta - exercícios anteriores",
            95, "Transferências e convênios federais - exercícios anteriores",
            96, "Outras fontes - exercícios anteriores",
            97, "Operações de crédito - exercícios anteriores",
            98, "Emendas parlamentares - exercícios anteriores");

    public static boolean paralisada(int situacao) {
        return situacao >= 30 && situacao <= 49;
    }

    public static boolean encerrada(int situacao) {
        return situacao >= 90;
    }

    public static Optional<String> descricao(Map<Integer, String> dominio, Integer codigo) {
        return codigo == null ? Optional.empty() : Optional.ofNullable(dominio.get(codigo));
    }

    public static List<Item> itens(Map<Integer, String> dominio) {
        return dominio.entrySet().stream().map(e -> new Item(e.getKey(), e.getValue())).toList();
    }
}

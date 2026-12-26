package br.gov.sp.defensoria.grp.licitacoes.aplicacao;

import br.gov.sp.defensoria.grp.licitacoes.aplicacao.DominioPncpService.Codigo;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.PlanejamentoService.ExecucaoItem;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Demanda;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.Prioridade;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoDemanda;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoPca;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoPncpItem;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.TipoItem;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ItemDemanda;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ItemPca;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Pca;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ResponsavelDemanda;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Planilhas Excel do módulo PCA: modelo e leitura da importação de demandas, e exportação das demandas e do plano.
 * A importação tem uma linha por item; as linhas com o mesmo "Nº do DFD" formam um DFD.
 */
public final class PlanilhasPca {

    public static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    public static final int MAX_LINHAS = 2000;
    private static final int MAX_ERROS = 30;
    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Colunas da planilha de importação, na ordem do modelo. */
    enum Coluna {
        DEMANDA("Nº do DFD *", 16, "Nº da demanda"),
        REQUISITANTE("Área requisitante *", 34, "Unidade requisitante"),
        DATA_CONCLUSAO("Data da conclusão da contratação *", 20, "Data desejada"),
        OBJETO("Descrição sucinta do objeto *", 45, "Objeto"),
        JUSTIFICATIVA("Justificativa de necessidade *", 50, "Justificativa da necessidade"),
        PRIORIDADE("Prioridade *", 13),
        RESPONSAVEIS("Responsáveis", 30, "Responsável"),
        VIGENTE("Contratação vigente", 30),
        TIPO("Material ou serviço *", 14, "Tipo do item"),
        CLASSE("Classe ou grupo *", 40),
        CODIGO_CLASSE("Código da classe ou grupo", 18),
        PDM("PDM", 30),
        DESCRICAO("Descrição", 45, "Descrição do item"),
        CODIGO("Código CATMAT/CATSER", 20),
        CATEGORIA("Categoria do item no PNCP", 26, "Categoria"),
        UNIDADE("Unidade de fornecimento", 22),
        QUANTIDADE("Qtd *", 13, "Quantidade"),
        VALOR("Val. unit. (R$) *", 20, "Valor unitário estimado");

        final String titulo;
        final int largura;
        /** Título da planilha modelo antiga, que também é aceito. */
        final String antigo;

        Coluna(String titulo, int largura) {
            this(titulo, largura, null);
        }

        Coluna(String titulo, int largura, String antigo) {
            this.titulo = titulo;
            this.largura = largura;
            this.antigo = antigo;
        }

        /** As colunas marcadas com * no modelo; as outras podem faltar na planilha. */
        boolean obrigatoria() {
            return titulo.endsWith("*");
        }
    }

    /** Uma demanda lida da planilha: dados da demanda, itens e as linhas de origem (para as mensagens). */
    public record DemandaLida(String chave, int linha, String unidadeRequisitante, List<ResponsavelDemanda> responsaveis,
                              String objeto, String justificativa, LocalDate dataDesejada, Prioridade prioridade,
                              String contratacaoVigente, List<ItemDemanda.Dados> itens) {

        /** Número oficial, quando a planilha traz o número completo (40/2026); só "1" serve para agrupar as linhas. */
        public String numeroDfd() {
            return chave.contains("/") ? chave : null;
        }

        public Demanda.Dados dados(Long ugId, int ano) {
            return new Demanda.Dados(ugId, ano, numeroDfd(), unidadeRequisitante, responsaveis, objeto, justificativa,
                    dataDesejada, prioridade, contratacaoVigente, List.of());
        }
    }

    public record Leitura(List<DemandaLida> demandas, List<String> erros) {
    }

    private PlanilhasPca() {
    }

    // ---------- Importação ----------

    public static Leitura ler(byte[] arquivo, Map<Integer, Codigo> categorias) {
        Workbook wb;
        try {
            wb = WorkbookFactory.create(new ByteArrayInputStream(arquivo));
        } catch (IOException | RuntimeException e) {
            return new Leitura(List.of(), List.of("Não foi possível abrir o arquivo. Envie uma planilha do Excel (.xlsx)."));
        }
        try (wb) {
            DataFormatter formato = new DataFormatter(Locale.forLanguageTag("pt-BR"));
            for (Sheet aba : wb) {
                for (int i = aba.getFirstRowNum(); i <= Math.min(aba.getLastRowNum(), aba.getFirstRowNum() + 10); i++) {
                    Map<Coluna, Integer> colunas = cabecalho(aba.getRow(i), formato);
                    if (colunas.containsKey(Coluna.TIPO) && colunas.containsKey(Coluna.DEMANDA)) {
                        List<String> faltando = new ArrayList<>();
                        for (Coluna c : Coluna.values()) {
                            if (c.obrigatoria() && !colunas.containsKey(c)) {
                                faltando.add(c.titulo.replace(" *", ""));
                            }
                        }
                        if (!faltando.isEmpty()) {
                            return new Leitura(List.of(), List.of("Faltam colunas na planilha: " + String.join(", ", faltando)
                                    + ". Use a planilha modelo."));
                        }
                        return lerLinhas(aba, i, colunas, formato, categorias);
                    }
                }
            }
            return new Leitura(List.of(), List.of("Não encontrei o cabeçalho da planilha modelo (colunas \"Nº do DFD\" e "
                    + "\"Material ou serviço\"). Baixe a planilha modelo e preencha a partir dela."));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String normalizar(String s) {
        String t = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return t.replace("*", "").replaceAll("\\(.*?\\)", "").replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    }

    private static Map<Coluna, Integer> cabecalho(Row linha, DataFormatter formato) {
        Map<Coluna, Integer> m = new EnumMap<>(Coluna.class);
        if (linha == null) {
            return m;
        }
        Map<String, Coluna> porTitulo = new LinkedHashMap<>();
        for (Coluna c : Coluna.values()) {
            porTitulo.put(normalizar(c.titulo), c);
            if (c.antigo != null) {
                porTitulo.put(normalizar(c.antigo), c);
            }
        }
        for (Cell cel : linha) {
            Coluna c = porTitulo.get(normalizar(formato.formatCellValue(cel)));
            if (c != null) {
                m.putIfAbsent(c, cel.getColumnIndex());
            }
        }
        return m;
    }

    private static Leitura lerLinhas(Sheet aba, int linhaCabecalho, Map<Coluna, Integer> colunas, DataFormatter formato,
                                     Map<Integer, Codigo> categorias) {
        List<String> erros = new ArrayList<>();
        Map<String, Grupo> grupos = new LinkedHashMap<>();
        int lidas = 0;
        for (int i = linhaCabecalho + 1; i <= aba.getLastRowNum() && erros.size() < MAX_ERROS; i++) {
            Row r = aba.getRow(i);
            if (r == null || vazia(r, colunas, formato)) {
                continue;
            }
            if (++lidas > MAX_LINHAS) {
                erros.add("A planilha passa de " + MAX_LINHAS + " linhas. Divida em arquivos menores.");
                break;
            }
            int n = i + 1;
            Leitor l = new Leitor(r, n, colunas, formato, erros);
            String chave = l.texto(Coluna.DEMANDA, 50, true);
            if (chave == null) {
                continue;
            }
            Grupo g = grupos.get(chave);
            if (g == null) {
                g = new Grupo(chave, n);
                g.requisitante = l.texto(Coluna.REQUISITANTE, 255, true);
                g.responsaveis = l.texto(Coluna.RESPONSAVEIS, 1000, false);
                g.objeto = l.texto(Coluna.OBJETO, Demanda.MAX_OBJETO, true);
                g.justificativa = l.texto(Coluna.JUSTIFICATIVA, 4000, true);
                g.data = l.data(Coluna.DATA_CONCLUSAO);
                g.prioridade = l.prioridade();
                g.vigente = l.texto(Coluna.VIGENTE, 300, false);
                grupos.put(chave, g);
            } else {
                l.conferir(g);
            }
            TipoItem tipo = l.tipo();
            String codigo = l.texto(Coluna.CODIGO, 100, false);
            Integer categoria = l.categoria(categorias);
            String classe = l.texto(Coluna.CLASSE, 255, true);
            String codigoClasse = l.texto(Coluna.CODIGO_CLASSE, 100, false);
            String pdm = l.texto(Coluna.PDM, 255, false);
            String descricao = l.texto(Coluna.DESCRICAO, 2048, false);
            String unidade = l.texto(Coluna.UNIDADE, 255, false);
            BigDecimal qtde = l.positivo(Coluna.QUANTIDADE);
            BigDecimal valor = l.positivo(Coluna.VALOR);
            g.itens.add(new ItemDemanda.Dados(tipo, categoria, codigoClasse, classe, null, pdm, codigo, descricao, unidade, qtde, valor));
        }
        if (grupos.isEmpty() && erros.isEmpty()) {
            erros.add("A planilha não tem nenhuma linha preenchida abaixo do cabeçalho.");
        }
        List<DemandaLida> lidasDemandas = grupos.values().stream().map(g -> new DemandaLida(g.chave, g.linha,
                g.requisitante, responsaveis(g.responsaveis), g.objeto, g.justificativa, g.data, g.prioridade, g.vigente,
                List.copyOf(g.itens))).toList();
        return new Leitura(lidasDemandas, erros);
    }

    /** "Nome; Nome, cargo": um responsável por ponto e vírgula, com o cargo depois da vírgula. */
    private static List<ResponsavelDemanda> responsaveis(String texto) {
        if (texto == null) {
            return List.of();
        }
        return Arrays.stream(texto.split(";")).map(String::trim).filter(t -> !t.isEmpty()).map(t -> {
            int virgula = t.indexOf(',');
            return virgula < 0 ? new ResponsavelDemanda(t, null, null)
                    : new ResponsavelDemanda(t.substring(0, virgula), t.substring(virgula + 1), null);
        }).toList();
    }

    private static boolean vazia(Row r, Map<Coluna, Integer> colunas, DataFormatter formato) {
        for (int idx : colunas.values()) {
            Cell c = r.getCell(idx);
            if (c != null && !formato.formatCellValue(c).isBlank()) {
                return false;
            }
        }
        return true;
    }

    private static final class Grupo {
        final String chave;
        final int linha;
        String requisitante;
        String responsaveis;
        String objeto;
        String justificativa;
        LocalDate data;
        Prioridade prioridade;
        String vigente;
        final List<ItemDemanda.Dados> itens = new ArrayList<>();

        Grupo(String chave, int linha) {
            this.chave = chave;
            this.linha = linha;
        }
    }

    /** Lê as células de uma linha, juntando os erros com o número da linha. */
    private record Leitor(Row r, int n, Map<Coluna, Integer> colunas, DataFormatter formato, List<String> erros) {

        private Cell cel(Coluna c) {
            Integer indice = colunas.get(c);
            return indice == null ? null : r.getCell(indice);
        }

        private String bruto(Coluna c) {
            Cell cel = cel(c);
            String t = cel == null ? "" : formato.formatCellValue(cel).trim();
            return t.isEmpty() ? null : t;
        }

        /**
         * Linha seguinte da mesma demanda: os dados da demanda podem ficar em branco ou repetir os da primeira
         * linha. Diferentes, é erro de preenchimento (ou número de demanda trocado) e a pessoa precisa decidir.
         */
        void conferir(Grupo g) {
            igual(g, Coluna.REQUISITANTE, g.requisitante, () -> bruto(Coluna.REQUISITANTE));
            igual(g, Coluna.OBJETO, g.objeto, () -> bruto(Coluna.OBJETO));
            igual(g, Coluna.JUSTIFICATIVA, g.justificativa, () -> bruto(Coluna.JUSTIFICATIVA));
            igual(g, Coluna.DATA_CONCLUSAO, g.data, () -> data(Coluna.DATA_CONCLUSAO));
            igual(g, Coluna.PRIORIDADE, g.prioridade, this::prioridade);
            opcional(g, Coluna.RESPONSAVEIS, g.responsaveis);
            opcional(g, Coluna.VIGENTE, g.vigente);
        }

        /** Campo opcional em branco na primeira linha e preenchido aqui também é divergência. */
        private void opcional(Grupo g, Coluna c, String primeira) {
            if (primeira == null && bruto(c) != null) {
                erro(c, "está em branco na linha " + g.linha + ", a primeira do DFD " + g.chave
                        + ". Preencha lá também ou deixe em branco aqui.");
            } else {
                igual(g, c, primeira, () -> bruto(c));
            }
        }

        private void igual(Grupo g, Coluna c, Object primeira, Supplier<?> leitura) {
            if (bruto(c) == null) {
                return;
            }
            Object aqui = leitura.get();
            // Sem valor na primeira linha ou com valor inválido aqui, o erro já foi anotado
            if (primeira != null && aqui != null && !comparavel(primeira).equals(comparavel(aqui))) {
                erro(c, "diferente da linha " + g.linha + ", do mesmo DFD " + g.chave
                        + ". Deixe igual, deixe em branco ou use outro número de DFD.");
            }
        }

        private static Object comparavel(Object v) {
            return v instanceof String s ? s.replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT) : v;
        }

        private void erro(Coluna c, String msg) {
            erros.add("Linha " + n + ", " + c.titulo.replace(" *", "") + ": " + msg);
        }

        String texto(Coluna c, int max, boolean obrigatorio) {
            String t = bruto(c);
            if (t == null && obrigatorio) {
                erro(c, "preencha.");
            } else if (t != null && t.length() > max) {
                erro(c, "texto maior que " + max + " caracteres.");
                return null;
            }
            return t;
        }

        Integer categoria(Map<Integer, Codigo> categorias) {
            String t = bruto(Coluna.CATEGORIA);
            if (t == null) {
                return null; // fica a do tipo: Material ou Serviço
            }
            String norm = normalizar(t);
            for (Codigo c : categorias.values()) {
                if (c.ativo() && (norm.equals(String.valueOf(c.codigo())) || norm.equals(normalizar(c.nome())))) {
                    return c.codigo();
                }
            }
            erro(Coluna.CATEGORIA, "\"" + t + "\" não é uma categoria do PCA. Use uma da lista da planilha modelo.");
            return null;
        }

        LocalDate data(Coluna c) {
            Cell cel = cel(c);
            if (cel != null && cel.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cel)) {
                return cel.getLocalDateTimeCellValue().toLocalDate();
            }
            String t = bruto(c);
            if (t == null) {
                erro(c, "preencha.");
                return null;
            }
            for (DateTimeFormatter f : List.of(DATA, DateTimeFormatter.ofPattern("d/M/yyyy"), DateTimeFormatter.ISO_LOCAL_DATE)) {
                try {
                    return LocalDate.parse(t, f);
                } catch (DateTimeParseException e) {
                    // tenta o próximo formato
                }
            }
            erro(c, "\"" + t + "\" não é uma data (use dd/mm/aaaa).");
            return null;
        }

        Prioridade prioridade() {
            String t = bruto(Coluna.PRIORIDADE);
            if (t == null) {
                erro(Coluna.PRIORIDADE, "preencha.");
                return null;
            }
            return switch (normalizar(t)) {
                case "alta" -> Prioridade.ALTA;
                case "media" -> Prioridade.MEDIA;
                case "baixa" -> Prioridade.BAIXA;
                default -> {
                    erro(Coluna.PRIORIDADE, "use Alta, Média ou Baixa.");
                    yield null;
                }
            };
        }

        TipoItem tipo() {
            String t = bruto(Coluna.TIPO);
            if (t == null) {
                erro(Coluna.TIPO, "preencha.");
                return null;
            }
            return switch (normalizar(t)) {
                case "material", "m" -> TipoItem.MATERIAL;
                case "servico", "s" -> TipoItem.SERVICO;
                default -> {
                    erro(Coluna.TIPO, "use Material ou Serviço.");
                    yield null;
                }
            };
        }

        BigDecimal positivo(Coluna c) {
            Cell cel = cel(c);
            BigDecimal v = null;
            if (cel != null && (cel.getCellType() == CellType.NUMERIC
                    || cel.getCellType() == CellType.FORMULA && cel.getCachedFormulaResultType() == CellType.NUMERIC)) {
                v = BigDecimal.valueOf(cel.getNumericCellValue());
            } else {
                String t = bruto(c);
                if (t == null) {
                    erro(c, "preencha.");
                    return null;
                }
                v = lerNumero(t);
                if (v == null) {
                    erro(c, "\"" + t + "\" não é um número.");
                    return null;
                }
            }
            if (v.signum() <= 0) {
                erro(c, "deve ser maior que zero.");
                return null;
            }
            return v.stripTrailingZeros();
        }
    }

    /** Aceita "1.234,56", "1234,56", "1234.56" e "R$ 10,00". */
    static BigDecimal lerNumero(String texto) {
        String t = texto.replace("R$", "").replace(" ", "").replace("\u00a0", "");
        if (t.contains(",")) {
            t = t.replace(".", "").replace(",", ".");
        }
        try {
            return new BigDecimal(t);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // ---------- Modelo ----------

    public static byte[] modelo(Collection<Codigo> categorias, int ano) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Estilos e = new Estilos(wb);
            Sheet aba = wb.createSheet("Demandas");
            Row cab = aba.createRow(0);
            Coluna[] cols = Coluna.values();
            for (int i = 0; i < cols.length; i++) {
                e.texto(cab, i, cols[i].titulo, e.cabecalho);
                aba.setColumnWidth(i, cols[i].largura * 256);
            }
            aba.createFreezePane(0, 1);
            int feito = ano - 1;
            Object[][] exemplo = {
                    {"40/" + feito, "Coordenadoria de Tecnologia da Informação", LocalDate.of(ano, 12, 31),
                            "Contratação de soluções de videoconferência e audiovisual",
                            "Ampliar a colaboração entre equipes e a qualidade das reuniões.", "Alta",
                            "Maria da Silva, Coordenadora; João Souza", "", "Material", "Equipamentos de entrada de dados",
                            "", "Equipamento videoconferência", "", "", "Soluções de TIC", "Unidade", 1, 210000},
                    {"40/" + feito, "", null, "", "", "", "", "", "Serviço", "Serviços de computação em nuvem", "", "",
                            "Software como serviço - SaaS", "", "Soluções de TIC", "", 1, 470000},
                    {"2", "Coordenadoria Geral de Administração", LocalDate.of(ano, 3, 31), "Manutenção predial",
                            "Contrato atual termina em março.", "Média", "", "Contrato 12/2024", "Serviço",
                            "Tipos especiais de serviços de construção", "", "", "Manutenção / Reforma Predial", "", "", "Mês",
                            12, 48000},
            };
            for (int l = 0; l < exemplo.length; l++) {
                Row r = aba.createRow(l + 1);
                for (int c = 0; c < exemplo[l].length; c++) {
                    e.valor(r, c, exemplo[l][c]);
                }
            }
            DataValidationHelper dv = aba.getDataValidationHelper();
            String[] nomesCategorias = categorias.stream().filter(Codigo::ativo).map(Codigo::nome).toArray(String[]::new);
            validacao(aba, dv, Coluna.CATEGORIA, nomesCategorias);
            validacao(aba, dv, Coluna.PRIORIDADE, new String[] {"Alta", "Média", "Baixa"});
            validacao(aba, dv, Coluna.TIPO, new String[] {"Material", "Serviço"});

            Sheet inst = wb.createSheet("Instruções");
            inst.setColumnWidth(0, 110 * 256);
            String[] linhas = {
                    "Como preencher a planilha de DFDs do PCA",
                    "",
                    "• Uma linha por item. As linhas com o mesmo \"Nº do DFD\" formam um único DFD (Documento de Formalização da Demanda).",
                    "• Os dados do DFD (Área requisitante até Contratação vigente) são lidos da primeira linha de "
                            + "cada DFD; nas linhas seguintes, deixe em branco ou repita igual.",
                    "• Nº do DFD: se o documento já tem número no Compras.gov.br, use o número completo (ex.: 40/2026) e o GRP o "
                            + "mantém. Se não tem, use 1, 2, 3... só para agrupar os itens; o GRP dá o número ao importar.",
                    "• Descrição sucinta do objeto: até 200 caracteres, o limite do DFD.",
                    "• Classe ou grupo: a classe do material (CATMAT) ou o grupo do serviço (CATSER), como aparece no DFD. "
                            + "O código pode ficar em branco se o nome for igual ao do catálogo.",
                    "• PDM (só para material): o nome, como no Compras.gov.br, ou só o código (ex.: 13836). O GRP completa o outro.",
                    "• Responsáveis: separe por ponto e vírgula; o cargo vai depois de uma vírgula.",
                    "• Categoria do item no PNCP: em branco, fica Material ou Serviço, conforme o tipo.",
                    "• Colunas com * são obrigatórias; as outras podem até ser retiradas. Apague as linhas de exemplo antes de importar.",
                    "• Data da conclusão da contratação: dd/mm/aaaa, dentro do ano do PCA escolhido na importação.",
                    "• Prioridade: Alta, Média ou Baixa. Material ou serviço: escolha um dos dois.",
                    "• Valores com vírgula para os centavos (ex.: 1.234,56).",
                    "• Se houver qualquer erro, nada é importado e o GRP mostra a lista de linhas a corrigir.",
                    "• Os DFDs entram como rascunho (ou já enviados para análise, se marcar a opção na importação).",
                    "",
                    "Categorias do PCA (tabela do PNCP):",
            };
            int n = 0;
            for (String t : linhas) {
                e.texto(inst.createRow(n++), 0, t, n == 1 ? e.forte : null);
            }
            for (Codigo c : categorias) {
                if (c.ativo()) {
                    e.texto(inst.createRow(n++), 0, "   " + c.nome(), null);
                }
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static void validacao(Sheet aba, DataValidationHelper dv, Coluna c, String[] opcoes) {
        if (opcoes.length == 0 || String.join(",", opcoes).length() > 250) {
            return;
        }
        var regra = dv.createValidation(dv.createExplicitListConstraint(opcoes),
                new CellRangeAddressList(1, MAX_LINHAS, c.ordinal(), c.ordinal()));
        regra.setShowErrorBox(true);
        aba.addValidationData(regra);
    }

    // ---------- Exportação ----------

    public static byte[] demandas(List<Demanda> lista, IntFunction<String> categoria,
                                  Map<Long, String> uasgs, String titulo) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Estilos e = new Estilos(wb);
            Sheet aba = wb.createSheet("Demandas");
            String[] cols = {"Nº do DFD", "UG", "UASG", "Ano do PCA", "Área requisitante", "Descrição sucinta do objeto",
                    "Justificativa de necessidade", "Data da conclusão da contratação", "Prioridade", "Responsáveis",
                    "Contratação vigente", "Relacionamentos", "Situação", "Itens", "Valor total", "Enviada em",
                    "Analisada por", "Analisada em", "Parecer", "Registrada por", "Registrada em"};
            int n = e.titulo(aba, titulo, cols);
            for (Demanda d : lista) {
                Row r = aba.createRow(n++);
                Object[] v = {d.numeroAno(), ug(d), uasgs.get(d.getUnidadeGestora().getId()), d.getAno(),
                        d.getUnidadeRequisitante(), d.getObjeto(), d.getJustificativa(), d.getDataDesejada(),
                        prioridade(d.getPrioridade()),
                        d.getResponsaveis().stream().map(ResponsavelDemanda::toString).collect(Collectors.joining("; ")),
                        d.getContratacaoVigente(),
                        d.getRelacionadas().stream().map(Demanda::numeroAno).collect(Collectors.joining("; ")),
                        situacao(d.getSituacao()), d.getItens().size(), d.valorTotal(), d.getEnviadaEm(),
                        d.getAnalisadaPor(), d.getAnalisadaEm(), d.getParecerAnalise(), d.getCriadoPor(), d.getCriadoEm()};
                for (int c = 0; c < v.length; c++) {
                    e.valor(r, c, v[c]);
                }
            }
            e.larguras(aba, new int[] {12, 10, 10, 8, 32, 40, 40, 18, 11, 30, 22, 18, 18, 7, 16, 17, 18, 17, 40, 18, 17});

            Sheet itens = wb.createSheet("Itens das demandas");
            String[] ci = {"Nº do DFD", "Situação do DFD", "Área requisitante", "Material ou serviço", "Nº do item",
                    "Classe ou grupo (código)", "Classe ou grupo", "PDM", "Código CATMAT/CATSER", "Descrição",
                    "Categoria do item no PNCP", "Unidade de fornecimento", "Qtd", "Val. unit. (R$)", "Val. total (R$)"};
            n = e.titulo(itens, titulo, ci);
            for (Demanda d : lista) {
                for (ItemDemanda i : d.getItens()) {
                    Row r = itens.createRow(n++);
                    Object[] v = {d.numeroAno(), situacao(d.getSituacao()), d.getUnidadeRequisitante(),
                            tipo(i.getTipo()), i.getNumero(), i.getClassificacaoSuperiorCodigo(),
                            i.getClassificacaoSuperiorNome(), i.getPdmDescricao(), i.getCodigoCatalogo(), i.getDescricao(),
                            categoria.apply(i.getCategoriaPca()), i.getUnidadeFornecimento(),
                            i.getQuantidade(), i.getValorUnitario(), i.valorTotal()};
                    for (int c = 0; c < v.length; c++) {
                        e.valor(r, c, v[c]);
                    }
                }
            }
            e.larguras(itens, new int[] {12, 18, 32, 12, 8, 14, 36, 30, 18, 45, 22, 18, 12, 15, 16});
            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    public static byte[] pca(Pca p, List<ItemPca> itens, Map<Long, ExecucaoItem> execucao, IntFunction<String> categoria,
                             IntFunction<String> catalogo) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Estilos e = new Estilos(wb);
            List<ItemPca> ativos = itens.stream().filter(i -> !i.isExcluido()).toList();
            BigDecimal total = ativos.stream().map(ItemPca::getValorTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal exercicio = ativos.stream().map(ItemPca::getValorOrcamentoExercicio)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            Sheet res = wb.createSheet("PCA");
            res.setColumnWidth(0, 30 * 256);
            res.setColumnWidth(1, 70 * 256);
            int n = 0;
            e.texto(res.createRow(n++), 0, "Plano de Contratações Anual " + p.getAno(), e.forte);
            n++;
            Object[][] dados = {
                    {"Unidade Gestora", p.getUnidadeGestora().getCodigo() + " · " + p.getUnidadeGestora().getNome()},
                    {"Ano", p.getAno()},
                    {"Situação", situacao(p.getSituacao())},
                    {"Aprovado em", p.getDataAprovacao()},
                    {"Ato de aprovação", p.getAtoAprovacao()},
                    {"Autoridade competente", p.getAutoridadeAprovacao()},
                    {"Aprovação registrada por", p.getAprovadoPor()},
                    {"Sequencial no PNCP", p.getPncpSequencial()},
                    {"Último envio ao PNCP", p.getPncpEnviadoEm()},
                    {"Itens", ativos.size()},
                    {"Valor total", total},
                    {"Valor no exercício", exercicio},
                    {"Observação", p.getObservacao()},
                    {"Reaberto depois de publicado por", p.getReabertoPor()},
                    {"Reaberto em", p.getReabertoEm()},
                    {"Motivo da reabertura", p.getMotivoReabertura()},
                    {"Planilha gerada em", Instant.now()},
            };
            for (Object[] d : dados) {
                Row r = res.createRow(n++);
                e.texto(r, 0, (String) d[0], e.forte);
                e.valor(r, 1, d[1]);
            }
            n++;
            e.texto(res.createRow(n++), 0, "Por categoria", e.forte);
            Map<Integer, BigDecimal[]> porCategoria = new java.util.TreeMap<>();
            for (ItemPca i : ativos) {
                BigDecimal[] a = porCategoria.computeIfAbsent(i.getCategoriaPca(), k -> new BigDecimal[] {BigDecimal.ZERO,
                        BigDecimal.ZERO});
                a[0] = a[0].add(BigDecimal.ONE);
                a[1] = a[1].add(i.getValorTotal());
            }
            for (var g : porCategoria.entrySet()) {
                Row r = res.createRow(n++);
                e.texto(r, 0, categoria.apply(g.getKey()) + " (" + g.getValue()[0].intValue() + " itens)", null);
                e.valor(r, 1, g.getValue()[1]);
            }

            Sheet aba = wb.createSheet("Itens do PCA");
            String[] cols = {"Nº", "Categoria", "Catálogo", "Tipo", "Classe/grupo (código)", "Classe/grupo (nome)",
                    "PDM (código)", "PDM (descrição)", "Código do item", "Descrição", "Unidade de fornecimento",
                    "Quantidade", "Valor unitário", "Valor total", "Valor orçamentário no exercício", "Data desejada para a contratação",
                    "Área requisitante", "Contratação futura (código)", "Contratação futura (nome)",
                    "DFD de origem", "Execução", "Processos", "Situação no PNCP", "Excluído",
                    "Justificativa da alteração"};
            n = e.titulo(aba, "PCA " + p.getAno() + " · " + p.getUnidadeGestora().getCodigo() + " · "
                    + situacao(p.getSituacao()), cols);
            for (ItemPca i : itens) {
                ExecucaoItem x = execucao.get(i.getId());
                Row r = aba.createRow(n++);
                Object[] v = {i.getNumeroItem(), categoria.apply(i.getCategoriaPca()), catalogo.apply(i.getCatalogo()),
                        tipo(i.getTipo()), i.getClassificacaoSuperiorCodigo(), i.getClassificacaoSuperiorNome(),
                        i.getPdmCodigo(), i.getPdmDescricao(), i.getCodigoItem(), i.getDescricao(),
                        i.getUnidadeFornecimento(), i.getQuantidade(), i.getValorUnitario(), i.getValorTotal(),
                        i.getValorOrcamentoExercicio(), i.getDataDesejada(), i.getUnidadeRequisitante(),
                        i.getGrupoContratacaoCodigo(), i.getGrupoContratacaoNome(),
                        i.getDemanda() == null ? null : i.getDemanda().numeroAno(),
                        x == null ? "Não iniciado" : execucao(x.execucao()),
                        x == null ? null : String.join("; ", x.processos()), pncp(i.getPncpSituacao()),
                        i.isExcluido() ? "Sim" : "Não", i.getJustificativaAlteracao()};
                for (int c = 0; c < v.length; c++) {
                    e.valor(r, c, v[c]);
                }
            }
            e.larguras(aba, new int[] {6, 20, 12, 10, 14, 26, 12, 24, 14, 45, 16, 12, 15, 16, 16, 14, 26, 14, 24, 14,
                    16, 26, 18, 9, 36});
            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static String ug(Demanda d) {
        return d.getUnidadeGestora().getSigla() != null ? d.getUnidadeGestora().getSigla() : d.getUnidadeGestora().getCodigo();
    }

    static String prioridade(Prioridade p) {
        return p == null ? null : switch (p) {
            case ALTA -> "Alta";
            case MEDIA -> "Média";
            case BAIXA -> "Baixa";
        };
    }

    static String tipo(TipoItem t) {
        return t == null ? null : t == TipoItem.MATERIAL ? "Material" : "Serviço";
    }

    static String situacao(SituacaoDemanda s) {
        return switch (s) {
            case RASCUNHO -> "Rascunho";
            case ENVIADA -> "Enviada para análise";
            case DEVOLVIDA -> "Devolvida para ajustes";
            case INCLUIDA_PCA -> "Incluída no PCA";
            case REJEITADA -> "Rejeitada";
        };
    }

    static String situacao(SituacaoPca s) {
        return switch (s) {
            case ELABORACAO -> "Em elaboração";
            case APROVADO -> "Aprovado";
            case PUBLICADO -> "Publicado no PNCP";
        };
    }

    static String execucao(PlanejamentoService.Execucao x) {
        return switch (x) {
            case NAO_INICIADO -> "Não iniciado";
            case EM_CONTRATACAO -> "Em contratação";
            case CONTRATADO -> "Contratado";
            case NAO_CONTRATADO -> "Não contratado";
        };
    }

    static String pncp(SituacaoPncpItem s) {
        return switch (s) {
            case NAO_ENVIADO -> "Não enviado";
            case ENVIADO -> "Publicado";
            case ALTERADO -> "Alterado, falta reenviar";
            case EXCLUIDO -> "Excluído no PNCP";
        };
    }

    /** Estilos e escrita de células. */
    private static final class Estilos {
        final CellStyle cabecalho;
        final CellStyle forte;
        final CellStyle numero;
        final CellStyle inteiro;
        final CellStyle data;
        final CellStyle dataHora;

        Estilos(Workbook wb) {
            Font negrito = wb.createFont();
            negrito.setBold(true);
            forte = wb.createCellStyle();
            forte.setFont(negrito);
            cabecalho = wb.createCellStyle();
            cabecalho.setFont(negrito);
            cabecalho.setWrapText(true);
            numero = wb.createCellStyle();
            numero.setDataFormat(wb.createDataFormat().getFormat("#,##0.00"));
            inteiro = wb.createCellStyle();
            inteiro.setDataFormat(wb.createDataFormat().getFormat("0"));
            data = wb.createCellStyle();
            data.setDataFormat(wb.createDataFormat().getFormat("dd/mm/yyyy"));
            dataHora = wb.createCellStyle();
            dataHora.setDataFormat(wb.createDataFormat().getFormat("dd/mm/yyyy hh:mm"));
        }

        /** Título na primeira linha e cabeçalho na terceira; devolve a próxima linha livre. */
        int titulo(Sheet aba, String titulo, String[] colunas) {
            texto(aba.createRow(0), 0, titulo, forte);
            Row cab = aba.createRow(2);
            for (int i = 0; i < colunas.length; i++) {
                texto(cab, i, colunas[i], cabecalho);
            }
            aba.createFreezePane(0, 3);
            aba.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(2, 2, 0, colunas.length - 1));
            return 3;
        }

        void larguras(Sheet aba, int[] larguras) {
            for (int i = 0; i < larguras.length; i++) {
                aba.setColumnWidth(i, larguras[i] * 256);
            }
        }

        void texto(Row r, int col, String v, CellStyle estilo) {
            Cell c = r.createCell(col);
            c.setCellValue(v);
            if (estilo != null) {
                c.setCellStyle(estilo);
            }
        }

        void valor(Row r, int col, Object v) {
            if (v == null) {
                return;
            }
            Cell c = r.createCell(col);
            switch (v) {
                case String s -> c.setCellValue(s);
                case BigDecimal b -> {
                    c.setCellValue(b.doubleValue());
                    c.setCellStyle(numero);
                }
                case Integer i -> {
                    c.setCellValue(i);
                    c.setCellStyle(inteiro);
                }
                case Short s -> {
                    c.setCellValue(s);
                    c.setCellStyle(inteiro);
                }
                case Number num -> {
                    c.setCellValue(num.doubleValue());
                    c.setCellStyle(numero);
                }
                case LocalDate d -> {
                    c.setCellValue(d);
                    c.setCellStyle(data);
                }
                case Instant t -> {
                    c.setCellValue(t.atZone(FUSO).toLocalDateTime());
                    c.setCellStyle(dataHora);
                }
                default -> c.setCellValue(v.toString());
            }
        }
    }
}

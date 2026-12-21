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
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.Supplier;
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
 * A importação tem uma linha por item; as linhas com o mesmo "Nº da demanda" formam uma demanda.
 */
public final class PlanilhasPca {

    public static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    public static final int MAX_LINHAS = 2000;
    private static final int MAX_ERROS = 30;
    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Colunas da planilha de importação, na ordem do modelo. */
    enum Coluna {
        DEMANDA("Nº da demanda *", 16),
        REQUISITANTE("Unidade requisitante *", 30),
        RESPONSAVEL("Responsável *", 26),
        OBJETO("Objeto *", 40),
        JUSTIFICATIVA("Justificativa da necessidade *", 50),
        CATEGORIA("Categoria *", 26),
        DATA_DESEJADA("Data desejada *", 16),
        PRIORIDADE("Prioridade *", 13),
        VIGENTE("Contratação vigente", 30),
        TIPO("Tipo do item *", 14),
        CODIGO("Código CATMAT/CATSER", 20),
        DESCRICAO("Descrição do item *", 45),
        UNIDADE("Unidade de fornecimento *", 22),
        QUANTIDADE("Quantidade *", 13),
        VALOR("Valor unitário estimado *", 20);

        final String titulo;
        final int largura;

        Coluna(String titulo, int largura) {
            this.titulo = titulo;
            this.largura = largura;
        }

        /** As colunas marcadas com * no modelo; as outras podem faltar na planilha. */
        boolean obrigatoria() {
            return titulo.endsWith("*");
        }
    }

    /** Uma demanda lida da planilha: dados da demanda, itens e as linhas de origem (para as mensagens). */
    public record DemandaLida(String chave, int linha, String unidadeRequisitante, String responsavel, String objeto,
                              String justificativa, Integer categoriaPca, LocalDate dataDesejada, Prioridade prioridade,
                              String contratacaoVigente, List<ItemDemanda.Dados> itens) {

        public Demanda.Dados dados(Long ugId, int ano) {
            return new Demanda.Dados(ugId, ano, unidadeRequisitante, responsavel, objeto, justificativa, categoriaPca,
                    dataDesejada, prioridade, contratacaoVigente);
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
                    if (colunas.containsKey(Coluna.DESCRICAO) && colunas.containsKey(Coluna.DEMANDA)) {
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
            return new Leitura(List.of(), List.of("Não encontrei o cabeçalho da planilha modelo (colunas \"Nº da demanda\" e "
                    + "\"Descrição do item\"). Baixe a planilha modelo e preencha a partir dela."));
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
                g.responsavel = l.texto(Coluna.RESPONSAVEL, 200, true);
                g.objeto = l.texto(Coluna.OBJETO, 2000, true);
                g.justificativa = l.texto(Coluna.JUSTIFICATIVA, 4000, true);
                g.categoria = l.categoria(categorias);
                g.data = l.data(Coluna.DATA_DESEJADA);
                g.prioridade = l.prioridade();
                g.vigente = l.texto(Coluna.VIGENTE, 300, false);
                grupos.put(chave, g);
            } else {
                l.conferir(g, categorias);
            }
            TipoItem tipo = l.tipo();
            String codigo = l.texto(Coluna.CODIGO, 100, false);
            String descricao = l.texto(Coluna.DESCRICAO, 2048, true);
            String unidade = l.texto(Coluna.UNIDADE, 255, true);
            BigDecimal qtde = l.positivo(Coluna.QUANTIDADE);
            BigDecimal valor = l.positivo(Coluna.VALOR);
            g.itens.add(new ItemDemanda.Dados(tipo, codigo, descricao, unidade, qtde, valor));
        }
        if (grupos.isEmpty() && erros.isEmpty()) {
            erros.add("A planilha não tem nenhuma linha preenchida abaixo do cabeçalho.");
        }
        List<DemandaLida> lidasDemandas = grupos.values().stream().map(g -> new DemandaLida(g.chave, g.linha,
                g.requisitante, g.responsavel, g.objeto, g.justificativa, g.categoria, g.data, g.prioridade, g.vigente,
                List.copyOf(g.itens))).toList();
        return new Leitura(lidasDemandas, erros);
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
        String responsavel;
        String objeto;
        String justificativa;
        Integer categoria;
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
        void conferir(Grupo g, Map<Integer, Codigo> categorias) {
            igual(g, Coluna.REQUISITANTE, g.requisitante, () -> bruto(Coluna.REQUISITANTE));
            igual(g, Coluna.RESPONSAVEL, g.responsavel, () -> bruto(Coluna.RESPONSAVEL));
            igual(g, Coluna.OBJETO, g.objeto, () -> bruto(Coluna.OBJETO));
            igual(g, Coluna.JUSTIFICATIVA, g.justificativa, () -> bruto(Coluna.JUSTIFICATIVA));
            igual(g, Coluna.CATEGORIA, g.categoria, () -> categoria(categorias));
            igual(g, Coluna.DATA_DESEJADA, g.data, () -> data(Coluna.DATA_DESEJADA));
            igual(g, Coluna.PRIORIDADE, g.prioridade, this::prioridade);
            if (g.vigente == null && bruto(Coluna.VIGENTE) != null) {
                erro(Coluna.VIGENTE, "está em branco na linha " + g.linha + ", a primeira da demanda " + g.chave
                        + ". Preencha lá também ou deixe em branco aqui.");
            } else {
                igual(g, Coluna.VIGENTE, g.vigente, () -> bruto(Coluna.VIGENTE));
            }
        }

        private void igual(Grupo g, Coluna c, Object primeira, Supplier<?> leitura) {
            if (bruto(c) == null) {
                return;
            }
            Object aqui = leitura.get();
            // Sem valor na primeira linha ou com valor inválido aqui, o erro já foi anotado
            if (primeira != null && aqui != null && !comparavel(primeira).equals(comparavel(aqui))) {
                erro(c, "diferente da linha " + g.linha + ", da mesma demanda " + g.chave
                        + ". Deixe igual, deixe em branco ou use outro número de demanda.");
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
                erro(Coluna.CATEGORIA, "preencha.");
                return null;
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
            Object[][] exemplo = {
                    {"1", "Regional Campinas", "Maria da Silva", "Mobiliário para a nova sede", "Substituir cadeiras "
                            + "com mais de 10 anos de uso.", "Material", LocalDate.of(ano, 4, 30), "Alta", "",
                            "Material", "150741", "Cadeira giratória com braços reguláveis", "Unidade", 120, 850.5},
                    {"1", "", "", "", "", "", null, "", "", "Material", "215488", "Apoio para os pés", "Unidade", 60, 95},
                    {"2", "Departamento de Engenharia", "João Souza", "Manutenção predial preventiva e corretiva",
                            "Contrato atual termina em março.", "Serviço", LocalDate.of(ano, 3, 31), "Média",
                            "Contrato 12/2024", "Serviço", "2771", "Manutenção predial", "Mês", 12, 48000},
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
                    "Como preencher a planilha de demandas do PCA",
                    "",
                    "• Uma linha por item. As linhas com o mesmo \"Nº da demanda\" formam uma única demanda.",
                    "• Os dados da demanda (Unidade requisitante até Contratação vigente) são lidos da primeira linha de "
                            + "cada demanda; nas linhas seguintes, deixe em branco ou repita igual.",
                    "• O \"Nº da demanda\" serve só para agrupar os itens na planilha; o GRP dá o número oficial ao importar.",
                    "• Colunas com * são obrigatórias; as outras podem até ser retiradas. Apague as linhas de exemplo antes de importar.",
                    "• Data desejada: dd/mm/aaaa, dentro do ano do PCA escolhido na importação.",
                    "• Prioridade: Alta, Média ou Baixa. Tipo do item: Material ou Serviço.",
                    "• Valores com vírgula para os centavos (ex.: 1.234,56).",
                    "• Se houver qualquer erro, nada é importado e o GRP mostra a lista de linhas a corrigir.",
                    "• As demandas entram como rascunho (ou já enviadas para análise, se marcar a opção na importação).",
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

    public static byte[] demandas(List<Demanda> lista, IntFunction<String> categoria, String titulo) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Estilos e = new Estilos(wb);
            Sheet aba = wb.createSheet("Demandas");
            String[] cols = {"Demanda", "UG", "Unidade requisitante", "Responsável", "Objeto", "Justificativa",
                    "Categoria", "Data desejada", "Prioridade", "Contratação vigente", "Situação", "Itens",
                    "Valor estimado", "Enviada em", "Analisada por", "Analisada em", "Parecer", "Registrada por",
                    "Registrada em"};
            int n = e.titulo(aba, titulo, cols);
            for (Demanda d : lista) {
                Row r = aba.createRow(n++);
                Object[] v = {d.numeroAno(), ug(d), d.getUnidadeRequisitante(), d.getResponsavel(), d.getObjeto(),
                        d.getJustificativa(), categoria.apply(d.getCategoriaPca()), d.getDataDesejada(),
                        prioridade(d.getPrioridade()), d.getContratacaoVigente(), situacao(d.getSituacao()),
                        d.getItens().size(), d.valorTotal(), d.getEnviadaEm(), d.getAnalisadaPor(), d.getAnalisadaEm(),
                        d.getParecerAnalise(), d.getCriadoPor(), d.getCriadoEm()};
                for (int c = 0; c < v.length; c++) {
                    e.valor(r, c, v[c]);
                }
            }
            e.larguras(aba, new int[] {12, 10, 28, 24, 40, 40, 22, 14, 11, 22, 18, 7, 16, 17, 18, 17, 40, 18, 17});

            Sheet itens = wb.createSheet("Itens das demandas");
            String[] ci = {"Demanda", "Situação da demanda", "Unidade requisitante", "Item", "Tipo",
                    "Código CATMAT/CATSER", "Descrição", "Unidade de fornecimento", "Quantidade", "Valor unitário",
                    "Valor total"};
            n = e.titulo(itens, titulo, ci);
            for (Demanda d : lista) {
                for (ItemDemanda i : d.getItens()) {
                    Row r = itens.createRow(n++);
                    Object[] v = {d.numeroAno(), situacao(d.getSituacao()), d.getUnidadeRequisitante(), i.getNumero(),
                            tipo(i.getTipo()), i.getCodigoCatalogo(), i.getDescricao(), i.getUnidadeFornecimento(),
                            i.getQuantidade(), i.getValorUnitario(), i.valorTotal()};
                    for (int c = 0; c < v.length; c++) {
                        e.valor(r, c, v[c]);
                    }
                }
            }
            e.larguras(itens, new int[] {12, 18, 28, 6, 10, 18, 45, 18, 12, 15, 16});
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
                    {"Aprovado por", p.getAprovadoPor()},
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
                    "Quantidade", "Valor unitário", "Valor total", "Valor no exercício", "Data desejada",
                    "Unidade requisitante", "Grupo de contratação (código)", "Grupo de contratação (nome)",
                    "Demanda de origem", "Execução", "Processos", "Situação no PNCP", "Excluído",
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

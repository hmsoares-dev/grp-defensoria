package br.gov.sp.defensoria.grp.frota.aplicacao;

import br.gov.sp.defensoria.grp.frota.dominio.Abastecimento;
import br.gov.sp.defensoria.grp.frota.dominio.Atestado;
import br.gov.sp.defensoria.grp.frota.dominio.Atestado.Avaliacao;
import br.gov.sp.defensoria.grp.frota.dominio.Corrida;
import br.gov.sp.defensoria.grp.frota.dominio.Empresa;
import br.gov.sp.defensoria.grp.frota.dominio.Unidade;
import br.gov.sp.defensoria.grp.frota.dominio.Veiculo;
import br.gov.sp.defensoria.grp.frota.dominio.VeiculoAtestado;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;

/** Atestado em Word, no modelo usado pelas Unidades no SEI, para conferência e assinatura. */
public final class AtestadoDocx {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Locale BR = Locale.forLanguageTag("pt-BR");

    private AtestadoDocx() {
    }

    public static byte[] gerar(Atestado a, Unidade u, Empresa e, Map<Long, Veiculo> veiculos) {
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            paragrafo(doc, u.getNome().toUpperCase(BR), true, ParagraphAlignment.RIGHT);
            paragrafo(doc, "", false, ParagraphAlignment.LEFT);
            XWPFParagraph t = doc.createParagraph();
            t.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun rt = t.createRun();
            rt.setBold(true);
            rt.setFontSize(13);
            rt.setText(a.getTipo().titulo().toUpperCase(BR));
            String empresa = e == null ? "[empresa contratada]" : e.getNome();
            String contrato = e != null && e.getNumeroContrato() != null ? " (contrato nº " + e.getNumeroContrato() + ")" : "";
            String local = u.getNome() + (u.getEndereco() == null ? "" : ", situada na " + u.getEndereco());
            String periodo = a.competencia().descricao();

            switch (a.getTipo()) {
                case LOCACAO -> {
                    for (VeiculoAtestado va : a.getVeiculos()) {
                        Veiculo v = veiculos.get(va.getVeiculoId());
                        paragrafo(doc, "Atesto, para os devidos fins, que o veículo " + descricao(v)
                                + ", pertencente à empresa " + empresa + contrato
                                + ", contratada pela Defensoria Pública do Estado de São Paulo, foi utilizado em serviço na "
                                + local + ", no período de " + DATA.format(a.getPeriodoInicio()) + " a "
                                + DATA.format(a.getPeriodoFim()) + ", de forma " + avaliacao(a.getAvaliacao()) + ".",
                                false, ParagraphAlignment.BOTH);
                        if (va.getKmInicial() != null || va.getKmFinal() != null) {
                            paragrafo(doc, "Quilometragem inicial: " + km(va.getKmInicial()) + "   final: "
                                    + km(va.getKmFinal()) + "   utilizada: " + km(va.kmRodado()), false,
                                    ParagraphAlignment.LEFT);
                        }
                        if (va.getObservacao() != null) {
                            paragrafo(doc, "Observação: " + va.getObservacao(), false, ParagraphAlignment.LEFT);
                        }
                    }
                }
                case APLICATIVO -> {
                    paragrafo(doc, "Atesto, para os devidos fins, que a empresa " + empresa + contrato
                            + " prestou os serviços de transporte individual via aplicativo na " + local
                            + ", referente ao período de " + periodo + ", conforme disposto na tabela abaixo:",
                            false, ParagraphAlignment.BOTH);
                    if (!a.isHouveUtilizacao()) {
                        paragrafo(doc, "Não houve utilização do serviço no período.", true, ParagraphAlignment.CENTER);
                    } else {
                        XWPFTable tab = tabela(doc, List.of("Data", "Nº chamado", "Solicitante", "Passageiro",
                                "Origem / destino", "Justificativa", "Km", "Valor"));
                        for (Corrida c : a.getCorridas()) {
                            linha(tab, List.of(DATA.format(c.getData()), nvl(c.getNumeroChamado()), c.getSolicitante(),
                                    nvl(c.getPassageiro()), (c.getOrigem() == null ? "" : c.getOrigem() + " / ") + c.getDestino(),
                                    c.getJustificativa(), numero(c.getKm(), 1), moeda(c.getValor())));
                        }
                        linha(tab, List.of("TOTAL", "", "", "", "", "",
                                numero(PainelFrotaService.soma(a.getCorridas().stream().map(Corrida::getKm).toList()), 1),
                                moeda(PainelFrotaService.soma(a.getCorridas().stream().map(Corrida::getValor).toList()))));
                    }
                    paragrafo(doc, "Avaliação do serviço: " + avaliacaoTitulo(a.getAvaliacao()), false, ParagraphAlignment.LEFT);
                }
                case COMBUSTIVEL -> {
                    paragrafo(doc, "Referência: " + periodo, true, ParagraphAlignment.LEFT);
                    paragrafo(doc, "Atesto, para os devidos fins, que a empresa " + empresa + contrato
                            + " prestou os serviços de abastecimento de veículos nesta Unidade, conforme disposto na tabela abaixo:",
                            false, ParagraphAlignment.BOTH);
                    if (!a.isHouveUtilizacao()) {
                        paragrafo(doc, "Não houve abastecimento no período.", true, ParagraphAlignment.CENTER);
                    } else {
                        XWPFTable tab = tabela(doc, List.of("Data", "Cupom", "Placa", "Posto", "Combustível",
                                "Hodômetro", "Litros", "Valor"));
                        for (Abastecimento ab : a.getAbastecimentos()) {
                            Veiculo v = veiculos.get(ab.getVeiculoId());
                            linha(tab, List.of(DATA.format(ab.getData()), nvl(ab.getCupom()), v == null ? "" : v.getPlaca(),
                                    nvl(ab.getPosto()), ab.getCombustivel().name().charAt(0)
                                            + ab.getCombustivel().name().substring(1).toLowerCase(BR),
                                    ab.getHodometro() == null ? "" : String.valueOf(ab.getHodometro()),
                                    numero(ab.getLitros(), 3), moeda(ab.getValor())));
                        }
                        linha(tab, List.of("TOTAL", "", "", "", "", "",
                                numero(PainelFrotaService.soma(a.getAbastecimentos().stream().map(Abastecimento::getLitros).toList()), 3),
                                moeda(PainelFrotaService.soma(a.getAbastecimentos().stream().map(Abastecimento::getValor).toList()))));
                    }
                }
            }
            if (a.getOcorrencias() != null) {
                paragrafo(doc, "Ocorrências: " + a.getOcorrencias(), false, ParagraphAlignment.BOTH);
            }
            if (a.getTipo() == br.gov.sp.defensoria.grp.frota.dominio.TipoAtestado.COMBUSTIVEL && a.isHouveUtilizacao()) {
                paragrafo(doc, "Por oportuno, informo que os serviços foram realizados a contento, não havendo nenhum "
                        + "óbice que impeça o prosseguimento dos trâmites de pagamento.", false, ParagraphAlignment.BOTH);
            }
            paragrafo(doc, "", false, ParagraphAlignment.LEFT);
            paragrafo(doc, a.getResponsavelNome() == null ? "______________________________" : a.getResponsavelNome(),
                    true, ParagraphAlignment.CENTER);
            if (a.getResponsavelCargo() != null) {
                paragrafo(doc, a.getResponsavelCargo(), false, ParagraphAlignment.CENTER);
            }
            doc.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static String descricao(Veiculo v) {
        if (v == null) {
            return "-";
        }
        StringBuilder s = new StringBuilder(v.getMarcaModelo());
        if (v.getAnoFabricacao() != null) {
            s.append(", ano ").append(v.getAnoFabricacao());
            if (v.getAnoModelo() != null) {
                s.append("/").append(v.getAnoModelo());
            }
        }
        return s.append(", placa ").append(v.getPlaca()).toString();
    }

    private static String avaliacao(Avaliacao a) {
        if (a == null) {
            return "satisfatória";
        }
        return switch (a) {
            case SATISFATORIO -> "satisfatória";
            case PARCIALMENTE_SATISFATORIO -> "parcialmente satisfatória";
            case INSATISFATORIO -> "insatisfatória";
        };
    }

    private static String avaliacaoTitulo(Avaliacao a) {
        if (a == null) {
            return "-";
        }
        return switch (a) {
            case SATISFATORIO -> "Satisfatório";
            case PARCIALMENTE_SATISFATORIO -> "Parcialmente satisfatório";
            case INSATISFATORIO -> "Insatisfatório";
        };
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }

    private static String km(Integer km) {
        return km == null ? "-" : NumberFormat.getIntegerInstance(BR).format(km) + " km";
    }

    private static String numero(BigDecimal v, int casas) {
        if (v == null) {
            return "";
        }
        NumberFormat f = NumberFormat.getNumberInstance(BR);
        f.setMinimumFractionDigits(casas);
        f.setMaximumFractionDigits(casas);
        return f.format(v);
    }

    private static String moeda(BigDecimal v) {
        return v == null ? "" : NumberFormat.getCurrencyInstance(BR).format(v);
    }

    private static XWPFTable tabela(XWPFDocument doc, List<String> cabecalho) {
        XWPFTable t = doc.createTable(1, cabecalho.size());
        t.setWidth("100%");
        XWPFTableRow r = t.getRow(0);
        for (int i = 0; i < cabecalho.size(); i++) {
            XWPFParagraph p = r.getCell(i).getParagraphs().getFirst();
            XWPFRun run = p.createRun();
            run.setBold(true);
            run.setFontSize(9);
            run.setText(cabecalho.get(i));
        }
        return t;
    }

    private static void linha(XWPFTable t, List<String> valores) {
        XWPFTableRow r = t.createRow();
        for (int i = 0; i < valores.size(); i++) {
            XWPFRun run = r.getCell(i).getParagraphs().getFirst().createRun();
            run.setFontSize(9);
            run.setText(valores.get(i));
        }
    }

    private static void paragrafo(XWPFDocument doc, String texto, boolean negrito, ParagraphAlignment alinhamento) {
        XWPFParagraph p = doc.createParagraph();
        p.setAlignment(alinhamento);
        XWPFRun run = p.createRun();
        run.setBold(negrito);
        run.setText(texto);
    }
}

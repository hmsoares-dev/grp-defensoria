package br.gov.sp.defensoria.grp.obras.aplicacao;

import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Contrato;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Pessoa;
import br.gov.sp.defensoria.grp.obras.dominio.Obra;
import br.gov.sp.defensoria.grp.obras.dominio.Recebimento;
import br.gov.sp.defensoria.grp.obras.dominio.Recebimento.Tipo;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.stream.Collectors;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;

/** Termo de recebimento provisório ou definitivo em Word, com os dados da obra e espaço para as assinaturas. */
final class TermoRecebimentoDocx {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private TermoRecebimentoDocx() {
    }

    static byte[] gerar(Recebimento r, Obra o, Contrato c, MedicaoService.Resumo ultimaMedicao, int medicoes) {
        boolean provisorio = r.getTipo() == Tipo.PROVISORIO;
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XWPFParagraph t = doc.createParagraph();
            t.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun rt = t.createRun();
            rt.setBold(true);
            rt.setFontSize(14);
            rt.setText(provisorio ? "TERMO DE RECEBIMENTO PROVISÓRIO DE OBRA" : "TERMO DE RECEBIMENTO DEFINITIVO DE OBRA");
            paragrafo(doc, "Lei nº 14.133/2021, art. 140, inciso I, alínea " + (provisorio ? "\"a\"" : "\"b\""), false, true);

            campo(doc, "Unidade gestora", c.unidadeGestoraCodigo() + " - " + c.unidadeGestoraNome());
            campo(doc, "Contrato", c.numeroAno() + (c.processo() == null ? "" : "   Processo " + c.processo()));
            campo(doc, "Objeto", c.objeto());
            campo(doc, "Obra", o.getNome());
            campo(doc, "Contratada", c.fornecedores().stream().map(Pessoa::nome).collect(Collectors.joining("; ")));
            campo(doc, "Valor atualizado do contrato", moeda(c.valorAtual() != null ? c.valorAtual() : c.valorOriginal()));
            if (ultimaMedicao != null) {
                campo(doc, "Medições", medicoes + " medição(ões); acumulado " + moeda(ultimaMedicao.valorAcumulado())
                        + " (" + ultimaMedicao.percentualAcumulado().toPlainString().replace('.', ',')
                        + "% da planilha)");
            }
            if (provisorio && r.getDataComunicacao() != null) {
                campo(doc, "Comunicação do término pela contratada", DATA.format(r.getDataComunicacao()));
            }
            campo(doc, "Data do recebimento", DATA.format(r.getDataRecebimento()));

            paragrafo(doc, provisorio
                    ? "Declaramos, como responsáveis pelo acompanhamento e fiscalização do contrato, que recebemos "
                      + "PROVISORIAMENTE a obra acima, verificado o cumprimento das exigências de caráter técnico, "
                      + "ficando o recebimento definitivo condicionado à conferência do atendimento integral das "
                      + "exigências contratuais em até " + r.getPrazoDefinitivoDias() + " dias, até "
                      + DATA.format(r.prazoDefinitivo()) + "."
                    : "Declaramos, como servidor(es) designado(s) pela autoridade competente, que recebemos "
                      + "DEFINITIVAMENTE a obra acima, comprovado o atendimento das exigências contratuais. O "
                      + "recebimento definitivo não exime a contratada da responsabilidade objetiva pela solidez e "
                      + "segurança dos materiais e serviços executados e pela funcionalidade da construção pelo prazo de "
                      + r.getGarantiaAnos() + " anos, até " + DATA.format(r.garantiaAte())
                      + " (Lei nº 14.133/2021, art. 140, § 6º).", false, false);
            if (r.getObservacao() != null) {
                paragrafo(doc, (provisorio ? "Pendências e ressalvas: " : "Observações: ") + r.getObservacao(), false, false);
            }
            paragrafo(doc, "", false, false);
            paragrafo(doc, "São Paulo, " + DATA.format(r.getDataRecebimento()) + ".", false, false);
            paragrafo(doc, "", false, false);
            for (String nome : r.getResponsaveis().split("[;\\n]")) {
                if (nome.isBlank()) {
                    continue;
                }
                paragrafo(doc, "", false, false);
                paragrafo(doc, "______________________________________________", false, true);
                paragrafo(doc, nome.trim(), false, true);
            }
            paragrafo(doc, "", false, false);
            paragrafo(doc, "______________________________________________", false, true);
            paragrafo(doc, "Representante da contratada", false, true);
            doc.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String moeda(BigDecimal v) {
        return v == null ? "-" : NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR")).format(v);
    }

    private static void campo(XWPFDocument doc, String rotulo, String valor) {
        XWPFParagraph p = doc.createParagraph();
        p.setSpacingAfter(60);
        XWPFRun a = p.createRun();
        a.setBold(true);
        a.setText(rotulo + ": ");
        p.createRun().setText(valor == null ? "-" : valor);
    }

    private static void paragrafo(XWPFDocument doc, String texto, boolean negrito, boolean centro) {
        XWPFParagraph p = doc.createParagraph();
        if (centro) {
            p.setAlignment(ParagraphAlignment.CENTER);
        } else {
            p.setAlignment(ParagraphAlignment.BOTH);
        }
        XWPFRun run = p.createRun();
        run.setBold(negrito);
        run.setText(texto);
    }
}

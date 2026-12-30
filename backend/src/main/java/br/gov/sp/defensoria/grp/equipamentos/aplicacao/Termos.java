package br.gov.sp.defensoria.grp.equipamentos.aplicacao;

import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.equipamentos.dominio.Aparelho;
import br.gov.sp.defensoria.grp.equipamentos.dominio.EntregaAparelho;
import br.gov.sp.defensoria.grp.unidades.UnidadesDaDefensoria;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.springframework.stereotype.Component;

/** Monta os termos de recebimento e de devolução com o modelo em vigor na data de cada um. */
@Component
class Termos {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final RegrasDoSistema regras;
    private final ListasDoSistema listas;
    private final UnidadesDaDefensoria unidades;

    Termos(RegrasDoSistema regras, ListasDoSistema listas, UnidadesDaDefensoria unidades) {
        this.regras = regras;
        this.listas = listas;
        this.unidades = unidades;
    }

    void refazerRecebimento(EntregaAparelho e) {
        e.guardarTermoRecebimento(texto(RegraSistema.EQUIPAMENTO_TERMO_RECEBIMENTO, e.getDataEntrega(), e));
    }

    /** O extravio não tem termo: a pessoa não devolveu nada. */
    void refazerDevolucao(EntregaAparelho e) {
        e.guardarTermoDevolucao(e.getDesfecho() == EntregaAparelho.Desfecho.DEVOLVIDO
                ? texto(RegraSistema.EQUIPAMENTO_TERMO_DEVOLUCAO, e.getDataDevolucao(), e) : null);
    }

    private String texto(RegraSistema modelo, LocalDate data, EntregaAparelho e) {
        Aparelho a = e.getAparelho();
        Map<String, String> d = new HashMap<>();
        d.put("responsavel", e.getResponsavel());
        d.put("matricula", e.getMatricula());
        d.put("cargo", e.getCargo());
        d.put("unidade", e.getUnidadeId() == null ? null : unidades.nomes().get(e.getUnidadeId()));
        d.put("data_entrega", data(e.getDataEntrega()));
        d.put("equipamento", a.getEspecie().nome());
        d.put("modelo", a.getModelo());
        d.put("imei", a.getImei2() == null ? a.getImei() : a.getImei() + " e " + a.getImei2());
        d.put("linha", linha(e.getLinha()));
        d.put("operadora", a.getOperadora() == null ? null : listas.nomes(ListaSistema.EQUIPAMENTO_OPERADORA).get(a.getOperadora()));
        d.put("patrimonio", a.getPatrimonio());
        d.put("contrato", a.getContrato());
        d.put("acessorios", e.getAcessorios());
        d.put("estado", e.getEstado());
        d.put("observacao", e.getObservacao());
        d.put("data_devolucao", data(e.getDataDevolucao()));
        d.put("recebedor", e.getRecebedor());
        d.put("acessorios_devolvidos", e.getAcessoriosDevolvidos());
        d.put("estado_devolucao", e.getEstadoDevolucao());
        d.put("observacao_devolucao", e.getObservacaoDevolucao());
        return modelo.modelo().preencher(regras.valor(modelo, data), d);
    }

    private static String data(LocalDate d) {
        return d == null ? null : d.format(DATA);
    }

    /** (11) 91234-5678; a linha só de dados, com mais algarismos, sai como está. */
    static String linha(String n) {
        return n == null ? null : n.replaceFirst("^(\\d{2})(\\d{4,5})(\\d{4})$", "($1) $2-$3");
    }

    /** O termo em Word: a primeira linha é o título. */
    static byte[] docx(String texto) {
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            boolean titulo = true;
            for (String linha : texto.split("\n", -1)) {
                XWPFParagraph p = doc.createParagraph();
                p.setAlignment(titulo ? ParagraphAlignment.CENTER : linha.length() > 90 ? ParagraphAlignment.BOTH : ParagraphAlignment.LEFT);
                p.setSpacingAfter(titulo ? 240 : 60);
                XWPFRun r = p.createRun();
                r.setFontFamily("Calibri");
                r.setFontSize(titulo ? 13 : 12);
                r.setBold(titulo);
                r.setText(linha);
                titulo = false;
            }
            doc.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}

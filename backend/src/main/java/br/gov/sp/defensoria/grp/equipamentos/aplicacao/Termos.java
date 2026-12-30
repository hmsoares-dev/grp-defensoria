package br.gov.sp.defensoria.grp.equipamentos.aplicacao;

import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.equipamentos.dominio.Aparelho;
import br.gov.sp.defensoria.grp.equipamentos.dominio.EntregaAparelho;
import br.gov.sp.defensoria.grp.equipamentos.dominio.EnvioTermo;
import br.gov.sp.defensoria.grp.equipamentos.dominio.VigenciaCampo;
import br.gov.sp.defensoria.grp.equipamentos.dominio.VigenciaTipo;
import br.gov.sp.defensoria.grp.unidades.UnidadesDaDefensoria;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.springframework.stereotype.Component;

/** Monta os termos de recebimento e de devolução com o modelo em vigor na data de cada um. */
@Component
public class Termos {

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
        VigenciaTipo tipo = a.getTipo().noDia(data);
        d.put("equipamento", tipo.nomeNaFrase());
        d.put("modelo", a.getModelo());
        d.put("imei", a.getImei2() == null ? a.getImei() : a.getImei() + " e " + a.getImei2());
        d.put("linha", linha(e.getLinha()));
        d.put("operadora", a.getOperadora() == null ? null : listas.nomes(ListaSistema.EQUIPAMENTO_OPERADORA).get(a.getOperadora()));
        d.put("patrimonio", a.getPatrimonio());
        d.put("campos", campos(a, data));
        d.put("contrato", a.getContrato());
        d.put("acessorios", e.getAcessorios());
        d.put("estado", e.getEstado());
        d.put("observacao", e.getObservacao());
        d.put("data_devolucao", data(e.getDataDevolucao()));
        d.put("recebedor", e.getRecebedor());
        d.put("acessorios_devolvidos", e.getAcessoriosDevolvidos());
        d.put("estado_devolucao", e.getEstadoDevolucao());
        d.put("observacao_devolucao", e.getObservacaoDevolucao());
        Set<String> naoSeAplica = new HashSet<>();
        if (!tipo.isUsaImei() && a.getImei() == null) {
            naoSeAplica.add("imei");
        }
        if (!tipo.isUsaLinha() && e.getLinha() == null) {
            naoSeAplica.addAll(List.of("linha", "operadora"));
        }
        return modelo.modelo().preencher(regras.valor(modelo, data), d, naoSeAplica);
    }

    /** "Nome: valor" dos campos próprios que vão no termo, um em cada linha. */
    private static String campos(Aparelho a, LocalDate data) {
        return a.getValores().entrySet().stream()
                .flatMap(v -> v.getKey().noTermo(data).map(r -> Map.entry(r, r.getNome() + ": " + v.getKey().exibir(v.getValue()))).stream())
                .sorted(Comparator.comparingInt((Map.Entry<VigenciaCampo, String> v) -> v.getKey().getOrdem()).thenComparing(Map.Entry::getValue))
                .map(Map.Entry::getValue).collect(Collectors.joining("\n"));
    }

    /**
     * Situação de um termo. A regra de onde ele é assinado é a da data do termo: mudá-la não reabre os antigos.
     * O número do SEI sempre vale como assinado.
     *
     * @param regra o que EQUIPAMENTO_ASSINATURA mandava na data do termo
     */
    public static Situacao situacao(EntregaAparelho e, EnvioTermo.Termo termo, String regra) {
        boolean sei = e.sei(termo) != null;
        EnvioTermo.Situacao envio = e.envio(termo).map(EnvioTermo::getSituacao).orElse(null);
        if (sei) {
            return envio == EnvioTermo.Situacao.ASSINADO ? Situacao.ASSINADO : Situacao.SEI;
        }
        if (envio == EnvioTermo.Situacao.ASSINADO) {
            return RegraSistema.ASSINATURA_GRP_E_SEI.equals(regra) ? Situacao.FALTA_SEI : Situacao.ASSINADO;
        }
        if (envio == EnvioTermo.Situacao.AGUARDANDO) {
            return Situacao.AGUARDANDO;
        }
        if (RegraSistema.ASSINATURA_SEI.equals(regra)) {
            return Situacao.FALTA_SEI;
        }
        return envio == EnvioTermo.Situacao.RECUSADO ? Situacao.RECUSADO : Situacao.A_ENVIAR;
    }

    /** Onde o termo está. ASSINADO é no GRP; SEI é o que tem o número informado. */
    public enum Situacao {
        A_ENVIAR, RECUSADO, AGUARDANDO, FALTA_SEI, ASSINADO, SEI;

        public boolean falta() {
            return this != ASSINADO && this != SEI;
        }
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

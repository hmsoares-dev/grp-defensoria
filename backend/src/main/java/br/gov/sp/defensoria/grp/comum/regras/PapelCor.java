package br.gov.sp.defensoria.grp.comum.regras;

import java.util.Set;

/** Onde cada cor de um tema é usada. A chave é o nome da cor no frontend (src/tema/temas.ts). */
public enum PapelCor {

    FUNDO("fundo", "Fundo das telas", "Fundo das telas, dos cartões e dos campos."),
    FUNDO_DESTAQUE("fundoCreme", "Fundo de destaque", "Menu lateral, avisos e áreas em destaque. No tema claro é o creme."),
    TEXTO("texto", "Texto", "Texto corrido e números."),
    TEXTO_SECUNDARIO("textoSecundario", "Texto secundário", "Explicações e legendas."),
    TEXTO_VERDE("textoVerde", "Links", "Links e textos em destaque."),
    PRIMARIO("primario", "Cor principal", "Títulos, botões e contorno de foco."),
    TEXTO_SOBRE_PRIMARIO("textoSobrePrimario", "Texto dos botões", "Texto sobre a cor principal e sobre a cor de alerta."),
    INTERFACE("interface", "Ícones e destaques", "Ícones, linhas de destaque e bordas de cartões. Não é usada em texto."),
    ALERTA("alerta", "Alerta", "Erros, atrasos, exclusões e avisos."),
    BORDA("borda", "Bordas", "Linhas que separam campos, cartões e tabelas.");

    private static final Set<PapelCor> FUNDOS = Set.of(FUNDO, FUNDO_DESTAQUE);

    private final String chave;
    private final String nome;
    private final String descricao;

    PapelCor(String chave, String nome, String descricao) {
        this.chave = chave;
        this.nome = nome;
        this.descricao = descricao;
    }

    public String chave() { return chave; }
    public String nome() { return nome; }
    public String descricao() { return descricao; }

    /** Contraste mínimo entre esta cor e a outra no tema; 0 se as duas não aparecem uma sobre a outra. */
    double contrasteMinimo(PapelCor outra, TemaTela tema) {
        double direto = minimoSobre(outra, tema);
        return direto > 0 ? direto : outra.minimoSobre(this, tema);
    }

    private double minimoSobre(PapelCor fundo, TemaTela tema) {
        return switch (this) {
            case TEXTO, TEXTO_SECUNDARIO, TEXTO_VERDE, PRIMARIO, ALERTA -> FUNDOS.contains(fundo) ? tema.contrasteTexto() : 0;
            case TEXTO_SOBRE_PRIMARIO -> fundo == PRIMARIO || fundo == ALERTA ? tema.contrasteTexto() : 0;
            case INTERFACE -> FUNDOS.contains(fundo) ? tema.contrasteElemento() : 0;
            // no escuro a borda é só um traço discreto; no alto contraste ela precisa aparecer
            case BORDA -> FUNDOS.contains(fundo) && tema == TemaTela.ALTO_CONTRASTE ? tema.contrasteElemento() : 0;
            case FUNDO, FUNDO_DESTAQUE -> 0;
        };
    }

    /** Contraste das WCAG entre duas cores #RRGGBB, de 1 (iguais) a 21 (preto e branco). */
    public static double contraste(String a, String b) {
        double la = luminancia(a);
        double lb = luminancia(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double luminancia(String cor) {
        int rgb = Integer.parseInt(cor.substring(1), 16);
        return 0.2126 * canal(rgb >> 16) + 0.7152 * canal(rgb >> 8) + 0.0722 * canal(rgb);
    }

    private static double canal(int valor) {
        double c = (valor & 0xFF) / 255.0;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
}

package br.gov.sp.defensoria.grp.comum;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

/**
 * Arquivo enviado pela tela, já conferido: só PDF, Word, Excel (ou os equivalentes do LibreOffice) e imagem, e com
 * o conteúdo do tipo que o nome diz. O tipo gravado é o que o GRP reconheceu, nunca o que o navegador informou:
 * uma página HTML guardada como anexo rodaria no navegador de quem a abrisse.
 */
public record ArquivoRecebido(String nome, String tipoConteudo, byte[] conteudo) {

    private static final String ACEITOS = "PDF, Word (.doc, .docx, .odt), Excel (.xls, .xlsx, .ods) ou imagem (.png, .jpg)";
    private static final int TAMANHO_NOME = 255;

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    /** Word e Excel antigos (OLE2). */
    private static final byte[] OFFICE_ANTIGO = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1};
    /** Word, Excel e LibreOffice atuais são um .zip com partes de nome conhecido. */
    private static final byte[] ZIP = {'P', 'K', 3, 4};

    private enum Tipo {
        PDF("application/pdf") {
            @Override
            boolean reconhece(byte[] c) {
                // a norma do PDF deixa haver alguns bytes antes do cabeçalho
                return contem(c, 1024, "%PDF-");
            }
        },
        IMAGEM_PNG("image/png") {
            @Override
            boolean reconhece(byte[] c) {
                return comecaCom(c, PNG);
            }
        },
        JPG("image/jpeg") {
            @Override
            boolean reconhece(byte[] c) {
                return comecaCom(c, JPEG);
            }
        },
        DOC("application/msword") {
            @Override
            boolean reconhece(byte[] c) {
                return comecaCom(c, OFFICE_ANTIGO);
            }
        },
        XLS("application/vnd.ms-excel") {
            @Override
            boolean reconhece(byte[] c) {
                return comecaCom(c, OFFICE_ANTIGO);
            }
        },
        DOCX("application/vnd.openxmlformats-officedocument.wordprocessingml.document") {
            @Override
            boolean reconhece(byte[] c) {
                return comecaCom(c, ZIP) && contem(c, c.length, "word/");
            }
        },
        XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") {
            @Override
            boolean reconhece(byte[] c) {
                return comecaCom(c, ZIP) && contem(c, c.length, "xl/");
            }
        },
        ODT("application/vnd.oasis.opendocument.text") {
            @Override
            boolean reconhece(byte[] c) {
                return comecaCom(c, ZIP) && contem(c, 200, tipoConteudo);
            }
        },
        ODS("application/vnd.oasis.opendocument.spreadsheet") {
            @Override
            boolean reconhece(byte[] c) {
                return comecaCom(c, ZIP) && contem(c, 200, tipoConteudo);
            }
        };

        final String tipoConteudo;

        Tipo(String tipoConteudo) {
            this.tipoConteudo = tipoConteudo;
        }

        abstract boolean reconhece(byte[] conteudo);

        static Tipo daExtensao(String nome) {
            int ponto = nome.lastIndexOf('.');
            String ext = ponto < 0 ? "" : nome.substring(ponto + 1).toLowerCase(Locale.ROOT);
            return switch (ext) {
                case "pdf" -> PDF;
                case "png" -> IMAGEM_PNG;
                case "jpg", "jpeg" -> JPG;
                case "doc" -> DOC;
                case "docx" -> DOCX;
                case "xls" -> XLS;
                case "xlsx" -> XLSX;
                case "odt" -> ODT;
                case "ods" -> ODS;
                default -> null;
            };
        }
    }

    /** Confere o arquivo e recusa, com explicação, o que não for de um tipo aceito. */
    public static ArquivoRecebido conferir(String nomeOriginal, byte[] conteudo) {
        if (conteudo == null || conteudo.length == 0) {
            throw new RegraNegocioException("O arquivo está vazio.");
        }
        String nome = limpar(nomeOriginal);
        Tipo tipo = Tipo.daExtensao(nome);
        if (tipo == null) {
            throw new RegraNegocioException("Tipo de arquivo não aceito. Envie " + ACEITOS + ".");
        }
        if (!tipo.reconhece(conteudo)) {
            throw new RegraNegocioException("O conteúdo do arquivo “" + nome + "” não corresponde à extensão dele. "
                    + "Abra o arquivo no programa de origem, salve de novo e envie. Aceitos: " + ACEITOS + ".");
        }
        return new ArquivoRecebido(nome, tipo.tipoConteudo, conteudo);
    }

    /** XML de nota fiscal, que quem chama já leu. Não está entre os tipos aceitos para abrir, então sempre é baixado. */
    public static ArquivoRecebido xml(String nomeOriginal, byte[] conteudo) {
        String nome = limpar(nomeOriginal);
        if (!nome.toLowerCase(Locale.ROOT).endsWith(".xml")) {
            throw new RegraNegocioException("O arquivo de dados da nota precisa ter a extensão .xml.");
        }
        return new ArquivoRecebido(nome, "application/xml", conteudo);
    }

    /** O tipo é um dos que o GRP aceita guardar? Arquivos antigos podem ter outro. */
    public static boolean tipoAceito(String tipoConteudo) {
        return Arrays.stream(Tipo.values()).anyMatch(t -> t.tipoConteudo.equals(tipoConteudo));
    }

    private static String limpar(String nome) {
        String limpo = nome == null ? "" : nome.replaceAll("[\\\\/]", "_").replaceAll("\\p{Cntrl}", "").trim();
        // corta o começo, para não perder a extensão
        return limpo.length() <= TAMANHO_NOME ? limpo : limpo.substring(limpo.length() - TAMANHO_NOME);
    }

    private static boolean comecaCom(byte[] c, byte[] inicio) {
        return c.length >= inicio.length && Arrays.equals(c, 0, inicio.length, inicio, 0, inicio.length);
    }

    /** Procura o texto nos primeiros bytes do arquivo. */
    private static boolean contem(byte[] c, int ate, String texto) {
        byte[] t = texto.getBytes(StandardCharsets.US_ASCII);
        int fim = Math.min(c.length, ate) - t.length;
        for (int i = 0; i <= fim; i++) {
            if (c[i] == t[0] && Arrays.equals(c, i, i + t.length, t, 0, t.length)) {
                return true;
            }
        }
        return false;
    }
}

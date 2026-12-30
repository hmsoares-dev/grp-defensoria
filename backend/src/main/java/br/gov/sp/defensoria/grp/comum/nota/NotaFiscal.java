package br.gov.sp.defensoria.grp.comum.nota;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * O que o XML ou o PDF de uma nota fiscal informa. O que não foi encontrado vem nulo.
 *
 * @param modelo nome do tipo de nota, para mostrar na tela
 * @param emissao dia da emissão, no horário de quem emitiu
 * @param valor valor total da NF-e ou valor dos serviços da NFS-e, antes das retenções
 * @param tomadorDocumento CNPJ ou CPF de quem comprou ou contratou
 * @param cancelada se o próprio arquivo diz que a nota foi cancelada (no PDF, também substituída)
 */
public record NotaFiscal(String modelo, String numero, LocalDate emissao, BigDecimal valor, String emitenteDocumento,
                         String emitenteNome, String tomadorDocumento, String tomadorNome, String chave, boolean cancelada) {

    /** Para quando nada foi lido. */
    public static NotaFiscal vazia() {
        return new NotaFiscal("Nota", null, null, null, null, null, null, null, null, false);
    }
}

package br.gov.sp.defensoria.grp.comum.copia;

import java.time.Instant;

/**
 * Uma cópia de segurança feita ou tentada.
 *
 * @param erro por que falhou; null quando a cópia está boa
 * @param erroSegunda por que não foi para a segunda pasta, com a principal feita
 * @param apagadaEm quando o GRP apagou o arquivo, por ter passado do prazo de guarda
 */
public record CopiaSeguranca(Long id, Instant iniciadaEm, Instant terminadaEm, boolean automatica, String solicitadaPor,
        String arquivo, Long tamanho, String sha256, String erro, String segundoArquivo, String erroSegunda,
        Instant apagadaEm) {

    public boolean boa() {
        return erro == null;
    }
}

package br.gov.sp.defensoria.grp.comum.auditoria;

import br.gov.sp.defensoria.grp.comum.acesso.Area;
import java.time.Instant;
import java.util.List;

/**
 * Um evento da trilha de auditoria.
 *
 * @param modulo módulo do GRP a que o registro pertence
 * @param objeto o que foi mexido, para leitura (Receita arrecadada, Contrato, Perfil...)
 * @param tabela tabela do banco do registro (esquema.tabela)
 * @param alteracoes campos que mudaram, com o valor antes e depois (na inclusão, só depois)
 */
public record EventoAuditoria(Instant ocorridoEm, String usuario, Area modulo, TipoEvento tipo, String objeto,
        String tabela, String registroId, String descricao, String motivo, List<Alteracao> alteracoes) {

    /** Um campo que mudou. */
    public record Alteracao(String campo, String antes, String depois) {
    }
}

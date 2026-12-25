package br.gov.sp.defensoria.grp.comum;

import br.gov.sp.defensoria.grp.comum.acesso.Area;

/** Regras do GRP que o Administrador Geral pode deixar passar, com justificativa. Veja {@link Liberacao}. */
public enum Trava {
    PAGAMENTO_SEM_ATESTE("Pagamento sem fatura atestada", Area.CONTRATOS),
    DOCUMENTO_COM_MOVIMENTO("Alteração de documento com reforço, anulação ou estorno", Area.CONTRATOS),
    EXCLUSAO_EM_CADEIA("Exclusão de documento junto com os que dependem dele", Area.CONTRATOS),
    EMPENHO_COM_NOTA("Mudança de unidade gestora ou de ano de empenho liquidado", Area.CONTRATOS),
    SALDO_DOTACAO("Empenho acima do saldo da dotação", Area.CONTRATOS),
    CONTRATO_ENCERRADO("Empenho ou aditivo em contrato ou despesa encerrados", Area.CONTRATOS),
    ATESTE_PAGO("Reabertura ou exclusão de ateste", Area.CONTRATOS),
    PROCESSO_DECIDIDO("Exclusão de processo sancionatório decidido", Area.CONTRATOS),
    EXCLUSAO_CONTRATO("Exclusão de contrato ou de despesa sem contrato", Area.CONTRATOS),
    MES_FECHADO("Lançamento em mês fechado", Area.RECEITA),
    RECEITA_ESTORNADA("Exclusão de receita estornada", Area.RECEITA),
    LOA_PUBLICADA("Alteração de LOA publicada", Area.ORCAMENTO),
    ALTERACAO_EFETIVADA("Reabertura de crédito ou remanejamento efetivado", Area.ORCAMENTO);

    private final String nome;
    private final Area area;

    Trava(String nome, Area area) {
        this.nome = nome;
        this.area = area;
    }

    public String nome() {
        return nome;
    }

    /** Módulo em que a liberação aparece no Painel de Auditoria. */
    public Area area() {
        return area;
    }
}

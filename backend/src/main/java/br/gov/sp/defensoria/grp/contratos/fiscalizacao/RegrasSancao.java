package br.gov.sp.defensoria.grp.contratos.fiscalizacao;

import br.gov.sp.defensoria.grp.comum.regras.DiasUteis;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

/** Prazos e limites do processo sancionatório, ajustáveis em Tabelas. Sempre pela data do fato, para o passado não mudar. */
@Component
class RegrasSancao {

    private final RegrasDoSistema regras;
    private final DiasUteis diasUteis;

    RegrasSancao(RegrasDoSistema regras, DiasUteis diasUteis) {
        this.regras = regras;
        this.diasUteis = diasUteis;
    }

    /** Fim do prazo em dias úteis contado de "inicio", com o prazo que valia nesse dia; null sem data de início. */
    LocalDate prazo(RegraSistema regra, LocalDate inicio) {
        return inicio == null ? null : diasUteis.somar(inicio, regras.inteiro(regra, inicio));
    }

    int inteiro(RegraSistema regra, LocalDate data) {
        return regras.inteiro(regra, data);
    }

    BigDecimal numero(RegraSistema regra, LocalDate data) {
        return regras.numero(regra, data);
    }
}

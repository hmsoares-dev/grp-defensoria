package br.gov.sp.defensoria.grp.frota.dominio;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.function.ToIntBiFunction;

/**
 * Atestados de utilização preenchidos pelas Unidades. Locação e aplicativo são mensais; o cartão combustível é
 * quinzenal: 1ª quinzena (dias 1 a 15), com prazo no mesmo mês, e 2ª quinzena (dia 16 ao fim do mês), com prazo no mês
 * seguinte. O dia do prazo é uma regra do sistema, pela data em que o período começa.
 */
public enum TipoAtestado {
    LOCACAO("Atestado de locação de veículo", Servico.LOCACAO),
    APLICATIVO("Atestado de serviço de transporte por aplicativo", Servico.APLICATIVO),
    COMBUSTIVEL("Atestado de cartão combustível", Servico.COMBUSTIVEL);

    private final String titulo;
    private final Servico servico;

    TipoAtestado(String titulo, Servico servico) {
        this.titulo = titulo;
        this.servico = servico;
    }

    public String titulo() {
        return titulo;
    }

    public Servico servico() {
        return servico;
    }

    public boolean quinzenal() {
        return this == COMBUSTIVEL;
    }

    /** Período de referência e prazo de envio de um atestado. */
    public record Competencia(int ano, int mes, int quinzena, LocalDate inicio, LocalDate fim, LocalDate prazo) {

        public String descricao() {
            String mesAno = NOMES_MES[mes - 1] + "/" + ano;
            return quinzena == 0 ? mesAno : quinzena + "ª quinzena de " + mesAno;
        }
    }

    static final String[] NOMES_MES = {"janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto",
        "setembro", "outubro", "novembro", "dezembro"};

    /** @param diaDoPrazo o número da regra na data em que o período começa */
    public Competencia competencia(int ano, int mes, Integer quinzena, ToIntBiFunction<RegraSistema, LocalDate> diaDoPrazo) {
        if (ano < 2000 || ano > 2100 || mes < 1 || mes > 12) {
            throw new RegraNegocioException("Informe o mês e o ano de referência.");
        }
        YearMonth ym = YearMonth.of(ano, mes);
        if (!quinzenal()) {
            if (quinzena != null && quinzena != 0) {
                throw new RegraNegocioException("Este atestado é mensal: não informe quinzena.");
            }
            RegraSistema regra = this == LOCACAO ? RegraSistema.FROTA_PRAZO_LOCACAO : RegraSistema.FROTA_PRAZO_APLICATIVO;
            return new Competencia(ano, mes, 0, ym.atDay(1), ym.atEndOfMonth(),
                    ym.plusMonths(1).atDay(diaDoPrazo.applyAsInt(regra, ym.atDay(1))));
        }
        if (quinzena == null || (quinzena != 1 && quinzena != 2)) {
            throw new RegraNegocioException("O atestado de cartão combustível é quinzenal: informe a 1ª ou a 2ª quinzena.");
        }
        return quinzena == 1
                ? new Competencia(ano, mes, 1, ym.atDay(1), ym.atDay(15),
                        ym.atDay(diaDoPrazo.applyAsInt(RegraSistema.FROTA_PRAZO_COMBUSTIVEL_1, ym.atDay(1))))
                : new Competencia(ano, mes, 2, ym.atDay(16), ym.atEndOfMonth(),
                        ym.plusMonths(1).atDay(diaDoPrazo.applyAsInt(RegraSistema.FROTA_PRAZO_COMBUSTIVEL_2, ym.atDay(16))));
    }
}

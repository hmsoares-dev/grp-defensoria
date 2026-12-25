package br.gov.sp.defensoria.grp.comum.regras;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Contagem de prazos em dias úteis (Lei 14.133/2021, art. 183: exclui o dia do começo e inclui o do vencimento;
 * se terminar em dia sem expediente, passa para o primeiro dia útil seguinte). Os feriados e pontos facultativos
 * ficam em Tabelas, Calendário ({@link DiaNaoUtil}).
 */
@Service
@Transactional
public class DiasUteis {

    private final DiaNaoUtilRepository dias;

    DiasUteis(DiaNaoUtilRepository dias) {
        this.dias = dias;
    }

    private static boolean util(LocalDate d, List<DiaNaoUtil> naoUteis) {
        return d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY
                && naoUteis.stream().noneMatch(n -> n.cai(d));
    }

    /** Data final do prazo de {@code quantos} dias úteis contado a partir de {@code inicio} (excluído). */
    @Transactional(readOnly = true)
    public LocalDate somar(LocalDate inicio, int quantos) {
        if (inicio == null) {
            return null;
        }
        List<DiaNaoUtil> naoUteis = dias.findAll();
        LocalDate d = inicio;
        int contados = 0;
        while (contados < quantos) {
            d = d.plusDays(1);
            if (util(d, naoUteis)) {
                contados++;
            }
        }
        return d;
    }

    // ---------- Cadastro ----------

    @Transactional(readOnly = true)
    List<DiaNaoUtil> cadastrados() {
        return dias.findAll();
    }

    /** Só vale de hoje em diante: os prazos que já terminaram não mudam. */
    DiaNaoUtil incluir(DiaNaoUtil.Dados d) {
        DiaNaoUtil novo = new DiaNaoUtil(d);
        if (novo.getInicio().isBefore(LocalDate.now())) {
            throw new RegraNegocioException("O dia só pode valer a partir de hoje: os prazos que já passaram não mudam.");
        }
        return dias.save(novo);
    }

    /** Deixa de valer em "aPartirDe"; o que já passou fica no histórico. */
    DiaNaoUtil encerrar(Long id, LocalDate aPartirDe, String motivo) {
        DiaNaoUtil d = dia(id);
        if (d.getFim() != null) {
            throw new RegraNegocioException("Este dia já tem data de fim.");
        }
        if (aPartirDe.isBefore(LocalDate.now())) {
            throw new RegraNegocioException("O fim só pode valer a partir de hoje: os prazos que já passaram não mudam.");
        }
        if (!aPartirDe.isAfter(d.getInicio())) {
            throw new RegraNegocioException("Este dia ainda não começou a valer nessa data. Se ele não deve valer, exclua-o.");
        }
        d.encerrar(aPartirDe.minusDays(1), motivo);
        return d;
    }

    /** Só o que ainda não começou a valer pode ser excluído. */
    void excluir(Long id) {
        DiaNaoUtil d = dia(id);
        if (!d.getInicio().isAfter(LocalDate.now())) {
            throw new RegraNegocioException("Este dia já valeu e fica no histórico. Informe a data de fim.");
        }
        dias.delete(d);
    }

    private DiaNaoUtil dia(Long id) {
        return dias.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Dia não encontrado."));
    }

    /** Domingo de Páscoa (algoritmo de Meeus/Jones/Butcher). */
    static LocalDate pascoa(int ano) {
        int a = ano % 19;
        int b = ano / 100;
        int c = ano % 100;
        int d = b / 4;
        int e = b % 4;
        int f = (b + 8) / 25;
        int g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4;
        int k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int mes = (h + l - 7 * m + 114) / 31;
        int dia = ((h + l - 7 * m + 114) % 31) + 1;
        return LocalDate.of(ano, mes, dia);
    }
}

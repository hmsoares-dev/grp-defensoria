package br.gov.sp.defensoria.grp.comum.regras;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consulta e muda as regras ajustáveis do GRP. */
@Service
@Transactional
public class RegrasDoSistema {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final VigenciaRegraRepository vigencias;

    RegrasDoSistema(VigenciaRegraRepository vigencias) {
        this.vigencias = vigencias;
    }

    /** O que a regra manda na data do fato. */
    @Transactional(readOnly = true)
    public String valor(RegraSistema regra, LocalDate data) {
        return vigencias.findFirstByRegraAndInicioLessThanEqualOrderByInicioDesc(regra, data)
                .map(VigenciaRegra::getValor).orElse(regra.padrao());
    }

    /** O número que a regra manda na data do fato. */
    @Transactional(readOnly = true)
    public BigDecimal numero(RegraSistema regra, LocalDate data) {
        return new BigDecimal(valor(regra, data));
    }

    @Transactional(readOnly = true)
    public int inteiro(RegraSistema regra, LocalDate data) {
        return numero(regra, data).intValueExact();
    }

    /** Recusa o arquivo maior que o limite do módulo na data de hoje ({@link RegraSistema.Unidade#MB}). */
    @Transactional(readOnly = true)
    public void conferirTamanho(RegraSistema limite, byte[] conteudo) {
        int mb = inteiro(limite, LocalDate.now());
        if (conteudo != null && conteudo.length > mb * 1024L * 1024L) {
            throw new RegraNegocioException("O arquivo passa de " + mb + " MB.");
        }
    }

    /** Passa a valer a partir de "inicio"; a que valia termina na véspera e fica no histórico. */
    VigenciaRegra mudar(RegraSistema regra, String informado, LocalDate inicio, String motivo) {
        String valor = regra.normalizar(informado);
        if (valor == null) {
            throw new RegraNegocioException(regra.numero() == null ? "Opção inválida para esta regra."
                    : "Informe um número de " + texto(regra.numero().minimo()) + " a " + texto(regra.numero().maximo())
                            + (regra.numero().casas() == 0 ? ", sem casas decimais." : ", com até 2 casas decimais."));
        }
        LocalDate hoje = LocalDate.now();
        if (inicio.isBefore(hoje)) {
            throw new RegraNegocioException("A nova regra só pode valer a partir de hoje: o que já foi lançado não muda.");
        }
        VigenciaRegra atual = vigencias.findFirstByRegraOrderByInicioDesc(regra).orElse(null);
        if (atual != null) {
            if (atual.getInicio().isAfter(hoje)) {
                throw new RegraNegocioException("Já existe uma mudança marcada para " + atual.getInicio().format(DATA)
                        + ". Cancele essa mudança antes de marcar outra.");
            }
            if (!inicio.isAfter(atual.getInicio())) {
                throw new RegraNegocioException("A regra atual começou em " + atual.getInicio().format(DATA)
                        + ". Escolha uma data depois dessa.");
            }
            if (atual.getValor().equals(valor)) {
                throw new RegraNegocioException("Esta já é a regra atual.");
            }
            exigirMinimoAteMaximo(regra, valor, inicio);
            atual.encerrar(inicio.minusDays(1));
            // grava o fim antes da nova linha: o banco só aceita uma vigência em aberto por regra
            vigencias.saveAndFlush(atual);
        }
        return vigencias.save(new VigenciaRegra(regra, valor, inicio, motivo.trim()));
    }

    private static String texto(BigDecimal v) {
        return NumberFormat.getInstance(Locale.of("pt", "BR")).format(v);
    }

    /** O mínimo não passa do máximo: nem no dia em que a mudança começa, nem depois de uma mudança já marcada na outra. */
    private void exigirMinimoAteMaximo(RegraSistema regra, String valor, LocalDate inicio) {
        BigDecimal novo = regra.numero() == null ? null : new BigDecimal(valor);
        for (RegraSistema outra : RegraSistema.values()) {
            boolean ehTeto = regra.teto() == outra;
            if (!ehTeto && outra.teto() != regra) {
                continue;
            }
            LocalDate ultima = vigencias.findFirstByRegraOrderByInicioDesc(outra).map(VigenciaRegra::getInicio).orElse(inicio);
            for (LocalDate dia : List.of(inicio, ultima.isAfter(inicio) ? ultima : inicio)) {
                BigDecimal v = numero(outra, dia);
                if (ehTeto ? novo.compareTo(v) > 0 : novo.compareTo(v) < 0) {
                    throw new RegraNegocioException("O valor não pode ficar " + (ehTeto ? "acima" : "abaixo") + " de " + texto(v)
                            + ", definido em “" + outra.nome() + "”. Mude antes essa outra regra.");
                }
            }
        }
    }

    /** Desiste de uma mudança que ainda não começou. A que já valeu nunca sai do histórico. */
    void cancelar(RegraSistema regra) {
        VigenciaRegra marcada = vigencias.findFirstByRegraOrderByInicioDesc(regra)
                .filter(v -> v.getInicio().isAfter(LocalDate.now()))
                .orElseThrow(() -> new RegraNegocioException("Não há mudança marcada para esta regra."));
        vigencias.delete(marcada);
        vigencias.flush();
        vigencias.findFirstByRegraOrderByInicioDesc(regra).ifPresent(VigenciaRegra::reabrir);
    }
}

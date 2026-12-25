package br.gov.sp.defensoria.grp.comum.regras;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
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

    /** Passa a valer a partir de "inicio"; a que valia termina na véspera e fica no histórico. */
    VigenciaRegra mudar(RegraSistema regra, String valor, LocalDate inicio, String motivo) {
        if (!regra.aceita(valor)) {
            throw new RegraNegocioException("Opção inválida para esta regra.");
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
            atual.encerrar(inicio.minusDays(1));
            // grava o fim antes da nova linha: o banco só aceita uma vigência em aberto por regra
            vigencias.saveAndFlush(atual);
        }
        return vigencias.save(new VigenciaRegra(regra, valor, inicio, motivo.trim()));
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

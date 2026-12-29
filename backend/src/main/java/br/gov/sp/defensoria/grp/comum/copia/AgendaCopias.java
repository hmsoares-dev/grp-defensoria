package br.gov.sp.defensoria.grp.comum.copia;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Olha a cada 5 minutos se está na hora da cópia. O horário é regra do sistema, por isso não fica fixo aqui. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty("grp.copia.ativa")
class AgendaCopias {

    private static final Logger LOG = LoggerFactory.getLogger(AgendaCopias.class);

    private final CopiasDeSeguranca copias;

    AgendaCopias(CopiasDeSeguranca copias) {
        this.copias = copias;
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 300_000)
    void verificar() {
        try {
            copias.fazerSeEstiverNaHora();
        } catch (RuntimeException e) {
            // banco fora do ar: nem dá para registrar a falha; tenta de novo em 5 minutos
            LOG.error("Não foi possível verificar a cópia de segurança", e);
        }
    }
}

package br.gov.sp.defensoria.grp.licitacoes.aplicacao;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.licitacoes.dominio.EnvioPncp;
import br.gov.sp.defensoria.grp.licitacoes.dominio.SituacaoEnvio;
import java.util.List;
import org.springframework.stereotype.Component;

/** Envios ao PNCP ainda sem resposta certa: enquanto houver um, o PCA ou processo não é reenviado nem reaberto. */
@Component
class EnviosEmAberto {

    private static final List<SituacaoEnvio> ABERTAS = List.of(SituacaoEnvio.ENVIANDO, SituacaoEnvio.INCERTO);

    private final EnvioPncpRepository envios;

    EnviosEmAberto(EnvioPncpRepository envios) {
        this.envios = envios;
    }

    void exigirNenhumDoPca(Long pcaId) {
        exigirNenhum(envios.findAllByPcaIdAndSituacaoIn(pcaId, ABERTAS));
    }

    void exigirNenhumDoProcesso(Long processoId) {
        exigirNenhum(envios.findAllByProcessoIdAndSituacaoIn(processoId, ABERTAS));
    }

    private static void exigirNenhum(List<EnvioPncp> abertos) {
        if (abertos.isEmpty()) {
            return;
        }
        EnvioPncp e = abertos.getFirst();
        throw new RegraNegocioException(e.aConferir()
                ? "O envio “" + e.getOperacao() + "” ficou sem confirmação do PNCP. Confira no portal se ele foi recebido e "
                        + "informe no histórico de envios (aba PNCP) antes de continuar."
                : "Há um envio ao PNCP em andamento. Aguarde alguns minutos e atualize a página.");
    }
}

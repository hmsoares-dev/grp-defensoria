package br.gov.sp.defensoria.grp.obras.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.obras.dominio.RegistroDiario;
import br.gov.sp.defensoria.grp.obras.dominio.RegistroDiario.Clima;
import br.gov.sp.defensoria.grp.obras.infra.RegistroDiarioRepository;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Diário de obra: um registro por dia. */
@Service
@Transactional
public class DiarioService {

    public record Dados(LocalDate data, Clima climaManha, Clima climaTarde, Integer trabalhadores, String atividades,
                       String ocorrencias, String responsavel) {
    }

    private final ObrasService obras;
    private final RegistroDiarioRepository registros;

    DiarioService(ObrasService obras, RegistroDiarioRepository registros) {
        this.obras = obras;
        this.registros = registros;
    }

    @Transactional(readOnly = true)
    public List<RegistroDiario> listar(Long obraId) {
        obras.obra(obraId);
        return registros.findByObraIdOrderByDataDesc(obraId);
    }

    public RegistroDiario incluir(Long obraId, Dados d) {
        obras.obra(obraId);
        RegistroDiario r = new RegistroDiario(obraId);
        preencher(r, d);
        return registros.save(r);
    }

    public RegistroDiario alterar(Long obraId, Long id, Dados d) {
        RegistroDiario r = registro(obraId, id);
        preencher(r, d);
        return r;
    }

    public void excluir(Long obraId, Long id) {
        registros.delete(registro(obraId, id));
    }

    private RegistroDiario registro(Long obraId, Long id) {
        return registros.findById(id).filter(r -> r.getObraId().equals(obraId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Registro do diário não encontrado."));
    }

    private void preencher(RegistroDiario r, Dados d) {
        if (d.data() != null) {
            registros.findByObraIdAndData(r.getObraId(), d.data())
                    .filter(outro -> !outro.getId().equals(r.getId()))
                    .ifPresent(outro -> {
                        throw new RegraNegocioException("Já há registro no diário para "
                                + DateTimeFormatter.ofPattern("dd/MM/yyyy").format(d.data())
                                + ". Altere o registro existente.");
                    });
        }
        r.alterar(d.data(), d.climaManha(), d.climaTarde(), d.trabalhadores(), d.atividades(), d.ocorrencias(),
                d.responsavel());
    }
}

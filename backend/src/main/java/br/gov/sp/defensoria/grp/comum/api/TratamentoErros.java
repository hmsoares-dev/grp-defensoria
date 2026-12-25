package br.gov.sp.defensoria.grp.comum.api;

import br.gov.sp.defensoria.grp.comum.ConfirmacaoNecessariaException;
import br.gov.sp.defensoria.grp.comum.EdicaoSimultaneaException;
import br.gov.sp.defensoria.grp.comum.LiberacaoNecessariaException;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Erros da API no formato Problem Details (RFC 9457), com mensagens em português. Cobre também os erros do
 * próprio Spring (corpo malformado, arquivo grande demais...) e os inesperados: sem isto, com o login ligado,
 * eles chegavam à tela como "acesso negado".
 */
@RestControllerAdvice
class TratamentoErros extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(TratamentoErros.class);

    @ExceptionHandler(RegraNegocioException.class)
    ProblemDetail regra(RegraNegocioException e) {
        return problema(HttpStatus.UNPROCESSABLE_CONTENT, "Regra de negócio", e.getMessage());
    }

    /** O Administrador Geral pode passar por cima: a tela pede a justificativa e repete o pedido. */
    @ExceptionHandler(LiberacaoNecessariaException.class)
    ProblemDetail liberacao(LiberacaoNecessariaException e) {
        ProblemDetail p = regra(e);
        p.setProperty("liberar", e.getTrava().name());
        p.setProperty("regra", e.getTrava().nome());
        p.setProperty("minimo", e.getMinimo());
        return p;
    }

    /** Parece engano, mas é permitido: a tela pergunta e, se for o caso, repete o pedido confirmado. */
    @ExceptionHandler(ConfirmacaoNecessariaException.class)
    ProblemDetail confirmacao(ConfirmacaoNecessariaException e) {
        ProblemDetail p = problema(HttpStatus.CONFLICT, "Confirmação necessária", e.getMessage());
        p.setProperty("confirmar", true);
        return p;
    }

    @ExceptionHandler(RecursoNaoEncontradoException.class)
    ProblemDetail naoEncontrado(RecursoNaoEncontradoException e) {
        return problema(HttpStatus.NOT_FOUND, "Não encontrado", e.getMessage());
    }

    /** A tela abriu uma versão antiga: ela avisa a pessoa, que decide se grava por cima (com a versão atual). */
    @ExceptionHandler(EdicaoSimultaneaException.class)
    ProblemDetail edicaoSimultanea(EdicaoSimultaneaException e) {
        ProblemDetail p = problema(HttpStatus.CONFLICT, "Registro alterado por outra pessoa", e.getMessage());
        p.setProperty("versaoAtual", e.getVersaoAtual());
        p.setProperty("alteradoPor", e.getAlteradoPor());
        p.setProperty("alteradoEm", e.getAlteradoEm());
        return p;
    }

    /**
     * Duas pessoas salvaram o mesmo registro no mesmo instante: vale a primeira. A tela repete o pedido e aí
     * recebe o aviso de edição simultânea, com quem alterou.
     */
    @ExceptionHandler(ConcurrencyFailureException.class)
    ProblemDetail conflito(ConcurrencyFailureException e) {
        ProblemDetail p = problema(HttpStatus.CONFLICT, "Registro alterado por outra pessoa",
                "Outra pessoa alterou este registro ao mesmo tempo. Atualize a página e faça a alteração de novo.");
        p.setProperty("repetir", true);
        return p;
    }

    /** O banco recusou a gravação: registro repetido, em uso, ou dado que as regras das tabelas não aceitam. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail integridade(DataIntegrityViolationException e) {
        String estado = NestedExceptionUtils.getMostSpecificCause(e) instanceof SQLException s ? s.getSQLState() : null;
        LOG.warn("Gravação recusada pelo banco (SQLState {})", estado, e);
        if ("23505".equals(estado)) {
            return problema(HttpStatus.CONFLICT, "Registro repetido", "Já existe um registro com estes dados.");
        }
        if ("23503".equals(estado)) {
            return problema(HttpStatus.CONFLICT, "Registro em uso",
                    "Este registro está ligado a outros, ou depende de um que não existe mais. Atualize a página e confira.");
        }
        return problema(HttpStatus.UNPROCESSABLE_CONTENT, "Dados não aceitos",
                "Algum dado está faltando ou fora do tamanho ou formato aceito. Confira o preenchimento.");
    }

    /** Erro inesperado: a pessoa vê um código, e o detalhe técnico fica só no log, com o mesmo código. */
    @ExceptionHandler(Exception.class)
    ProblemDetail inesperado(Exception e) throws Exception {
        if (e instanceof AccessDeniedException || e instanceof AuthenticationException) {
            // Quem responde 401 e 403 é o Spring Security
            throw e;
        }
        String codigo = UUID.randomUUID().toString().substring(0, 8);
        LOG.error("Erro inesperado {}", codigo, e);
        ProblemDetail p = problema(HttpStatus.INTERNAL_SERVER_ERROR, "Erro inesperado",
                "Ocorreu um erro inesperado no GRP. Tente de novo; se continuar, informe o código " + codigo + " à equipe de TI.");
        p.setProperty("codigo", codigo);
        return p;
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e, HttpHeaders cabecalhos,
            HttpStatusCode status, WebRequest requisicao) {
        Map<String, String> campos = e.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(f -> f.getField(), f -> String.valueOf(f.getDefaultMessage()), (a, b) -> a));
        ProblemDetail p = problema(HttpStatus.BAD_REQUEST, "Dados inválidos", "Há campos inválidos ou não preenchidos.");
        p.setProperty("campos", campos);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).headers(cabecalhos).body(p);
    }

    /** Demais erros do Spring: mantém o código HTTP e troca o texto em inglês por um em português. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception e, Object corpo, HttpHeaders cabecalhos,
            HttpStatusCode status, WebRequest requisicao) {
        if (status.is5xxServerError()) {
            LOG.error("Erro do servidor ao atender a requisição", e);
        }
        ProblemDetail p = switch (status.value()) {
            case 400 -> problema(status, "Pedido inválido", "O pedido tem dados em formato inválido. Confira o preenchimento.");
            case 404 -> problema(status, "Não encontrado", "Endereço não encontrado.");
            case 405 -> problema(status, "Operação não permitida", "Esta operação não existe neste endereço.");
            case 413 -> problema(status, "Arquivo grande demais", "O arquivo passa do tamanho máximo aceito pelo GRP.");
            case 415 -> problema(status, "Formato não aceito", "O formato enviado não é aceito.");
            default -> problema(status, "Erro", "Não foi possível atender o pedido (HTTP " + status.value() + ").");
        };
        return super.handleExceptionInternal(e, p, cabecalhos, status, requisicao);
    }

    private static ProblemDetail problema(HttpStatusCode status, String titulo, String detalhe) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(status, detalhe);
        p.setTitle(titulo);
        return p;
    }
}

package br.gov.sp.defensoria.grp.licitacoes.pncp;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.util.List;
import java.util.Map;

/**
 * Chamadas à API de integração do PNCP (Manual de Integração v2.6). A implementação real faz o login do
 * sistema integrador e guarda o token; os testes trocam por uma versão falsa.
 */
public interface ClientePncp {

    /** Parte de um envio multipart (o JSON da contratação e o arquivo do documento). */
    record Parte(String nome, String nomeArquivo, String tipoConteudo, byte[] conteudo) {
    }

    record Resposta(int status, String corpo, String location) {
        public boolean sucesso() {
            return status >= 200 && status < 300;
        }
    }

    /** A chamada não teve resposta. Diz se o PNCP pode tê-la recebido mesmo assim. */
    class FalhaDeComunicacao extends RegraNegocioException {
        private final boolean podeTerChegado;

        public FalhaDeComunicacao(String mensagem, boolean podeTerChegado) {
            super(mensagem);
            this.podeTerChegado = podeTerChegado;
        }

        public boolean podeTerChegado() {
            return podeTerChegado;
        }
    }

    /** Ambiente em uso: TREINAMENTO ou PRODUCAO. */
    String ambiente();

    /** Endereço base da API no ambiente (ex.: https://treina.pncp.gov.br/api/pncp). */
    String enderecoBase();

    /** Se há usuário do PNCP configurado (sem ele, só é possível ver a prévia do envio). */
    boolean configurado();

    /** Chamada autenticada com corpo JSON (ou sem corpo, se json for null). */
    Resposta json(String metodo, String caminho, String json);

    /** Chamada autenticada multipart, com cabeçalhos extras (Titulo-Documento, Tipo-Documento-Id). */
    Resposta multipart(String caminho, List<Parte> partes, Map<String, String> cabecalhos);

    /** Consulta pública (tabelas de domínio), sem login. */
    Resposta consultar(String caminho);
}

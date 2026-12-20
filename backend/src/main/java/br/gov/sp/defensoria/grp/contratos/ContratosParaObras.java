package br.gov.sp.defensoria.grp.contratos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * O que o módulo de Contratos oferece ao módulo de Obras: os dados do contrato (o "Ajuste" do Audesp),
 * a contratada e os empenhos. A obra não repete esses dados, só aponta para o contrato.
 */
public interface ContratosParaObras {

    /** Fornecedor do contrato ou credor do empenho. tipoPessoa: JURIDICA ou FISICA. */
    record Pessoa(String tipoPessoa, String documento, String nome) {
    }

    record Contrato(Long id, Long unidadeGestoraId, String unidadeGestoraCodigo, String unidadeGestoraNome,
                    Integer audespMunicipio, Integer audespEntidade, int numero, int ano, String processo,
                    String situacao, String objeto, String formaContratacao, String numeroLicitacao,
                    BigDecimal valorOriginal, BigDecimal valorAtual, LocalDate dataAssinatura,
                    LocalDate dataInicioVigencia, LocalDate dataFinal, LocalDate dataFinalAtual,
                    Long naturezaDespesaId, List<Pessoa> fornecedores) {

        /** Número/ano como aparece nas telas, ex.: 12/2026. */
        public String numeroAno() {
            return numero + "/" + ano;
        }
    }

    /** Empenho do contrato; a natureza da despesa vem da dotação (módulo de Orçamento). */
    record Empenho(Long id, int ano, String numero, LocalDate dataEmissao, BigDecimal valor, Long dotacaoId,
                   Pessoa credor) {
    }

    /**
     * Termo aditivo do contrato (só a espécie ADITIVO: reajuste por apostila não vai ao TCE-SP).
     * valor: com sinal (negativo é supressão). dataFinal: nova data final, se o aditivo prorroga.
     */
    record Aditivo(Long id, String nome, String tipo, BigDecimal valor, LocalDate dataAssinatura,
                   LocalDate dataInicioVigencia, LocalDate dataFinal, String observacao) {
    }

    Optional<Contrato> contrato(Long id);

    List<Contrato> contratos(Collection<Long> ids);

    /** Contratos para escolher ao cadastrar uma obra (por número, processo, objeto ou fornecedor). */
    List<Contrato> pesquisar(String texto);

    List<Empenho> empenhos(Long contratoId);

    /** Termos aditivos do contrato, na ordem em que foram assinados. */
    List<Aditivo> aditivos(Long contratoId);
}

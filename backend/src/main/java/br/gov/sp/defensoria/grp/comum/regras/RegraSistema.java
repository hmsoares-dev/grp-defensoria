package br.gov.sp.defensoria.grp.comum.regras;

import br.gov.sp.defensoria.grp.comum.Trava;
import br.gov.sp.defensoria.grp.comum.acesso.Area;
import java.math.BigDecimal;
import java.util.List;

/**
 * Regras que o Administrador muda em Tabelas, sem alterar o código. Cada mudança vale a partir de uma data e a
 * anterior fica no histórico ({@link VigenciaRegra}).
 * <p>
 * Regra nova: um item aqui (a primeira opção é a que vale se nada foi definido) e a vigência inicial numa migração.
 * Quem aplica a regra pergunta a {@link RegrasDoSistema#valor} com a data do fato, nunca com a data de hoje, e guarda
 * no próprio registro o resultado, para que uma mudança futura não altere o que já foi feito.
 * <p>
 * A regra é de escolher uma opção ou de informar um número ({@link Numero}), com mínimo, máximo e unidade.
 */
public enum RegraSistema {

    RECEITA_RESTITUICAO_ANO_ANTERIOR(Area.RECEITA, "Restituição de receita de ano anterior",
            "Em que ano conta a restituição (ou devolução ao Tesouro) feita em ano diferente do da receita.",
            Opcoes.ANO_ANTERIOR),
    RECEITA_DEDUCAO_ANO_ANTERIOR(Area.RECEITA, "Dedução de receita de ano anterior",
            "Em que ano conta a dedução feita em ano diferente do da receita.", Opcoes.ANO_ANTERIOR),
    RECEITA_ESTORNO_ANO_ANTERIOR(Area.RECEITA, "Estorno de receita de ano anterior",
            "Em que ano conta o estorno feito em ano diferente do da receita.", Opcoes.ANO_ANTERIOR.subList(0, 2)),

    DESPESA_ATESTE_ANTES_DA_LIQUIDACAO(Area.CONTRATOS, "Ateste antes da liquidação",
            "Ordem da despesa: empenho, ateste, liquidação e pagamento. Vale para contratos e despesas sem contrato, pela data da nota de lançamento.",
            Opcoes.ATESTE_LIQUIDACAO),
    CONTRATO_ACRESCIMO_MAXIMO(Area.CONTRATOS, "Limite de acréscimo em aditivos",
            "Soma dos acréscimos sobre o valor original do contrato (Lei 14.133/2021, art. 125). Acima disso o GRP avisa.",
            Numero.percentual("25", "0", "100")),
    CONTRATO_ACRESCIMO_MAXIMO_REFORMA(Area.CONTRATOS, "Limite de acréscimo em contrato de reforma",
            "O mesmo limite, para os contratos marcados como reforma de edifício ou de equipamento (art. 125).",
            Numero.percentual("50", "0", "100")),
    CONTRATO_GARANTIA_MAXIMA(Area.CONTRATOS, "Garantia do contrato: percentual comum",
            "Garantia acima deste percentual do valor do contrato precisa de justificativa (art. 98). O GRP avisa.",
            Numero.percentual("5", "0", "100")),
    CONTRATO_GARANTIA_MAXIMA_JUSTIFICADA(Area.CONTRATOS, "Garantia do contrato: percentual máximo, com justificativa",
            "Garantia acima deste percentual passa do limite para contratos de maior complexidade ou risco (art. 98). O GRP avisa.",
            Numero.percentual("10", "0", "100")),
    SANCAO_PRAZO_DEFESA(Area.CONTRATOS, "Prazo de defesa no processo sancionatório",
            "Contado da notificação da contratada (arts. 157 e 158).", Numero.inteiro("15", "1", "120", Unidade.DIAS_UTEIS)),
    SANCAO_PRAZO_RECURSO(Area.CONTRATOS, "Prazo de recurso no processo sancionatório",
            "Contado da intimação da decisão (art. 166).", Numero.inteiro("15", "1", "120", Unidade.DIAS_UTEIS)),
    SANCAO_PRAZO_REGISTRO(Area.CONTRATOS, "Prazo para registrar a sanção no CEIS/CNEP",
            "Contado da decisão que aplicou a sanção (art. 161).", Numero.inteiro("15", "1", "120", Unidade.DIAS_UTEIS)),
    SANCAO_MULTA_MINIMA(Area.CONTRATOS, "Multa: percentual mínimo",
            "Sobre o valor original do contrato (art. 156, § 3º). Abaixo disso o GRP avisa.", Numero.percentual("0.5", "0", "100")),
    SANCAO_MULTA_MAXIMA(Area.CONTRATOS, "Multa: percentual máximo",
            "Sobre o valor original do contrato (art. 156, § 3º). Acima disso o GRP avisa.", Numero.percentual("30", "0", "100")),
    SANCAO_IMPEDIMENTO_MAXIMO(Area.CONTRATOS, "Impedimento de licitar e contratar: prazo máximo",
            "Acima disso o GRP não aceita a sanção (art. 156, § 4º).", Numero.inteiro("36", "1", "240", Unidade.MESES)),
    SANCAO_INIDONEIDADE_MINIMA(Area.CONTRATOS, "Declaração de inidoneidade: prazo mínimo",
            "Abaixo disso o GRP não aceita a sanção (art. 156, § 5º).", Numero.inteiro("36", "1", "240", Unidade.MESES)),
    SANCAO_INIDONEIDADE_MAXIMA(Area.CONTRATOS, "Declaração de inidoneidade: prazo máximo",
            "Acima disso o GRP não aceita a sanção (art. 156, § 5º).", Numero.inteiro("72", "1", "240", Unidade.MESES)),

    LICITACAO_MINIMO_PRECOS(Area.LICITACOES, "Mínimo de preços na pesquisa",
            "Com menos preços válidos que isso, o item pede justificativa (IN SEGES 65/2021, art. 6º, § 5º).",
            Numero.inteiro("3", "1", "20", Unidade.PRECOS)),
    LICITACAO_VALIDADE_PAINEL_PRECOS(Area.LICITACOES, "Validade do preço: painel de preços",
            "Preço mais antigo que isso gera aviso (IN SEGES 65/2021, art. 5º).", Numero.inteiro("12", "1", "60", Unidade.MESES)),
    LICITACAO_VALIDADE_CONTRATACAO_SIMILAR(Area.LICITACOES, "Validade do preço: contratação similar",
            "Preço mais antigo que isso gera aviso (IN SEGES 65/2021, art. 5º).", Numero.inteiro("12", "1", "60", Unidade.MESES)),
    LICITACAO_VALIDADE_MIDIA_ESPECIALIZADA(Area.LICITACOES, "Validade do preço: mídia especializada e sites",
            "Preço mais antigo que isso gera aviso (IN SEGES 65/2021, art. 5º).", Numero.inteiro("6", "1", "60", Unidade.MESES)),
    LICITACAO_VALIDADE_FORNECEDOR(Area.LICITACOES, "Validade do preço: cotação com fornecedor",
            "Preço mais antigo que isso gera aviso (IN SEGES 65/2021, art. 5º).", Numero.inteiro("6", "1", "60", Unidade.MESES)),
    LICITACAO_VALIDADE_NOTA_FISCAL(Area.LICITACOES, "Validade do preço: nota fiscal eletrônica",
            "Preço mais antigo que isso gera aviso (IN SEGES 65/2021, art. 5º).", Numero.inteiro("12", "1", "60", Unidade.MESES)),
    LICITACAO_DISPENSA_OBRAS(Area.LICITACOES, "Dispensa por valor: obras e serviços de engenharia",
            "Limite do art. 75, I, atualizado todo ano por decreto federal. Acima disso o GRP avisa na fase preparatória.",
            Numero.reais("130984.20")),
    LICITACAO_DISPENSA_COMPRAS(Area.LICITACOES, "Dispensa por valor: compras e outros serviços",
            "Limite do art. 75, II, atualizado todo ano por decreto federal. Acima disso o GRP avisa na fase preparatória.",
            Numero.reais("65492.11")),

    OBRA_FARO_VALOR(Area.OBRAS, "FARO: valor do contrato que obriga o envio",
            "Contrato acima deste valor precisa enviar a planilha orçamentária ao TCE-SP (Comunicado GP 10/2022).",
            Numero.reais("2000000")),
    OBRA_FARO_PRAZO(Area.OBRAS, "FARO: prazo de envio",
            "Contado do envio do Ajuste ao Audesp.", Numero.inteiro("10", "1", "120", Unidade.DIAS_CORRIDOS)),
    OBRA_RECEBIMENTO_PROVISORIO(Area.OBRAS, "Recebimento provisório: prazo usual",
            "Contado da comunicação do término. Depois disso o GRP avisa; vale o que o contrato disser.",
            Numero.inteiro("15", "1", "365", Unidade.DIAS_CORRIDOS)),
    OBRA_RECEBIMENTO_DEFINITIVO(Area.OBRAS, "Recebimento definitivo: prazo sugerido",
            "Contado do recebimento provisório. A pessoa pode informar outro prazo, conforme o contrato.",
            Numero.inteiro("90", "1", "730", Unidade.DIAS_CORRIDOS)),
    OBRA_GARANTIA_MINIMA(Area.OBRAS, "Garantia mínima da obra",
            "Solidez e segurança da obra depois do recebimento definitivo (Lei 14.133/2021, art. 140, § 6º).",
            Numero.inteiro("5", "1", "30", Unidade.ANOS)),

    GERAL_JUSTIFICATIVA_MINIMA(Opcoes.GRUPO_GERAL, "Tamanho mínimo da justificativa",
            "Quantas letras, no mínimo, o Administrador Geral escreve para liberar uma regra.", Opcoes.JUSTIFICATIVA),
    GERAL_PAGAMENTO_SEM_ATESTE(Trava.PAGAMENTO_SEM_ATESTE),
    GERAL_LIQUIDACAO_SEM_ATESTE(Trava.LIQUIDACAO_SEM_ATESTE),
    GERAL_DOCUMENTO_COM_MOVIMENTO(Trava.DOCUMENTO_COM_MOVIMENTO),
    GERAL_EXCLUSAO_EM_CADEIA(Trava.EXCLUSAO_EM_CADEIA),
    GERAL_EMPENHO_COM_NOTA(Trava.EMPENHO_COM_NOTA),
    GERAL_SALDO_DOTACAO(Trava.SALDO_DOTACAO),
    GERAL_CONTRATO_ENCERRADO(Trava.CONTRATO_ENCERRADO),
    GERAL_ATESTE_PAGO(Trava.ATESTE_PAGO),
    GERAL_PROCESSO_DECIDIDO(Trava.PROCESSO_DECIDIDO),
    GERAL_EXCLUSAO_CONTRATO(Trava.EXCLUSAO_CONTRATO),
    GERAL_MES_FECHADO(Trava.MES_FECHADO),
    GERAL_RECEITA_ESTORNADA(Trava.RECEITA_ESTORNADA),
    GERAL_RECEITA_LANCADA(Trava.RECEITA_LANCADA),
    GERAL_EXCLUSAO_PREVISAO(Trava.EXCLUSAO_PREVISAO),
    GERAL_LOA_PUBLICADA(Trava.LOA_PUBLICADA),
    GERAL_ALTERACAO_EFETIVADA(Trava.ALTERACAO_EFETIVADA),
    GERAL_LICITACAO_ENCERRADA(Trava.LICITACAO_ENCERRADA),
    GERAL_LICITACAO_FORA_DA_PREPARATORIA(Trava.LICITACAO_FORA_DA_PREPARATORIA),
    GERAL_EXCLUSAO_LICITACAO(Trava.EXCLUSAO_LICITACAO),
    GERAL_PNCP_PUBLICADO(Trava.PNCP_PUBLICADO);

    /** @param explicacao o que acontece na prática, para quem vai escolher */
    public record Opcao(String valor, String nome, String explicacao) {
    }

    public enum Unidade {
        PERCENTUAL("%"), DIAS_UTEIS("dias úteis"), DIAS_CORRIDOS("dias corridos"), MESES("meses"), ANOS("anos"),
        REAIS("R$"), PRECOS("preços");

        private final String texto;

        Unidade(String texto) {
            this.texto = texto;
        }

        public String texto() {
            return texto;
        }
    }

    /** Regra em que o Administrador informa um número. @param casas casas decimais aceitas */
    public record Numero(BigDecimal padrao, BigDecimal minimo, BigDecimal maximo, int casas, Unidade unidade) {

        static Numero inteiro(String padrao, String minimo, String maximo, Unidade unidade) {
            return new Numero(new BigDecimal(padrao), new BigDecimal(minimo), new BigDecimal(maximo), 0, unidade);
        }

        static Numero percentual(String padrao, String minimo, String maximo) {
            return new Numero(new BigDecimal(padrao), new BigDecimal(minimo), new BigDecimal(maximo), 2, Unidade.PERCENTUAL);
        }

        static Numero reais(String padrao) {
            return new Numero(new BigDecimal(padrao), new BigDecimal("0.01"), new BigDecimal("9999999999.99"), 2, Unidade.REAIS);
        }

        /** O número como fica gravado (sem zeros à direita), ou null se está fora do que a regra aceita. */
        String normalizar(String valor) {
            try {
                BigDecimal v = new BigDecimal(valor.trim()).stripTrailingZeros();
                return v.scale() > casas || v.compareTo(minimo) < 0 || v.compareTo(maximo) > 0 ? null : v.toPlainString();
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    private static final class Opcoes {
        static final List<Opcao> ANO_ANTERIOR = List.of(
                new Opcao("ANO_DO_LANCAMENTO", "Diminui a receita do ano em que foi feito o lançamento",
                        "O ano anterior não muda. O valor sai no mês do próprio lançamento."),
                new Opcao("ANO_DA_RECEITA", "Diminui a receita do ano em que o dinheiro entrou",
                        "O valor sai em dezembro do ano da receita. Esse mês precisa estar aberto."),
                new Opcao("NAO_DIMINUI", "Não diminui a receita de nenhum ano",
                        "O lançamento fica registrado, mas não entra nos totais nem no Previsto x realizado. "
                                + "Serve para quando o valor é pago como despesa."));
        static final List<Opcao> ATESTE_LIQUIDACAO = List.of(
                new Opcao(RegraSistema.EXIGE, "A liquidação exige a fatura atestada",
                        "A nota de lançamento só é registrada depois do ateste e até o valor atestado."),
                new Opcao(RegraSistema.NAO_EXIGE, "A liquidação pode vir antes do ateste",
                        "A nota de lançamento não pede a fatura. O pagamento continua exigindo o ateste."));
        static final String GRUPO_GERAL = "Administrador Geral";
        static final List<Opcao> JUSTIFICATIVA = List.of(
                new Opcao("10", "10 letras", "Aceita uma justificativa curta."),
                new Opcao("20", "20 letras", "Pede pelo menos uma frase curta."),
                new Opcao("50", "50 letras", "Pede uma frase completa."),
                new Opcao("100", "100 letras", "Pede uma explicação detalhada."));
        static final List<Opcao> LIBERACAO = List.of(
                new Opcao(RegraSistema.PERMITE, "O Administrador Geral pode liberar", "Ele justifica, e a liberação fica na Auditoria."),
                new Opcao(RegraSistema.NAO_PERMITE, "Ninguém pode liberar", "A regra vale também para o Administrador Geral."));
    }

    public static final String EXIGE = "EXIGE";
    public static final String NAO_EXIGE = "NAO_EXIGE";
    public static final String PERMITE = "PERMITE";
    public static final String NAO_PERMITE = "NAO_PERMITE";

    private final String grupo;
    private final String nome;
    private final String descricao;
    private final List<Opcao> opcoes;
    private final Numero numero;

    RegraSistema(Area modulo, String nome, String descricao, List<Opcao> opcoes) {
        this(modulo.nome(), nome, descricao, opcoes);
    }

    RegraSistema(Area modulo, String nome, String descricao, Numero numero) {
        this(modulo.nome(), nome, descricao, List.of(), numero);
    }

    /** Se o Administrador Geral pode liberar a trava. Cada {@link Trava} tem a sua, com o mesmo nome. */
    RegraSistema(Trava trava) {
        this(Opcoes.GRUPO_GERAL, trava.nome(), "Módulo " + trava.area().nome() + ".", Opcoes.LIBERACAO);
    }

    RegraSistema(String grupo, String nome, String descricao, List<Opcao> opcoes) {
        this(grupo, nome, descricao, opcoes, null);
    }

    RegraSistema(String grupo, String nome, String descricao, List<Opcao> opcoes, Numero numero) {
        this.numero = numero;
        this.grupo = grupo;
        this.nome = nome;
        this.descricao = descricao;
        this.opcoes = opcoes;
    }

    public static RegraSistema daTrava(Trava trava) {
        return valueOf("GERAL_" + trava.name());
    }

    /** Título em que a regra aparece na tela. */
    public String grupo() { return grupo; }
    public String nome() { return nome; }
    public String descricao() { return descricao; }
    public List<Opcao> opcoes() { return opcoes; }

    /** Mínimo, máximo e unidade; null na regra de escolher opção. */
    public Numero numero() { return numero; }

    public String padrao() {
        return numero == null ? opcoes.getFirst().valor() : numero.padrao().stripTrailingZeros().toPlainString();
    }

    /** O valor como fica gravado, ou null se a regra não o aceita. */
    public String normalizar(String valor) {
        if (numero != null) {
            return numero.normalizar(valor);
        }
        return opcoes.stream().map(Opcao::valor).filter(v -> v.equals(valor)).findFirst().orElse(null);
    }

    /** A regra que não pode ficar abaixo desta (o máximo de um mínimo), ou null. */
    RegraSistema teto() {
        return switch (this) {
            case CONTRATO_GARANTIA_MAXIMA -> CONTRATO_GARANTIA_MAXIMA_JUSTIFICADA;
            case SANCAO_MULTA_MINIMA -> SANCAO_MULTA_MAXIMA;
            case SANCAO_INIDONEIDADE_MINIMA -> SANCAO_INIDONEIDADE_MAXIMA;
            default -> null;
        };
    }
}

package br.gov.sp.defensoria.grp.comum.regras;

import br.gov.sp.defensoria.grp.comum.Trava;
import br.gov.sp.defensoria.grp.comum.acesso.Area;
import java.math.BigDecimal;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * Regras que o Administrador muda em Tabelas, sem alterar o código. Cada mudança vale a partir de uma data e a
 * anterior fica no histórico ({@link VigenciaRegra}).
 * <p>
 * Regra nova: um item aqui (a primeira opção é a que vale se nada foi definido) e a vigência inicial numa migração.
 * Quem aplica a regra pergunta a {@link RegrasDoSistema#valor} com a data do fato, nunca com a data de hoje, e guarda
 * no próprio registro o resultado, para que uma mudança futura não altere o que já foi feito.
 * <p>
 * A regra é de escolher uma opção, de informar um número ({@link Numero}), com mínimo, máximo e unidade, de escolher
 * uma cor ({@link Cor}), com contraste mínimo em relação às outras cores do tema, de informar uma pasta ({@link Texto})
 * ou de escrever o texto de um documento ({@link ModeloTexto}).
 */
public enum RegraSistema {

    RECEITA_RESTITUICAO_ANO_ANTERIOR(Area.RECEITA, "Restituição de receita de ano anterior",
            "Em que ano conta a restituição (ou devolução ao Tesouro) feita em ano diferente do da receita.",
            Opcoes.ANO_ANTERIOR),
    RECEITA_DEDUCAO_ANO_ANTERIOR(Area.RECEITA, "Dedução de receita de ano anterior",
            "Em que ano conta a dedução feita em ano diferente do da receita.", Opcoes.ANO_ANTERIOR),
    RECEITA_ESTORNO_ANO_ANTERIOR(Area.RECEITA, "Estorno de receita de ano anterior",
            "Em que ano conta o estorno feito em ano diferente do da receita.", Opcoes.ANO_ANTERIOR.subList(0, 2)),

    ORCAMENTO_TROCA_DE_FONTE(Area.ORCAMENTO, "Troca de fonte de recurso em créditos e remanejamentos",
            "O que acontece ao efetivar uma alteração em que o valor sai de uma fonte e entra em outra.", Opcoes.TROCA_DE_FONTE),
    ARQUIVO_ORCAMENTO(Area.ORCAMENTO, "Tamanho máximo dos arquivos",
            "Vale para os arquivos da LOA, da POS e da PLOA. O servidor aceita até 60 MB.", Numero.inteiro("60", "1", "60", Unidade.MB)),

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
    CONTRATO_AVISO_VENCIMENTO_1(Area.CONTRATOS, "Aviso de vencimento: vermelho",
            "Até quantos dias antes do vencimento o contrato aparece em vermelho.",
            Numero.inteiro("30", "1", "1095", Unidade.DIAS)),
    CONTRATO_AVISO_VENCIMENTO_2(Area.CONTRATOS, "Aviso de vencimento: laranja",
            "Depois do vermelho, até quantos dias antes fica em laranja. Para usar menos cores, repita o número da faixa anterior.",
            Numero.inteiro("75", "1", "1095", Unidade.DIAS)),
    CONTRATO_AVISO_VENCIMENTO_3(Area.CONTRATOS, "Aviso de vencimento: verde",
            "Depois do laranja, até quantos dias antes fica em verde.",
            Numero.inteiro("120", "1", "1095", Unidade.DIAS)),
    CONTRATO_AVISO_VENCIMENTO_4(Area.CONTRATOS, "Aviso de vencimento: cinza",
            "Depois do verde, até quantos dias antes fica em cinza. Antes disso não há aviso, nem na Tela inicial.",
            Numero.inteiro("150", "1", "1095", Unidade.DIAS)),
    GARANTIA_AVISO_VENCIMENTO_1(Area.CONTRATOS, "Garantia do contrato, aviso de vencimento: vermelho",
            "Até quantos dias antes do vencimento a garantia aparece em vermelho.",
            Numero.inteiro("30", "1", "1095", Unidade.DIAS)),
    GARANTIA_AVISO_VENCIMENTO_2(Area.CONTRATOS, "Garantia do contrato, aviso de vencimento: laranja",
            "Depois do vermelho, até quantos dias antes fica em laranja. Para usar menos cores, repita o número da faixa anterior.",
            Numero.inteiro("75", "1", "1095", Unidade.DIAS)),
    GARANTIA_AVISO_VENCIMENTO_3(Area.CONTRATOS, "Garantia do contrato, aviso de vencimento: verde",
            "Depois do laranja, até quantos dias antes fica em verde.",
            Numero.inteiro("120", "1", "1095", Unidade.DIAS)),
    GARANTIA_AVISO_VENCIMENTO_4(Area.CONTRATOS, "Garantia do contrato, aviso de vencimento: cinza",
            "Depois do verde, até quantos dias antes fica em cinza. Antes disso não há aviso, nem na Tela inicial.",
            Numero.inteiro("150", "1", "1095", Unidade.DIAS)),
    ARQUIVO_CONTRATOS(Area.CONTRATOS, "Tamanho máximo dos arquivos",
            "Arquivo maior que isso não é aceito. O servidor aceita até 60 MB.", Numero.inteiro("20", "1", "60", Unidade.MB)),

    UNIDADE_REGIONAL(Area.UNIDADES, "Regional no cadastro da Unidade",
            "Se a Unidade só pode ser gravada com a Regional. A que fica dentro de outra Unidade usa a Regional dela.", Opcoes.REGIONAL_DA_UNIDADE),
    UNIDADE_ENDERECO(Area.UNIDADES, "Endereço completo no cadastro da Unidade",
            "Se a Unidade só pode ser gravada com CEP, logradouro, número, bairro e município.", Opcoes.ENDERECO_DA_UNIDADE),

    PORTAL_CONSULTA_PAGAMENTOS(Area.PORTAL, "Consulta de pagamentos pelo fornecedor",
            "Libera, para todos os fornecedores com acesso ao portal, a tela em que cada um vê os próprios pagamentos.",
            Opcoes.CONSULTA_PAGAMENTOS),
    PORTAL_DOCUMENTOS(Area.PORTAL, "Aviso dos documentos que faltam",
            "O portal avisa o fornecedor do que falta em cada contrato e mês. O aviso não impede enviar a nota fiscal. "
                    + "O que cada contrato pede se define em Portal do fornecedor, Documentos por contrato.", Opcoes.DOCUMENTOS_PORTAL),
    PORTAL_PDF_COM_TEXTO(Area.PORTAL, "PDF com texto (editável)",
            "Se o portal aceita documento digitalizado, em que o PDF é só uma imagem.", Opcoes.PDF_COM_TEXTO),
    PORTAL_XML_NOTA(Area.PORTAL, "Arquivo de dados (XML) da nota fiscal",
            "Se a nota fiscal só pode ser enviada com o XML, além do PDF. Com ele, o GRP preenche e confere os dados da nota.",
            Opcoes.XML_DA_NOTA),
    PORTAL_XML_DIVERGENTE(Area.PORTAL, "Nota diferente do XML",
            "O que acontece quando número, emissão, valor ou CNPJ do XML não são os informados pelo fornecedor.",
            Opcoes.XML_DIVERGENTE),
    ARQUIVO_PORTAL(Area.PORTAL, "Tamanho máximo dos arquivos",
            "Vale para cada PDF e para o XML da nota.", Numero.inteiro("5", "1", "60", Unidade.MB)),
    PORTAL_VALIDADE_CONVITE(Area.PORTAL, "Validade do convite",
            "Prazo para o fornecedor usar o link de convite e criar a senha.", Numero.inteiro("7", "1", "60", Unidade.DIAS)),
    PORTAL_SENHA_MINIMA(Area.PORTAL, "Tamanho mínimo da senha", "Vale para as senhas criadas ou trocadas a partir do início da regra.",
            Numero.inteiro("10", "8", "40", Unidade.CARACTERES)),
    PORTAL_TENTATIVAS_LOGIN(Area.PORTAL, "Senhas erradas até bloquear a entrada",
            "Depois dessa quantidade seguida, a entrada fica bloqueada por um tempo.", Numero.inteiro("5", "3", "20", Unidade.TENTATIVAS)),
    PORTAL_BLOQUEIO_LOGIN(Area.PORTAL, "Tempo de bloqueio da entrada",
            "Quanto dura o bloqueio depois de errar a senha muitas vezes.", Numero.inteiro("15", "1", "1440", Unidade.MINUTOS)),
    PORTAL_TEMPO_SEM_USO(Area.PORTAL, "Tempo sem uso até sair do portal",
            "Depois desse tempo parado, o fornecedor precisa entrar de novo.", Numero.inteiro("30", "5", "480", Unidade.MINUTOS)),

    ATA_AVISO_VENCIMENTO_1(Area.ATAS, "Aviso de vencimento: vermelho",
            "Até quantos dias antes do vencimento a ata em execução aparece em vermelho.",
            Numero.inteiro("30", "1", "1095", Unidade.DIAS)),
    ATA_AVISO_VENCIMENTO_2(Area.ATAS, "Aviso de vencimento: laranja",
            "Depois do vermelho, até quantos dias antes fica em laranja. Para usar menos cores, repita o número da faixa anterior.",
            Numero.inteiro("75", "1", "1095", Unidade.DIAS)),
    ATA_AVISO_VENCIMENTO_3(Area.ATAS, "Aviso de vencimento: verde",
            "Depois do laranja, até quantos dias antes fica em verde.",
            Numero.inteiro("120", "1", "1095", Unidade.DIAS)),
    ATA_AVISO_VENCIMENTO_4(Area.ATAS, "Aviso de vencimento: cinza",
            "Depois do verde, até quantos dias antes fica em cinza. Antes disso não há aviso, nem na Tela inicial.",
            Numero.inteiro("150", "1", "1095", Unidade.DIAS)),
    ARQUIVO_ATAS(Area.ATAS, "Tamanho máximo dos arquivos",
            "Arquivo maior que isso não é aceito. O servidor aceita até 60 MB.", Numero.inteiro("20", "1", "60", Unidade.MB)),

    ARQUIVO_DESPESAS(Area.DESPESAS, "Tamanho máximo dos arquivos",
            "Arquivo maior que isso não é aceito. O servidor aceita até 60 MB.", Numero.inteiro("20", "1", "60", Unidade.MB)),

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
    LICITACAO_PRECOS_ABRANGENCIA(Area.LICITACOES, "Busca automática de preços: onde procurar",
            "De que lugar são as compras públicas em que o GRP procura preços no Compras.gov.br. O período é o da validade do painel de preços.",
            Opcoes.PRECOS_ABRANGENCIA),
    LICITACAO_PRECOS_MAXIMO(Area.LICITACOES, "Busca automática de preços: quantos mostrar",
            "Se houver mais, o GRP mostra esta quantidade, das compras recentes.", Numero.inteiro("100", "10", "500", Unidade.PRECOS)),
    LICITACAO_DISPENSA_OBRAS(Area.LICITACOES, "Dispensa por valor: obras e serviços de engenharia",
            "Limite do art. 75, I, atualizado todo ano por decreto federal. Acima disso o GRP avisa na fase preparatória.",
            Numero.reais("130984.20")),
    LICITACAO_DISPENSA_COMPRAS(Area.LICITACOES, "Dispensa por valor: compras e outros serviços",
            "Limite do art. 75, II, atualizado todo ano por decreto federal. Acima disso o GRP avisa na fase preparatória.",
            Numero.reais("65492.11")),
    LICITACAO_PRECO_FORA_DA_MEDIA(Area.LICITACOES, "Preço que destoa dos demais",
            "Na pesquisa com 3 preços ou mais, o GRP marca o preço que fica acima ou abaixo da mediana por mais que este percentual.",
            Numero.percentual("50", "1", "100")),
    LICITACAO_EXIGE_ETP_LICITACAO(Area.LICITACOES, "Licitação: Estudo Técnico Preliminar (ETP)",
            "Se a contratação precisa do ETP concluído (ou dispensado com justificativa) para sair da fase preparatória.", Opcoes.EXIGENCIA),
    LICITACAO_EXIGE_TR_LICITACAO(Area.LICITACOES, "Licitação: Termo de Referência",
            "Se a contratação precisa do Termo de Referência concluído para sair da fase preparatória.", Opcoes.EXIGENCIA),
    LICITACAO_EXIGE_PARECER_LICITACAO(Area.LICITACOES, "Licitação: parecer jurídico",
            "Se a contratação precisa do parecer jurídico para sair da fase preparatória (Lei 14.133/2021, art. 53).", Opcoes.EXIGENCIA),
    LICITACAO_EXIGE_DOTACAO_LICITACAO(Area.LICITACOES, "Licitação: disponibilidade orçamentária",
            "Se a contratação precisa da dotação, reserva ou pré-empenho para sair da fase preparatória.", Opcoes.EXIGENCIA),
    LICITACAO_EXIGE_AUTORIZACAO_LICITACAO(Area.LICITACOES, "Licitação: autorização da autoridade",
            "Se a contratação precisa da autorização da autoridade competente para sair da fase preparatória.", Opcoes.EXIGENCIA),
    LICITACAO_EXIGE_ETP_DISPENSA(Area.LICITACOES, "Dispensa: Estudo Técnico Preliminar (ETP)",
            "Se a contratação precisa do ETP concluído (ou dispensado com justificativa) para sair da fase preparatória.", Opcoes.EXIGENCIA),
    LICITACAO_EXIGE_TR_DISPENSA(Area.LICITACOES, "Dispensa: Termo de Referência",
            "Se a contratação precisa do Termo de Referência concluído para sair da fase preparatória.", Opcoes.EXIGENCIA),
    LICITACAO_EXIGE_PARECER_DISPENSA(Area.LICITACOES, "Dispensa: parecer jurídico",
            "Se a contratação precisa do parecer jurídico para sair da fase preparatória (Lei 14.133/2021, art. 53).", Opcoes.EXIGENCIA),
    LICITACAO_EXIGE_DOTACAO_DISPENSA(Area.LICITACOES, "Dispensa: disponibilidade orçamentária",
            "Se a contratação precisa da dotação, reserva ou pré-empenho para sair da fase preparatória.", Opcoes.EXIGENCIA),
    LICITACAO_EXIGE_AUTORIZACAO_DISPENSA(Area.LICITACOES, "Dispensa: autorização da autoridade",
            "Se a contratação precisa da autorização da autoridade competente para sair da fase preparatória.", Opcoes.EXIGENCIA),
    LICITACAO_EXIGE_ETP_INEXIGIBILIDADE(Area.LICITACOES, "Inexigibilidade: Estudo Técnico Preliminar (ETP)",
            "Se a contratação precisa do ETP concluído (ou dispensado com justificativa) para sair da fase preparatória.", Opcoes.EXIGENCIA),
    LICITACAO_EXIGE_TR_INEXIGIBILIDADE(Area.LICITACOES, "Inexigibilidade: Termo de Referência",
            "Se a contratação precisa do Termo de Referência concluído para sair da fase preparatória.", Opcoes.EXIGENCIA),
    LICITACAO_EXIGE_PARECER_INEXIGIBILIDADE(Area.LICITACOES, "Inexigibilidade: parecer jurídico",
            "Se a contratação precisa do parecer jurídico para sair da fase preparatória (Lei 14.133/2021, art. 53).", Opcoes.EXIGENCIA),
    LICITACAO_EXIGE_DOTACAO_INEXIGIBILIDADE(Area.LICITACOES, "Inexigibilidade: disponibilidade orçamentária",
            "Se a contratação precisa da dotação, reserva ou pré-empenho para sair da fase preparatória.", Opcoes.EXIGENCIA),
    LICITACAO_EXIGE_AUTORIZACAO_INEXIGIBILIDADE(Area.LICITACOES, "Inexigibilidade: autorização da autoridade",
            "Se a contratação precisa da autorização da autoridade competente para sair da fase preparatória.", Opcoes.EXIGENCIA),
    LICITACAO_SECAO_ETP_PREVISAO_PCA(Area.LICITACOES, "Seção do ETP: II - Previsão no Plano de Contratações Anual",
            "A lei não obriga (art. 18, § 2º). Se for obrigatória, o ETP só é concluído com ela preenchida.", Opcoes.SECAO),
    LICITACAO_SECAO_ETP_REQUISITOS(Area.LICITACOES, "Seção do ETP: III - Requisitos da contratação",
            "A lei não obriga (art. 18, § 2º). Se for obrigatória, o ETP só é concluído com ela preenchida.", Opcoes.SECAO),
    LICITACAO_SECAO_ETP_MERCADO(Area.LICITACOES, "Seção do ETP: V - Levantamento de mercado",
            "A lei não obriga (art. 18, § 2º). Se for obrigatória, o ETP só é concluído com ela preenchida.", Opcoes.SECAO),
    LICITACAO_SECAO_ETP_SOLUCAO(Area.LICITACOES, "Seção do ETP: VII - Descrição da solução como um todo",
            "A lei não obriga (art. 18, § 2º). Se for obrigatória, o ETP só é concluído com ela preenchida.", Opcoes.SECAO),
    LICITACAO_SECAO_ETP_RESULTADOS(Area.LICITACOES, "Seção do ETP: IX - Resultados pretendidos",
            "A lei não obriga (art. 18, § 2º). Se for obrigatória, o ETP só é concluído com ela preenchida.", Opcoes.SECAO),
    LICITACAO_SECAO_ETP_PROVIDENCIAS(Area.LICITACOES, "Seção do ETP: X - Providências prévias ao contrato",
            "A lei não obriga (art. 18, § 2º). Se for obrigatória, o ETP só é concluído com ela preenchida.", Opcoes.SECAO),
    LICITACAO_SECAO_ETP_CORRELATAS(Area.LICITACOES, "Seção do ETP: XI - Contratações correlatas e/ou interdependentes",
            "A lei não obriga (art. 18, § 2º). Se for obrigatória, o ETP só é concluído com ela preenchida.", Opcoes.SECAO),
    LICITACAO_SECAO_ETP_IMPACTOS(Area.LICITACOES, "Seção do ETP: XII - Possíveis impactos ambientais e medidas mitigadoras",
            "A lei não obriga (art. 18, § 2º). Se for obrigatória, o ETP só é concluído com ela preenchida.", Opcoes.SECAO),
    ARQUIVO_LICITACOES(Area.LICITACOES, "Tamanho máximo dos arquivos",
            "Arquivo maior que isso não é aceito. O servidor aceita até 60 MB.", Numero.inteiro("30", "1", "60", Unidade.MB)),


    PCA_AVISO_SEM_PROCESSO(Area.PCA, "Aviso de item sem processo de contratação",
            "Quantos dias antes da data desejada o painel avisa que o item do PCA ainda não tem processo.",
            Numero.inteiro("90", "1", "730", Unidade.DIAS)),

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
    OBRA_ALERTA_DESVIO(Area.OBRAS, "Alerta de obra atrasada: medido abaixo do previsto",
            "O Painel de obras avisa quando o medido fica abaixo do previsto no cronograma por mais que esta diferença.",
            Numero.inteiro("10", "0", "100", Unidade.PONTOS)),
    OBRA_ALERTA_DIARIO(Area.OBRAS, "Alerta de diário de obra parado",
            "O Painel de obras avisa quando a obra em execução passa mais que isso sem registro no diário.",
            Numero.inteiro("7", "1", "365", Unidade.DIAS)),

    FROTA_PRAZO_LOCACAO(Area.FROTA, "Prazo do atestado de locação",
            "Dia do mês seguinte ao do atestado. A mudança vale para os meses que começam a partir da data dela.",
            Numero.inteiro("10", "1", "28", Unidade.DIA_DO_MES)),
    FROTA_PRAZO_APLICATIVO(Area.FROTA, "Prazo do atestado de transporte por aplicativo",
            "Dia do mês seguinte ao do atestado. A mudança vale para os meses que começam a partir da data dela.",
            Numero.inteiro("10", "1", "28", Unidade.DIA_DO_MES)),
    FROTA_PRAZO_COMBUSTIVEL_1(Area.FROTA, "Prazo do atestado de combustível: 1ª quinzena",
            "Dia do mesmo mês. A mudança vale para as quinzenas que começam a partir da data dela.",
            Numero.inteiro("20", "16", "28", Unidade.DIA_DO_MES)),
    FROTA_PRAZO_COMBUSTIVEL_2(Area.FROTA, "Prazo do atestado de combustível: 2ª quinzena",
            "Dia do mês seguinte. A mudança vale para as quinzenas que começam a partir da data dela.",
            Numero.inteiro("5", "1", "28", Unidade.DIA_DO_MES)),
    FROTA_AVISO_REVISAO_DIAS(Area.FROTA, "Aviso de revisão do veículo: dias",
            "Quantos dias antes da data da próxima revisão o painel da Frota avisa.",
            Numero.inteiro("30", "1", "365", Unidade.DIAS)),
    FROTA_AVISO_REVISAO_KM(Area.FROTA, "Aviso de revisão do veículo: quilômetros",
            "Quantos quilômetros antes da próxima revisão o painel da Frota avisa.",
            Numero.inteiro("1000", "1", "20000", Unidade.KM)),

    IMOVEL_AVISO_DOCUMENTO(Area.IMOVEIS, "Aviso de documento a vencer",
            "Quantos dias antes do vencimento o GRP avisa sobre AVCB, alvarás e outros documentos do imóvel.",
            Numero.inteiro("90", "1", "730", Unidade.DIAS)),
    IMOVEL_AVISO_CESSAO(Area.IMOVEIS, "Aviso de fim da cessão de uso",
            "Quantos dias antes do fim da cessão o GRP avisa.",
            Numero.inteiro("90", "1", "730", Unidade.DIAS)),
    IMOVEL_AVISO_CONTRATO(Area.IMOVEIS, "Aviso de contrato do imóvel a vencer",
            "Quantos dias antes do vencimento o GRP avisa sobre a locação e os outros contratos ligados ao imóvel.",
            Numero.inteiro("90", "1", "730", Unidade.DIAS)),
    IMOVEL_AVISO_REAJUSTE(Area.IMOVEIS, "Aviso de reajuste anual",
            "Quantos dias antes do reajuste do contrato do imóvel o GRP avisa.",
            Numero.inteiro("60", "1", "365", Unidade.DIAS)),
    IMOVEL_AVISO_VISTORIA(Area.IMOVEIS, "Aviso de vistoria",
            "Quantos dias antes da próxima vistoria o GRP avisa.",
            Numero.inteiro("30", "1", "365", Unidade.DIAS)),

    TCE_PRAZO_RESPOSTA(Area.CONTROLE_INTERNO, "Prazo sugerido para responder ao TCE-SP",
            "Contado da ciência do apontamento ou do recebimento do pedido. É só uma sugestão: vale o prazo que o Tribunal escreveu no documento.",
            Numero.inteiro("15", "1", "120", Unidade.DIAS_UTEIS)),
    TCE_AVISO_PRAZO(Area.CONTROLE_INTERNO, "Aviso de prazo a vencer",
            "Quantos dias antes do fim do prazo o apontamento ou o pedido aparece como vencendo.",
            Numero.inteiro("10", "1", "120", Unidade.DIAS)),
    TCE_PROVIDENCIA(Area.CONTROLE_INTERNO, "Providência para marcar o apontamento como atendido",
            "Se o apontamento só pode ficar atendido com ao menos uma providência concluída.", Opcoes.PROVIDENCIA_TCE),
    TCE_PRESTACAO_PRAZO(Area.CONTROLE_INTERNO, "Prazo da prestação de contas anual",
            "Contado do fim do exercício: 31 dias levam a 31 de janeiro (Instruções TCE-SP 01/2024, art. 43). Vale para as prestações iniciadas depois da mudança.",
            Numero.inteiro("31", "1", "365", Unidade.DIAS_CORRIDOS)),
    TCE_PRESTACAO_AVISO(Area.CONTROLE_INTERNO, "Aviso da prestação de contas anual",
            "Quantos dias antes do prazo de entrega a prestação aparece como vencendo.",
            Numero.inteiro("60", "1", "365", Unidade.DIAS)),
    TCE_PRESTACAO_COMPLETA(Area.CONTROLE_INTERNO, "Documentos para registrar o envio",
            "Se o envio da prestação de contas só é registrado com todos os documentos prontos ou marcados como não se aplica.",
            Opcoes.PRESTACAO_COMPLETA),
    ARQUIVO_CONTROLE_INTERNO(Area.CONTROLE_INTERNO, "Tamanho máximo dos arquivos",
            "Arquivo maior que isso não é aceito. O servidor aceita até 60 MB.", Numero.inteiro("30", "1", "60", Unidade.MB)),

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
    GERAL_PNCP_PUBLICADO(Trava.PNCP_PUBLICADO),

    CONSULTA_CNPJ(Opcoes.GRUPO_CONSULTAS, "Preencher pelo CNPJ",
            "Ao digitar o CNPJ do fornecedor, traz razão social, endereço e situação do cadastro público da Receita Federal. "
                    + "Só o CNPJ sai do GRP.", Opcoes.CONSULTA_EXTERNA),
    CONSULTA_CEP(Opcoes.GRUPO_CONSULTAS, "Preencher pelo CEP",
            "Ao digitar o CEP, traz rua, bairro, município e UF. Só o CEP sai do GRP.", Opcoes.CONSULTA_EXTERNA),
    LEITURA_NOTA_PDF(Opcoes.GRUPO_CONSULTAS, "Preencher pelo PDF da nota fiscal",
            "No portal do fornecedor e no ateste, lê número, emissão, valor e CNPJ no texto do PDF. O arquivo não sai do GRP.",
            Opcoes.LEITURA_PDF),

    COPIA_AUTOMATICA(Opcoes.GRUPO_COPIA, "Cópia automática todo dia",
            "Se o GRP guarda sozinho, uma vez por dia, uma cópia de todos os dados.", Opcoes.COPIA_AUTOMATICA),
    COPIA_HORARIO(Opcoes.GRUPO_COPIA, "Horário da cópia",
            "Hora do dia, de 0 a 23. Se o GRP estiver desligado nessa hora, a cópia é feita assim que ele for ligado.",
            Numero.inteiro("18", "0", "23", Unidade.HORA)),
    COPIA_PASTA(Opcoes.GRUPO_COPIA, "Pasta das cópias",
            "Pasta do computador em que o GRP roda. Escreva PADRAO para usar a pasta definida na instalação.", new Texto("PADRAO", 250)),
    COPIA_SEGUNDA_PASTA(Opcoes.GRUPO_COPIA, "Segunda pasta das cópias",
            "De preferência em outro disco: se o primeiro quebrar, esta cópia se salva. Escreva NENHUMA para não usar.",
            new Texto("NENHUMA", 250)),
    COPIA_GUARDA_DIAS(Opcoes.GRUPO_COPIA, "Por quanto tempo guardar as cópias diárias",
            "Depois desse prazo, o GRP apaga a cópia, menos a última de cada mês.", Numero.inteiro("30", "7", "365", Unidade.DIAS)),
    COPIA_GUARDA_MESES(Opcoes.GRUPO_COPIA, "Por quanto tempo guardar a última cópia de cada mês",
            "Depois desse prazo, o GRP também apaga a cópia do mês. As 3 cópias mais recentes nunca são apagadas.",
            Numero.inteiro("12", "0", "120", Unidade.MESES)),
    COPIA_AVISO_DIAS(Opcoes.GRUPO_COPIA, "Aviso de cópia atrasada",
            "Depois de quantos dias sem cópia o GRP avisa os administradores. Cópia que falha é avisada na hora.",
            Numero.inteiro("2", "1", "30", Unidade.DIAS)),

    EQUIPAMENTO_TERMO_RECEBIMENTO(Area.EQUIPAMENTOS, "Modelo do termo de recebimento",
            "Texto do termo que a pessoa assina ao receber o equipamento. Vale para as entregas feitas a partir da mudança.",
            ModeloTexto.TERMO_RECEBIMENTO),
    EQUIPAMENTO_TERMO_DEVOLUCAO(Area.EQUIPAMENTOS, "Modelo do termo de devolução",
            "Texto do termo de quando o equipamento volta para a Defensoria. Vale para as devoluções feitas a partir da mudança.",
            ModeloTexto.TERMO_DEVOLUCAO),
    EQUIPAMENTO_ASSINATURA(Area.EQUIPAMENTOS, "Onde o termo é assinado",
            "Vale para os termos das entregas e devoluções feitas a partir da mudança.", Opcoes.ASSINATURA_TERMO),
    EQUIPAMENTO_AVISO_SEI(Area.EQUIPAMENTOS, "Aviso de termo sem assinatura",
            "Quantos dias depois da entrega ou da devolução o termo que falta assinar aparece como atrasado.",
            Numero.inteiro("5", "0", "120", Unidade.DIAS)),
    EQUIPAMENTO_CONFERE_IMEI(Area.EQUIPAMENTOS, "Conferência do IMEI",
            "O último algarismo do IMEI confere os outros e mostra erro de digitação.", Opcoes.CONFERE_IMEI),
    LICENCA_AVISO_VENCIMENTO(Area.EQUIPAMENTOS, "Aviso de licença a vencer",
            "Quantos dias antes do fim da validade a licença de software aparece como vencendo.",
            Numero.inteiro("60", "1", "365", Unidade.DIAS)),
    LICENCA_ACIMA_DO_SALDO(Area.EQUIPAMENTOS, "Distribuir mais licenças do que as contratadas",
            "O que acontece quando a entrega passa da quantidade contratada.", Opcoes.LICENCA_ACIMA_DO_SALDO),

    LETRA_DAS_TELAS(Opcoes.GRUPO_APARENCIA, "Tipo de fonte das telas",
            "A letra usada em todas as telas e na impressão, para todos os usuários.", LetraTela.opcoes()),
    TEMA_ESCURO_DISPONIVEL(Opcoes.GRUPO_APARENCIA, "Tema escuro",
            "Se cada usuário pode escolher o tema escuro, no botão de aparência no alto da tela.", Opcoes.DISPONIBILIDADE),
    TEMA_ALTO_CONTRASTE_DISPONIVEL(Opcoes.GRUPO_APARENCIA, "Tema de alto contraste",
            "Se cada usuário pode escolher o alto contraste, no botão de aparência no alto da tela.", Opcoes.DISPONIBILIDADE),
    TEMA_CLARO_COR_FUNDO(new Cor(TemaTela.CLARO, PapelCor.FUNDO, "#FFFFFF")),
    TEMA_CLARO_COR_FUNDO_DESTAQUE(new Cor(TemaTela.CLARO, PapelCor.FUNDO_DESTAQUE, "#FAFFE6")),
    TEMA_CLARO_COR_TEXTO(new Cor(TemaTela.CLARO, PapelCor.TEXTO, "#1F2A24")),
    TEMA_CLARO_COR_TEXTO_SECUNDARIO(new Cor(TemaTela.CLARO, PapelCor.TEXTO_SECUNDARIO, "#4A5650")),
    TEMA_CLARO_COR_TEXTO_VERDE(new Cor(TemaTela.CLARO, PapelCor.TEXTO_VERDE, "#3E6B1F")),
    TEMA_CLARO_COR_PRIMARIO(new Cor(TemaTela.CLARO, PapelCor.PRIMARIO, "#12493C")),
    TEMA_CLARO_COR_TEXTO_SOBRE_PRIMARIO(new Cor(TemaTela.CLARO, PapelCor.TEXTO_SOBRE_PRIMARIO, "#FFFFFF")),
    TEMA_CLARO_COR_INTERFACE(new Cor(TemaTela.CLARO, PapelCor.INTERFACE, "#5E9A33")),
    TEMA_CLARO_COR_ALERTA(new Cor(TemaTela.CLARO, PapelCor.ALERTA, "#A1260D")),
    TEMA_CLARO_COR_BORDA(new Cor(TemaTela.CLARO, PapelCor.BORDA, "#C9D6C0")),
    TEMA_ESCURO_COR_FUNDO(new Cor(TemaTela.ESCURO, PapelCor.FUNDO, "#121A17")),
    TEMA_ESCURO_COR_FUNDO_DESTAQUE(new Cor(TemaTela.ESCURO, PapelCor.FUNDO_DESTAQUE, "#1B2621")),
    TEMA_ESCURO_COR_TEXTO(new Cor(TemaTela.ESCURO, PapelCor.TEXTO, "#E6EDE9")),
    TEMA_ESCURO_COR_TEXTO_SECUNDARIO(new Cor(TemaTela.ESCURO, PapelCor.TEXTO_SECUNDARIO, "#B4C0BA")),
    TEMA_ESCURO_COR_TEXTO_VERDE(new Cor(TemaTela.ESCURO, PapelCor.TEXTO_VERDE, "#A9D98A")),
    TEMA_ESCURO_COR_PRIMARIO(new Cor(TemaTela.ESCURO, PapelCor.PRIMARIO, "#8FD3B6")),
    TEMA_ESCURO_COR_TEXTO_SOBRE_PRIMARIO(new Cor(TemaTela.ESCURO, PapelCor.TEXTO_SOBRE_PRIMARIO, "#0B2019")),
    TEMA_ESCURO_COR_INTERFACE(new Cor(TemaTela.ESCURO, PapelCor.INTERFACE, "#7DBE4E")),
    TEMA_ESCURO_COR_ALERTA(new Cor(TemaTela.ESCURO, PapelCor.ALERTA, "#FF9C85")),
    TEMA_ESCURO_COR_BORDA(new Cor(TemaTela.ESCURO, PapelCor.BORDA, "#4A5C53")),
    TEMA_ALTO_CONTRASTE_COR_FUNDO(new Cor(TemaTela.ALTO_CONTRASTE, PapelCor.FUNDO, "#000000")),
    TEMA_ALTO_CONTRASTE_COR_FUNDO_DESTAQUE(new Cor(TemaTela.ALTO_CONTRASTE, PapelCor.FUNDO_DESTAQUE, "#141414")),
    TEMA_ALTO_CONTRASTE_COR_TEXTO(new Cor(TemaTela.ALTO_CONTRASTE, PapelCor.TEXTO, "#FFFFFF")),
    TEMA_ALTO_CONTRASTE_COR_TEXTO_SECUNDARIO(new Cor(TemaTela.ALTO_CONTRASTE, PapelCor.TEXTO_SECUNDARIO, "#E6E6E6")),
    TEMA_ALTO_CONTRASTE_COR_TEXTO_VERDE(new Cor(TemaTela.ALTO_CONTRASTE, PapelCor.TEXTO_VERDE, "#9DFF70")),
    TEMA_ALTO_CONTRASTE_COR_PRIMARIO(new Cor(TemaTela.ALTO_CONTRASTE, PapelCor.PRIMARIO, "#FFE600")),
    TEMA_ALTO_CONTRASTE_COR_TEXTO_SOBRE_PRIMARIO(new Cor(TemaTela.ALTO_CONTRASTE, PapelCor.TEXTO_SOBRE_PRIMARIO, "#000000")),
    TEMA_ALTO_CONTRASTE_COR_INTERFACE(new Cor(TemaTela.ALTO_CONTRASTE, PapelCor.INTERFACE, "#7CFF4D")),
    TEMA_ALTO_CONTRASTE_COR_ALERTA(new Cor(TemaTela.ALTO_CONTRASTE, PapelCor.ALERTA, "#FFA391")),
    TEMA_ALTO_CONTRASTE_COR_BORDA(new Cor(TemaTela.ALTO_CONTRASTE, PapelCor.BORDA, "#FFFFFF"));

    /** @param explicacao o que acontece na prática, para quem vai escolher */
    public record Opcao(String valor, String nome, String explicacao) {
    }

    public enum Unidade {
        PERCENTUAL("%"), DIAS_UTEIS("dias úteis"), DIAS_CORRIDOS("dias corridos"), MESES("meses"), ANOS("anos"),
        REAIS("R$"), PRECOS("preços"),
        DIAS("dias"), KM("km"), PONTOS("pontos percentuais"), DIA_DO_MES("dia do mês"),
        MB("MB"), CARACTERES("caracteres"), TENTATIVAS("tentativas"), MINUTOS("minutos"), HORA("h");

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

    /** Regra em que o Administrador escolhe uma cor de um tema, gravada como #RRGGBB. */
    public record Cor(TemaTela tema, PapelCor papel, String padrao) {

        String normalizar(String valor) {
            String v = valor.trim().toUpperCase(Locale.ROOT);
            return v.matches("#[0-9A-F]{6}") ? v : null;
        }
    }

    /**
     * Regra em que o Administrador informa uma pasta do servidor, com o caminho completo.
     * @param padrao palavra aceita no lugar da pasta (PADRAO, NENHUMA)
     */
    public record Texto(String padrao, int maximo) {

        String normalizar(String valor) {
            String v = valor.trim();
            if (v.equalsIgnoreCase(padrao)) {
                return padrao;
            }
            try {
                return v.length() <= maximo && Path.of(v).isAbsolute() ? v : null;
            } catch (InvalidPathException e) {
                return null;
            }
        }
    }

    private static final class Opcoes {
        static final String GRUPO_CONSULTAS = "Preenchimento automático";
        static final List<Opcao> CONSULTA_EXTERNA = List.of(
                new Opcao(RegraSistema.PERMITE, "Ligado", "O GRP consulta e preenche os campos vazios. A pessoa confere e pode mudar."),
                new Opcao(RegraSistema.NAO_PERMITE, "Desligado", "Nada é consultado. Os campos são digitados."));
        static final List<Opcao> LEITURA_PDF = List.of(
                new Opcao(RegraSistema.PERMITE, "Ligado", "O GRP lê e preenche os campos vazios. A pessoa confere e pode mudar."),
                new Opcao(RegraSistema.NAO_PERMITE, "Desligado", "Os dados são digitados. O GRP só lê o XML."));
        static final List<Opcao> XML_DA_NOTA = List.of(
                new Opcao(RegraSistema.OPCIONAL, "Opcional", "O fornecedor pode enviar só o PDF."),
                new Opcao(RegraSistema.OBRIGATORIO, "Obrigatório", "Não envia a nota sem o XML."));
        static final List<Opcao> XML_DIVERGENTE = List.of(
                new Opcao(RegraSistema.AVISO, "Aceita e avisa", "A nota é enviada, e a Defensoria vê o que está diferente."),
                new Opcao(RegraSistema.BLOQUEIA, "Não aceita", "A nota só é enviada quando os dados forem iguais aos do XML."));
        static final List<Opcao> PRECOS_ABRANGENCIA = List.of(
                new Opcao(RegraSistema.SP_E_BRASIL, "São Paulo e, se faltar, o Brasil",
                        "Procura primeiro em São Paulo. Se não achar o mínimo de preços da pesquisa, procura no país todo."),
                new Opcao(RegraSistema.SP, "Só São Paulo", "Mostra apenas as compras feitas no Estado de São Paulo."),
                new Opcao(RegraSistema.BRASIL, "Brasil", "Mostra as compras do país todo."));
        static final String GRUPO_COPIA = "Cópia de segurança";
        static final List<Opcao> COPIA_AUTOMATICA = List.of(
                new Opcao(RegraSistema.PERMITE, "Ligada", "O GRP faz a cópia todo dia, no horário definido."),
                new Opcao(RegraSistema.NAO_PERMITE, "Desligada", "A cópia só é feita quando o Administrador pede."));
        static final String GRUPO_APARENCIA = "Aparência";
        static final List<Opcao> DISPONIBILIDADE = List.of(
                new Opcao(RegraSistema.PERMITE, "Disponível", "Aparece entre as opções de aparência de todos os usuários."),
                new Opcao(RegraSistema.NAO_PERMITE, "Não disponível", "Quem usava o tema passa a ver o GRP no tema claro."));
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
        static final List<Opcao> EXIGENCIA = List.of(
                new Opcao(RegraSistema.OBRIGATORIO, "Obrigatório", "Sem isso, a contratação não sai da fase preparatória."),
                new Opcao(RegraSistema.AVISO, "Só aviso", "O GRP avisa que falta, mas deixa seguir."),
                new Opcao(RegraSistema.NAO_SE_APLICA, "Não se aplica", "O GRP não cobra nem avisa."));
        static final List<Opcao> SECAO = List.of(
                new Opcao(RegraSistema.OPCIONAL, "Opcional", "Pode ficar em branco."),
                new Opcao(RegraSistema.OBRIGATORIO, "Obrigatória", "Precisa estar preenchida para concluir o ETP."));
        static final List<Opcao> TROCA_DE_FONTE = List.of(
                new Opcao(RegraSistema.ACEITA, "Aceita com justificativa",
                        "O GRP mostra a diferença, e quem efetiva explica qual norma autoriza a troca."),
                new Opcao(RegraSistema.BLOQUEIA, "Bloqueia sempre",
                        "A alteração só é efetivada quando o valor sai e entra na mesma fonte."));
        static final List<Opcao> CONSULTA_PAGAMENTOS = List.of(
                new Opcao(RegraSistema.NAO_PERMITE, "Não liberada", "O portal não mostra a tela nem entrega os dados."),
                new Opcao(RegraSistema.PERMITE, "Liberada", "Cada fornecedor vê os pagamentos feitos a ele."));
        static final List<Opcao> DOCUMENTOS_PORTAL = List.of(
                new Opcao(RegraSistema.TODAS, "Todos os pedidos", "Avisa cada documento pedido no contrato que ainda falta."),
                new Opcao(RegraSistema.AO_MENOS_UMA, "Ao menos um", "Avisa só se nenhum documento foi enviado."),
                new Opcao(RegraSistema.OPCIONAL, "Sem aviso", "Não avisa."));
        static final List<Opcao> REGIONAL_DA_UNIDADE = List.of(
                new Opcao(RegraSistema.NAO_EXIGE, "Opcional", "A Unidade sem Regional é gravada e aparece marcada na lista."),
                new Opcao(RegraSistema.EXIGE, "Obrigatória", "Não grava a Unidade sem Regional."));
        static final List<Opcao> ENDERECO_DA_UNIDADE = List.of(
                new Opcao(RegraSistema.NAO_EXIGE, "Opcional", "A Unidade com endereço incompleto é gravada e aparece marcada na lista."),
                new Opcao(RegraSistema.EXIGE, "Obrigatório", "Não grava a Unidade com endereço incompleto. O complemento continua opcional."));
        static final List<Opcao> PROVIDENCIA_TCE = List.of(
                new Opcao(RegraSistema.EXIGE, "Obrigatória", "Só marca como atendido com uma providência concluída."),
                new Opcao(RegraSistema.NAO_EXIGE, "Opcional", "Basta explicar como o apontamento foi resolvido."));
        static final List<Opcao> PRESTACAO_COMPLETA = List.of(
                new Opcao(RegraSistema.EXIGE, "Todos resolvidos", "Não registra o envio enquanto faltar documento."),
                new Opcao(RegraSistema.NAO_EXIGE, "Pode faltar documento", "Registra o envio, e os documentos que faltam continuam à vista."));
        static final List<Opcao> CONFERE_IMEI = List.of(
                new Opcao(RegraSistema.EXIGE, "Recusa o IMEI que não confere", "O cadastro só é gravado com o número certo."),
                new Opcao(RegraSistema.NAO_EXIGE, "Aceita qualquer número", "Confere só se tem 15 algarismos."));
        static final List<Opcao> ASSINATURA_TERMO = List.of(
                new Opcao(RegraSistema.ASSINATURA_GRP, "No GRP", "A pessoa recebe o termo no GRP e assina. O número do SEI é opcional e também vale como assinado."),
                new Opcao(RegraSistema.ASSINATURA_GRP_E_SEI, "No GRP, e guardar no SEI", "Depois de assinado no GRP, o termo só fica resolvido com o número do SEI."),
                new Opcao(RegraSistema.ASSINATURA_SEI, "Só no SEI", "O termo é copiado para o SEI e assinado lá. Não há envio pelo GRP."));
        static final List<Opcao> LICENCA_ACIMA_DO_SALDO = List.of(
                new Opcao(RegraSistema.BLOQUEIA, "Não deixa", "A entrega só é gravada se houver licença disponível."),
                new Opcao(RegraSistema.ACEITA, "Deixa e avisa", "Grava a entrega, e a licença aparece com saldo negativo."));
        static final List<Opcao> PDF_COM_TEXTO = List.of(
                new Opcao(RegraSistema.EXIGE, "Só aceita PDF com texto", "Recusa o PDF digitalizado, que é só uma imagem."),
                new Opcao(RegraSistema.NAO_EXIGE, "Aceita qualquer PDF", "Aceita também o documento digitalizado."));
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

    public static final String ASSINATURA_GRP = "GRP";
    public static final String ASSINATURA_GRP_E_SEI = "GRP_E_SEI";
    public static final String ASSINATURA_SEI = "SEI";

    public static final String OBRIGATORIO = "OBRIGATORIO";
    public static final String AVISO = "AVISO";
    public static final String NAO_SE_APLICA = "NAO_SE_APLICA";
    public static final String OPCIONAL = "OPCIONAL";
    public static final String AO_MENOS_UMA = "AO_MENOS_UMA";
    public static final String TODAS = "TODAS";
    public static final String ACEITA = "ACEITA";
    public static final String BLOQUEIA = "BLOQUEIA";

    public static final String SP = "SP";
    public static final String SP_E_BRASIL = "SP_E_BRASIL";
    public static final String BRASIL = "BRASIL";

    static final int TAMANHO_MODELO = 8000;

    private final String grupo;
    private final String nome;
    private final String descricao;
    private final List<Opcao> opcoes;
    private final Numero numero;
    private final Cor cor;
    private final Texto texto;
    private final ModeloTexto modelo;

    RegraSistema(Area modulo, String nome, String descricao, ModeloTexto modelo) {
        this(modulo.nome(), nome, descricao, List.of(), null, null, null, modelo);
    }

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

    RegraSistema(Cor cor) {
        this(Opcoes.GRUPO_APARENCIA + ": cores do tema " + cor.tema().nome().toLowerCase(Locale.ROOT), cor.papel().nome(),
                cor.papel().descricao(), List.of(), null, cor, null);
    }

    RegraSistema(String grupo, String nome, String descricao, Numero numero) {
        this(grupo, nome, descricao, List.of(), numero);
    }

    RegraSistema(String grupo, String nome, String descricao, Texto texto) {
        this(grupo, nome, descricao, List.of(), null, null, texto);
    }

    RegraSistema(String grupo, String nome, String descricao, List<Opcao> opcoes, Numero numero) {
        this(grupo, nome, descricao, opcoes, numero, null, null);
    }

    RegraSistema(String grupo, String nome, String descricao, List<Opcao> opcoes, Numero numero, Cor cor, Texto texto) {
        this(grupo, nome, descricao, opcoes, numero, cor, texto, null);
    }

    RegraSistema(String grupo, String nome, String descricao, List<Opcao> opcoes, Numero numero, Cor cor, Texto texto,
                 ModeloTexto modelo) {
        this.modelo = modelo;
        this.texto = texto;
        this.numero = numero;
        this.cor = cor;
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

    /** Tema, uso e cor inicial; null nas regras que não são de cor. */
    public Cor cor() { return cor; }

    /** Pasta do servidor; null nas outras regras. */
    public Texto texto() { return texto; }

    /** Texto de documento, com marcadores; null nas outras regras. */
    public ModeloTexto modelo() { return modelo; }

    public String padrao() {
        if (cor != null) {
            return cor.padrao();
        }
        if (texto != null) {
            return texto.padrao();
        }
        if (modelo != null) {
            return modelo.padrao();
        }
        return numero == null ? opcoes.getFirst().valor() : numero.padrao().stripTrailingZeros().toPlainString();
    }

    /** O valor como fica gravado, ou null se a regra não o aceita. */
    public String normalizar(String valor) {
        if (cor != null) {
            return cor.normalizar(valor);
        }
        if (texto != null) {
            return texto.normalizar(valor);
        }
        if (modelo != null) {
            // as quebras de linha do Windows viram uma só
            String v = valor.replace("\r\n", "\n").strip();
            return v.isEmpty() || v.length() > TAMANHO_MODELO || !modelo.desconhecidos(v).isEmpty() ? null : v;
        }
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
            case CONTRATO_AVISO_VENCIMENTO_1 -> CONTRATO_AVISO_VENCIMENTO_2;
            case CONTRATO_AVISO_VENCIMENTO_2 -> CONTRATO_AVISO_VENCIMENTO_3;
            case CONTRATO_AVISO_VENCIMENTO_3 -> CONTRATO_AVISO_VENCIMENTO_4;
            case ATA_AVISO_VENCIMENTO_1 -> ATA_AVISO_VENCIMENTO_2;
            case ATA_AVISO_VENCIMENTO_2 -> ATA_AVISO_VENCIMENTO_3;
            case ATA_AVISO_VENCIMENTO_3 -> ATA_AVISO_VENCIMENTO_4;
            default -> null;
        };
    }
}

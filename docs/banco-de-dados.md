# Banco de dados e migrações (Flyway)

As migrações ficam em `backend/src/main/resources/db/migration` e rodam sozinhas quando o backend sobe.

## Regras

1. **Nunca alterar uma migração que já foi para a `main`.** O Flyway guarda o checksum de cada arquivo
   aplicado e o backend não sobe se o arquivo mudar. Correção sempre em uma migração nova.
2. **Chave primária das tabelas novas:** `id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY`
   (padrão SQL, o mesmo da V1). A V29 (perfis de acesso) e a V32 (auditoria) usaram `BIGSERIAL`;
   funcionam do mesmo jeito para o JPA e ficam como estão por causa da regra 1.
3. **Numeração:** pegar o próximo número livre depois do maior da `main` no momento do merge.
   Duas threads trabalhando em paralelo devem combinar o número antes de abrir o PR.
4. **Trilha de auditoria:** `comum.evento_auditoria` só aceita inclusão. Desde a V36 o banco recusa `UPDATE`,
   `DELETE` e `TRUNCATE` nela, inclusive os feitos por uma migração.
5. **Travas da Receita:** `TravaReceita` usa advisory locks do PostgreSQL para que nenhuma receita ou previsão seja
   gravada enquanto um mês é fechado ou a LOA é publicada. É um recurso próprio do PostgreSQL. Toda operação
   nova que grave receita deve chamar `paraGravar` antes de ler a situação do mês.
6. **Travas de saldo:** `TravaDeSaldo` segura, com `SELECT ... FOR NO KEY UPDATE`, o registro dono do saldo até o fim
   da transação, para que duas gravações simultâneas não gastem o mesmo valor. Chamar **antes** de carregar o registro
   e de somar o que já foi gasto, e sempre nesta ordem: documento (contrato, despesa, alteração orçamentária ou ata) e
   depois dotações. Na execução financeira use `TravaExecucao`; em outro módulo que gaste dotação,
   `OrcamentoParaContratos.travarDotacao`.
   O pagamento também gasta o saldo do ateste (`pagamento.ateste_id`): o contrato ou a despesa fica travado enquanto se
   paga e enquanto se reabre o ateste. O campo só é vazio em pagamentos anteriores à V40 e nos que o
   Administrador Geral liberou antes do ateste (ao atestar a fatura, eles se ligam a ela).
   **Ordem da despesa (V46):** empenho, ateste, liquidação e pagamento. A nota de lançamento guarda a fatura atestada
   (`nota_lancamento.ateste_id`) e a soma das notas de uma fatura não passa do valor atestado; o pagamento usa a fatura
   da nota. Quem manda é a regra `DESPESA_ATESTE_ANTES_DA_LIQUIDACAO`, pela data da nota: as notas anteriores à V46
   ficam com o campo vazio.
7. **Reforço, anulação e estorno:** cada ato é uma linha em `contratos.movimento_execucao`, que nunca se altera; só sai
   quando o Administrador Geral exclui o documento inteiro. `empenho.valor`, `empenho_mes.valor`, `nota_lancamento.valor`, `programacao_desembolso.valor` e
   `pagamento.valor_pago` guardam o valor **vigente**, já com os movimentos: as somas podem usar essas colunas direto.
   O valor original é o vigente menos os reforços mais as anulações, estornos e cancelamentos.
   `pagamento.valor_pago` é o bruto, que consome o empenho e o ateste. Os impostos retidos ficam em
   `contratos.retencao_pagamento`, pelo valor lançado (o GRP não calcula imposto); o líquido e a parte devolvida em estorno são calculados
   (`Pagamento.valorLiquido` e `Pagamento.vigente`).
8. **Receita recebida e devolvida:** aqui é o contrário da regra 7. `receita.arrecadacao.valor` não muda com a devolução (só com
   a correção feita pelo Administrador Geral), e cada
   estorno, restituição ou dedução é uma linha em `receita.movimento_receita`, com data e competência próprias. Toda
   soma de receita precisa descontar os movimentos **pela data ou competência deles** (`RealizadoPorClassificacao` e
   `TotalizadorArrecadacao` já fazem isso), para que um mês fechado não mude. `valor_devolvido` serve só para mostrar o
   que resta de cada lançamento e para o banco impedir que se devolva mais do que entrou. As linhas com
   `tipo = 'TRANSFERENCIA_TESOURO'` não têm natureza e nunca entram no Previsto x realizado.
   Em receita de ano anterior, `data_efeito` e `diminui_receita` guardam o resultado da regra 9 no dia do lançamento.
9. **Regra ajustável:** regra de negócio que pode mudar não fica fixa no código. Ela é um item do enum `RegraSistema`,
   com as opções, e uma linha em `comum.regra_vigencia` (início, fim, motivo e autor). Quem aplica chama
   `RegrasDoSistema.valor(regra, dataDoFato)` e grava o resultado no registro, para que uma mudança futura não altere
   o passado. A tela é Tabelas → Regras do sistema, e só Administrador e Administrador Geral mudam.
   Limite, prazo ou valor (V46) é uma regra com `Numero` (valor inicial, mínimo, máximo, casas e unidade) em vez de
   opções: quem aplica chama `RegrasDoSistema.numero` ou `inteiro`, e a tela usa `useNumeroRegra`. O mínimo e o máximo
   só evitam erro de digitação. Prazo em dias úteis usa `DiasUteis`, que lê o calendário `comum.dia_nao_util`
   (Tabelas → Dias sem expediente). Os impostos que podem ser retidos têm tabela própria (`contratos.tributo_retencao`
   e `contratos.vigencia_tributo`), com o mesmo princípio de início, fim e motivo.
   Aviso e prazo interno (V47) segue o mesmo caminho: o aviso usa a regra de hoje; o prazo do atestado da Frota usa a
   regra do dia em que o período começa e fica guardado no atestado. As faixas de vencimento (`FaixasVencimento`) são
   quatro regras em ordem, e a faixa com o mesmo número da anterior não é usada. A garantia do contrato (V54) tem as suas
   (`GARANTIA_AVISO_VENCIMENTO_1` a `4`); a validade usada é a mais distante entre as garantias não devolvidas do contrato e
   dos aditivos (`GarantiaVigente`), calculada na consulta. `tabelas.periodo_vigencia` só guarda
   e-mails para um envio que ainda não existe.
   Exigência da fase preparatória e seção do ETP (V48) também são regras: a pendência usa a regra de hoje, e o documento
   concluído fica com as seções exigidas no dia da conclusão. O tamanho máximo de arquivo usa
   `RegrasDoSistema.conferirTamanho`; o limite de 60 MB do servidor continua fixo.
   Lista para escolher na tela (V48) fica em `comum.item_lista` (enum `ListaSistema`), uma linha por período de uso ou
   de nome. Não criar `CHECK` nem enum com os valores: quem grava chama `ListasDoSistema.exigir`, que aceita o item em uso
   hoje, na data do fato ou já gravado no registro. Os códigos de `obras.situacao` ficam entre 10 e 49 ou 90 e 99, porque
   a faixa diz se a obra está em andamento, paralisada ou encerrada.
10. **Travas que o Administrador Geral libera (V42):** toda regra que recusa por situação (mês fechado, falta de ateste,
    documento com movimento...) e que não seja conta entre documentos deve usar `Liberacao.exigir(Trava.X, ...)` em vez de
    lançar `RegraNegocioException`. Para os outros perfis o efeito é o mesmo. Para o Administrador Geral, a API responde
    422 com `liberar`, a tela pede a justificativa e repete o pedido com `X-GRP-Liberar` e `X-GRP-Justificativa`; a
    liberação fica em `comum.evento_auditoria` (tipo `LIBERACAO`), na mesma transação. O perfil não tem código, para não
    ser ganho por grupo do login: só outro Administrador Geral dá, ou a propriedade `grp.acesso.administradores-gerais`
    (logins separados por vírgula), usada para o primeiro.
    Também são liberáveis: alterar ou reabrir licitação encerrada, alterar itens, ETP, TR e preços fora da preparatória,
    excluir licitação, excluir ou corrigir publicação no PNCP, alterar receita lançada (`PUT /arrecadacoes/{id}`) e excluir
    previsão de receita (`DELETE /previsoes-receita/{id}`). A exclusão no PNCP leva a justificativa ao portal (até 255
    caracteres). Trava nova pede também um item `GERAL_<TRAVA>` em `RegraSistema` e a linha inicial em migração: é ali
    que o Administrador decide se ela pode ser liberada (V45). `processo_item.pncp_*` guarda o que o PNCP já tem de cada item, para retificar em vez de incluir de novo.

11. **Código e nome da fonte de recurso (V49):** seguem a nomenclatura da Secretaria da Fazenda e Planejamento (1.500.10, 1.759.30,
    1.760.20...) e ficam em `receita.nomenclatura_fonte`, uma linha por período (início, fim e motivo). `receita.fonte_recurso`
    só tem a identidade e a situação: `FonteRecurso.codigo` e `descricao` são lidos do período que vale hoje. Quem precisa do
    nome em SQL deve juntar com `nomenclatura_fonte`. Mesmo a fonte já usada pode mudar de nome, em Tabelas → Fontes de recurso.

12. **Portal do fornecedor (V55, schema `portal`):** senha, convite e sessão ficam em `portal.credencial` e `portal.sessao`,
    só como resumo (hash), e são gravados por JDBC. Não mapear em entidade JPA: o que é JPA vai para a trilha de
    auditoria. A nota enviada não muda; se houver erro, é devolvida com motivo e o fornecedor envia outra. O código e o
    nome das Unidades (`portal.envio_unidade`, uma ou mais por nota) e do documento são copiados das listas no envio, para o registro não mudar se a lista mudar.
    `portal.documento_contrato` guarda os documentos que cada contrato pede; início e fim são meses de referência (dia 1).
13. **Unidades da Defensoria (V56, schema `unidades`):** é o único cadastro de Unidades e Regionais. `unidade` guarda a
    identidade e `periodo_unidade`, os dados de cada período (nome, tipo, Regional, Unidade superior, endereço). Mudança
    com data abre um período novo; correção altera o período atual. Os outros módulos guardam só o id e leem
    `unidades.unidade_atual`. Unidade dentro de outra herda a Regional dela (`unidades.regional_de`). Regional é uma
    Unidade com `regional = true`. No Java, use a classe `UnidadesDaDefensoria`, nunca as tabelas de `unidades` direto.
14. **Cópia de segurança (V57):** `comum/copia` chama `pg_dump` todo dia, relê o arquivo inteiro com `pg_restore`, guarda na segunda
    pasta e apaga as que passaram do prazo. Cada tentativa, boa ou não, é uma linha em `comum.copia_seguranca`, gravada por JDBC e
    só no fim. Horário, pastas e prazos são regras `COPIA_*`. A propriedade `grp.copia.ativa` liga a rotina: ligada no perfil
    `local`, desligada nos servidores, onde a cópia costuma ser do serviço de banco. `infra/recuperar-copia.ps1` monta a cópia num
    banco novo e troca os nomes; o anterior fica como `grp_antes_<data>`.
15. **Controle Interno (V58, schema `controle_interno`):** apontamento e pedido extraordinário são a mesma tabela,
    `registro` (`especie`), porque têm prazo, providências, histórico e arquivos iguais. As situações são fixas: elas
    dizem se o prazo ainda corre e se o registro está encerrado. Tipos, assuntos, origem, quem pede e a lista de documentos
    da prestação de contas ficam em `comum.item_lista` (listas `TCE_*`). `item_prestacao` copia o nome do documento ao
    iniciar a prestação, para ela não mudar se a lista mudar. Cada linha de `arquivo` tem um só dono e sai junto com ele.
16. **Licenças e equipamentos (V59, schema `equipamentos`):** todo equipamento fica na mesma tabela, `aparelho`.
    `entrega_aparelho` guarda cada entrega e a devolução dela; só uma pode estar aberta por aparelho, e a mesma linha não
    fica em dois aparelhos ativos. O texto dos termos é montado com o modelo de Tabelas em vigor na data (regras
    `EQUIPAMENTO_TERMO_*`, enum `ModeloTexto`) e copiado na entrega. Com o número do SEI preenchido, o termo já foi assinado e
    não é refeito. `licenca` e `distribuicao_licenca` guardam só a conta de quem usa: nunca senha nem chave de ativação.
17. **Tipos de equipamento e assinatura (V60, schema `equipamentos`):** `aparelho.tipo_id` aponta para `tipo_equipamento` (celular é 1
    e modem é 2). O nome, o menu e as opções do tipo ficam em `vigencia_tipo`, e os dos campos em `vigencia_campo`, cada
    linha com início, fim e motivo. O formato do campo não muda depois de criado. `valor_campo` guarda o que foi preenchido
    em cada equipamento. `envio_termo` guarda cada envio para assinatura: quem enviou, para quem, a resposta e o código
    SHA-256 do texto. Só um envio por termo pode estar aguardando ou assinado. A coluna que diz se houve login existe porque,
    sem login com senha, a assinatura fica registrada mas não comprova quem assinou.
18. **XML da nota, preços e consultas (V61):** `portal.arquivo_envio.tipo` separa o PDF do XML da nota, no máximo um de cada por
    envio. `portal.envio.divergencias` guarda, no dia do envio, o que o XML (ou o PDF, sem XML) tinha de diferente do que foi digitado, uma frase
    por linha; não é recalculado depois. A busca de preços e as consultas de CNPJ e CEP não gravam nada: o que a pessoa
    escolhe vira uma linha comum em `licitacoes.cotacao`, com a compra de origem em `referencia`.

## Números que não existem

| Número | Motivo |
|---|---|
| V14, V15 | Reservados em 18/12/2026 para o módulo Atas de Registro de Preço enquanto ele era feito em paralelo com Despesa sem contrato (V16). As atas entraram na `main` depois, já como V17, e V14/V15 nunca foram usados. |

O Flyway aceita lacunas na numeração; esta tabela existe só para ninguém procurar arquivos que nunca existiram.

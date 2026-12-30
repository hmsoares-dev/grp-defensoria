package br.gov.sp.defensoria.grp.comum.auditoria;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.acesso.Area;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.hibernate.Hibernate;
import org.hibernate.proxy.HibernateProxy;

/** Nomes legíveis de registros, campos e valores, para o Painel de Auditoria. */
final class Descricoes {

    private Descricoes() {
    }

    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    /** Campos de controle que mudam em toda gravação e não interessam à auditoria. */
    static final Set<String> CAMPOS_DE_CONTROLE = Set.of("versao", "criadoEm", "criadoPor", "alteradoEm", "alteradoPor");

    /** Campos usados para identificar o registro na descrição, em ordem de preferência. */
    private static final List<String> IDENTIFICADORES =
            List.of("numero", "codigo", "placa", "nome", "titulo", "numeroDocumento", "numeroNota", "documentoNome", "descricao",
                    "imei", "produto", "responsavel");

    private static final Map<String, String> OBJETOS = Map.ofEntries(
            Map.entry("UnidadeGestora", "Unidade Gestora"),
            Map.entry("VigenciaRegra", "Regra do sistema"),
            Map.entry("ItemLista", "Item de lista do sistema"),
            Map.entry("DiaNaoUtil", "Dia sem expediente"),
            // Receita
            Map.entry("Arrecadacao", "Receita arrecadada"),
            Map.entry("FiltroReceita", "Filtro de receita"),
            Map.entry("FonteRecurso", "Fonte de recurso"),
            Map.entry("NomenclaturaFonte", "Código e nome da fonte de recurso"),
            Map.entry("MesReceita", "Mês da receita (fechamento)"),
            Map.entry("MovimentoReceita", "Estorno, restituição ou dedução"),
            Map.entry("NaturezaReceita", "Natureza da receita"),
            Map.entry("PrevisaoReceita", "Previsão da receita"),
            Map.entry("RevisaoPrevisao", "Revisão da previsão"),
            // Orçamento
            Map.entry("AlteracaoOrcamentaria", "Crédito ou remanejamento"),
            Map.entry("ArquivoLoa", "Arquivo da LOA"),
            Map.entry("ArquivoProposta", "Arquivo da POS/PLOA"),
            Map.entry("ClassificacaoDespesa", "Classificação da despesa"),
            Map.entry("DotacaoInicial", "Dotação da LOA"),
            Map.entry("ItemAlteracao", "Item de crédito ou remanejamento"),
            Map.entry("Loa", "LOA"),
            Map.entry("PropostaOrcamentaria", "POS/PLOA"),
            // Contratos, atas e despesas
            Map.entry("Aditivo", "Aditivo ou reajuste"),
            Map.entry("Anexo", "Anexo"),
            Map.entry("Ateste", "Ateste de fatura"),
            Map.entry("IndicadorImr", "Indicador do IMR"),
            Map.entry("Ocorrencia", "Ocorrência do contrato"),
            Map.entry("ProcessoSancionatorio", "Processo sancionatório"),
            Map.entry("AtaRegistroPreco", "Ata de Registro de Preço"),
            Map.entry("Contrato", "Contrato"),
            Map.entry("DespesaSemContrato", "Despesa sem contrato"),
            Map.entry("Empenho", "Empenho"),
            Map.entry("Fornecedor", "Fornecedor"),
            Map.entry("MovimentoExecucao", "Reforço, anulação ou estorno"),
            Map.entry("ItemApoio", "Tabela de contratos"),
            Map.entry("ItemAta", "Item da ata"),
            Map.entry("NotaLancamento", "Nota de lançamento"),
            Map.entry("Pagamento", "Pagamento"),
            Map.entry("TributoRetencao", "Imposto retido no pagamento"),
            Map.entry("VigenciaTributo", "Período de uso de imposto retido"),
            Map.entry("PedidoAta", "Pedido da ata"),
            Map.entry("ProgramacaoDesembolso", "Programação de desembolso"),
            Map.entry("Responsavel", "Gestor ou fiscal"),
            // Obras
            Map.entry("EnderecoObra", "Endereço da obra"),
            Map.entry("EnvioAudesp", "Envio ao TCE-SP"),
            Map.entry("ItemMedicao", "Item da medição"),
            Map.entry("ItemPlanilha", "Item da planilha orçamentária"),
            Map.entry("LicencaAmbiental", "Licença ambiental"),
            Map.entry("Medicao", "Medição"),
            Map.entry("Obra", "Obra"),
            Map.entry("ParcelaCronograma", "Parcela do cronograma"),
            Map.entry("Recebimento", "Recebimento da obra"),
            Map.entry("RegistroDiario", "Diário de obra"),
            Map.entry("SituacaoObra", "Situação da obra"),
            Map.entry("TermoAditivoAudesp", "Termo aditivo (Audesp)"),
            // Frota
            Map.entry("Abastecimento", "Abastecimento"),
            Map.entry("Atestado", "Atestado da Unidade"),
            Map.entry("Corrida", "Corrida por aplicativo"),
            Map.entry("Empresa", "Empresa"),
            Map.entry("Manutencao", "Revisão ou reparo"),
            Map.entry("Unidade", "Serviços de transporte da Unidade"),
            Map.entry("Veiculo", "Veículo"),
            Map.entry("VeiculoAtestado", "Veículo do atestado"),
            // Imóveis
            Map.entry("ContratoImovel", "Contrato do imóvel"),
            Map.entry("Documento", "Documento do imóvel"),
            Map.entry("Fatura", "Conta ou fatura"),
            Map.entry("Gasto", "Gasto de adaptação"),
            Map.entry("Imovel", "Imóvel"),
            Map.entry("ItemApoioImovel", "Tabela de imóveis"),
            Map.entry("ObraImovel", "Obra do imóvel"),
            Map.entry("Servico", "Serviço do imóvel"),
            Map.entry("Vistoria", "Vistoria"),
            // Planejamento e Licitações
            Map.entry("AcompanhamentoDemanda", "Acompanhamento do DFD"),
            Map.entry("ArquivoProcesso", "Arquivo da licitação"),
            Map.entry("Cotacao", "Cotação da pesquisa de preços"),
            Map.entry("Demanda", "Demanda (DFD)"),
            Map.entry("DocumentoPlanejamento", "ETP ou termo de referência"),
            Map.entry("EnvioPncp", "Envio ao PNCP"),
            Map.entry("FaseProcesso", "Fase da licitação"),
            Map.entry("ItemDemanda", "Item da demanda"),
            Map.entry("ItemPca", "Item do PCA"),
            Map.entry("ItemProcesso", "Item da licitação"),
            Map.entry("Pca", "Plano de Contratações Anual"),
            Map.entry("ProcessoContratacao", "Processo de contratação"),
            Map.entry("UnidadePncp", "Unidade no PNCP"),
            // Portal do fornecedor
            Map.entry("AcessoFornecedor", "Acesso de fornecedor ao portal"),
            Map.entry("ArquivoEnvio", "Arquivo enviado pelo fornecedor"),
            Map.entry("DocumentoContrato", "Documento pedido ao fornecedor no contrato"),
            Map.entry("Envio", "Documento enviado pelo fornecedor"),
            // Unidades da Defensoria
            Map.entry("UnidadeDefensoria", "Unidade da Defensoria"),
            Map.entry("PeriodoUnidade", "Dados da Unidade da Defensoria"),
            // Controle Interno
            Map.entry("ProcessoTce", "Processo do TCE-SP"),
            Map.entry("RegistroTce", "Apontamento ou pedido do TCE-SP"),
            Map.entry("Providencia", "Providência do apontamento ou pedido"),
            Map.entry("HistoricoRegistro", "Situação do apontamento ou pedido"),
            Map.entry("ArquivoTce", "Arquivo do Controle Interno"),
            Map.entry("PrestacaoContas", "Prestação de contas anual"),
            Map.entry("ItemPrestacao", "Documento da prestação de contas"),
            // Licenças e equipamentos
            Map.entry("Aparelho", "Equipamento"),
            Map.entry("EntregaAparelho", "Entrega de equipamento"),
            Map.entry("EnvioTermo", "Termo enviado para assinatura"),
            Map.entry("TipoEquipamento", "Tipo de equipamento"),
            Map.entry("VigenciaTipo", "Período do tipo de equipamento"),
            Map.entry("CampoEquipamento", "Campo do tipo de equipamento"),
            Map.entry("VigenciaCampo", "Período do campo do tipo de equipamento"),
            Map.entry("Licenca", "Licença de software"),
            Map.entry("DistribuicaoLicenca", "Entrega de licença de software"),
            // Tabelas
            Map.entry("AssinanteAr", "AR: assinatura"),
            Map.entry("Conta", "Conta"),
            Map.entry("ItemTabela", "Item de tabela"),
            Map.entry("PeriodoVigencia", "Período de vigência"),
            Map.entry("SubstituicaoAr", "AR: substituição"));

    /** Cadastros de apoio que ficam no módulo Tabelas, embora a classe more em outro pacote. */
    private static final Set<String> DE_TABELAS = Set.of("UnidadeGestora", "NaturezaReceita", "FonteRecurso", "NomenclaturaFonte",
            "FiltroReceita", "ClassificacaoDespesa", "ItemApoio", "ItemApoioImovel", "TributoRetencao", "VigenciaTributo",
            "TipoEquipamento", "VigenciaTipo", "CampoEquipamento", "VigenciaCampo");

    /** Palavras com acento, para os nomes dos campos (o nome no código é sem acento). */
    private static final Map<String, String> ACENTOS = Map.ofEntries(
            Map.entry("aditivo", "aditivo"), Map.entry("anterior", "anterior"), Map.entry("aprovacao", "aprovação"),
            Map.entry("area", "área"), Map.entry("arrecadacao", "arrecadação"), Map.entry("ate", "até"),
            Map.entry("orgao", "órgão"), Map.entry("codigo", "código"), Map.entry("competencia", "competência"), Map.entry("conteudo", "conteúdo"),
            Map.entry("credito", "crédito"), Map.entry("ciencia", "ciência"), Map.entry("decisao", "decisão"),
            Map.entry("designacao", "designação"), Map.entry("direcao", "direção"), Map.entry("afericao", "aferição"), Map.entry("infracao", "infração"),
            Map.entry("intimacao", "intimação"), Map.entry("notificacao", "notificação"), Map.entry("sancao", "sanção"),
            Map.entry("regularizacao", "regularização"), Map.entry("encerramento", "encerramento"), Map.entry("descricao", "descrição"), Map.entry("desativacao", "desativação"),
            Map.entry("devolucao", "devolução"), Map.entry("dotacao", "dotação"), Map.entry("emissao", "emissão"),
            Map.entry("endereco", "endereço"), Map.entry("estorno", "estorno"), Map.entry("exclusao", "exclusão"), Map.entry("excluido", "excluído"), Map.entry("excluida", "excluída"),
            Map.entry("exercicio", "exercício"), Map.entry("historico", "histórico"), Map.entry("imovel", "imóvel"),
            Map.entry("inicio", "início"), Map.entry("medicao", "medição"), Map.entry("mes", "mês"), Map.entry("programacao", "programação"),
            Map.entry("municipio", "município"), Map.entry("numero", "número"), Map.entry("observacao", "observação"),
            Map.entry("observacoes", "observações"), Map.entry("orcamentaria", "orçamentária"),
            Map.entry("orcamento", "orçamento"), Map.entry("periodo", "período"), Map.entry("previsao", "previsão"),
            Map.entry("publicacao", "publicação"), Map.entry("razao", "razão"), Map.entry("referencia", "referência"),
            Map.entry("regiao", "região"), Map.entry("responsavel", "responsável"), Map.entry("revisao", "revisão"),
            Map.entry("situacao", "situação"), Map.entry("termino", "término"), Map.entry("titulo", "título"),
            Map.entry("ultima", "última"), Map.entry("ultimo", "último"), Map.entry("veiculo", "veículo"),
            Map.entry("vigencia", "vigência"), Map.entry("acessorios", "acessórios"), Map.entry("matricula", "matrícula"),
            Map.entry("patrimonio", "patrimônio"), Map.entry("vistoria", "vistoria"), Map.entry("quilometragem", "quilometragem"));

    static String objeto(Class<?> classe) {
        return OBJETOS.getOrDefault(classe.getSimpleName(), palavras(classe.getSimpleName()));
    }

    /** "dataCredito" → "Data crédito". */
    static String campo(String propriedade) {
        return palavras(propriedade);
    }

    private static String palavras(String camelo) {
        String[] partes = camelo.split("(?<=[a-z0-9])(?=[A-Z])");
        StringBuilder sb = new StringBuilder();
        for (String p : partes) {
            String minuscula = p.toLowerCase();
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            sb.append(ACENTOS.getOrDefault(minuscula, minuscula));
        }
        return sb.isEmpty() ? camelo : Character.toUpperCase(sb.charAt(0)) + sb.substring(1);
    }

    /**
     * Módulo do registro, pelo pacote da classe. Execução financeira e anexos são de Contratos, de
     * Despesa sem contrato ou de Atas, conforme o registro a que pertencem.
     */
    /** Classes do pacote licitacoes que pertencem ao módulo Plano de Contratações Anual. */
    private static final Set<String> DO_PCA = Set.of("Demanda", "ItemDemanda", "AcompanhamentoDemanda", "Pca", "ItemPca");

    static Area modulo(Class<?> classe, String[] propriedades, Object[] estado) {
        String nome = classe.getSimpleName();
        if (DE_TABELAS.contains(nome)) {
            return Area.TABELAS;
        }
        if (nome.equals("DespesaSemContrato")) {
            return Area.DESPESAS;
        }
        String pacote = classe.getPackageName();
        String depois = pacote.substring(pacote.indexOf(".grp.") + 5);
        String raiz = depois.contains(".") ? depois.substring(0, depois.indexOf('.')) : depois;
        return switch (raiz) {
            case "receita" -> Area.RECEITA;
            case "orcamento" -> Area.ORCAMENTO;
            case "contratos" -> {
                if (depois.startsWith("contratos.atas") || valor(propriedades, estado, "ataId") != null) {
                    yield Area.ATAS;
                }
                yield valor(propriedades, estado, "despesa") != null && valor(propriedades, estado, "contrato") == null
                        ? Area.DESPESAS : Area.CONTRATOS;
            }
            case "obras" -> Area.OBRAS;
            case "frota" -> Area.FROTA;
            case "imoveis" -> Area.IMOVEIS;
            case "licitacoes" -> DO_PCA.contains(nome) ? Area.PCA : Area.LICITACOES;
            case "portal" -> Area.PORTAL;
            case "tabelas" -> Area.TABELAS;
            case "unidades" -> Area.UNIDADES;
            case "controleinterno" -> Area.CONTROLE_INTERNO;
            case "equipamentos" -> Area.EQUIPAMENTOS;
            case "comum" -> nome.equals("Perfil") || nome.equals("Usuario") ? Area.PERFIS : Area.TABELAS;
            default -> Area.TABELAS;
        };
    }

    static Object valor(String[] propriedades, Object[] estado, String propriedade) {
        if (estado == null) {
            return null;
        }
        for (int i = 0; i < propriedades.length; i++) {
            if (propriedades[i].equals(propriedade)) {
                return estado[i];
            }
        }
        return null;
    }

    /** "Contrato nº 12 (035/2026)". */
    static String descricao(String objeto, Object id, String[] propriedades, Object[] estado) {
        String identificacao = IDENTIFICADORES.stream()
                .map(p -> valor(propriedades, estado, p))
                .filter(v -> v instanceof String || v instanceof Number)
                .map(String::valueOf)
                .filter(s -> !s.isBlank())
                .findFirst()
                .orElse(null);
        String base = objeto + " nº " + id;
        return identificacao == null ? base : base + " (" + RegistroAuditoria.limitar(identificacao, 120) + ")";
    }

    /** Se o valor é uma coleção (essas mudanças são registradas à parte, pelo evento da coleção). */
    static boolean colecao(Object valor) {
        return valor instanceof Collection<?> || valor instanceof Map<?, ?>;
    }

    /** Valor como texto para a tela; entidades viram "nº id (identificação)". */
    static String texto(Object valor) {
        if (valor == null) {
            return null;
        }
        if (valor instanceof HibernateProxy proxy) {
            if (!Hibernate.isInitialized(proxy)) {
                return "nº " + proxy.getHibernateLazyInitializer().getInternalIdentifier();
            }
            valor = proxy.getHibernateLazyInitializer().getImplementation();
        }
        return switch (valor) {
            case EntidadeAuditavel e -> entidade(e);
            case BigDecimal b -> b.toPlainString();
            case Boolean b -> b ? "Sim" : "Não";
            case Enum<?> e -> e.name();
            case byte[] b -> "(arquivo, " + b.length + " bytes)";
            case LocalDate d -> d.format(DATA);
            case LocalDateTime d -> d.format(DATA_HORA);
            case Instant i -> i.atZone(BRASILIA).format(DATA_HORA);
            default -> RegistroAuditoria.limitar(String.valueOf(valor), 500);
        };
    }

    private static String entidade(EntidadeAuditavel e) {
        Optional<String> identificacao = IDENTIFICADORES.stream()
                .map(p -> getter(e, p))
                .filter(v -> v instanceof String || v instanceof Number)
                .map(String::valueOf)
                .filter(s -> !s.isBlank())
                .findFirst();
        return "nº " + e.getId() + identificacao.map(s -> " (" + RegistroAuditoria.limitar(s, 120) + ")").orElse("");
    }

    private static Object getter(Object alvo, String propriedade) {
        String nome = "get" + Character.toUpperCase(propriedade.charAt(0)) + propriedade.substring(1);
        try {
            Method m = alvo.getClass().getMethod(nome);
            Class<?> tipo = m.getReturnType();
            if (tipo != String.class && !Number.class.isAssignableFrom(tipo) && !tipo.isPrimitive()) {
                return null;
            }
            return m.invoke(alvo);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return null;
        }
    }
}

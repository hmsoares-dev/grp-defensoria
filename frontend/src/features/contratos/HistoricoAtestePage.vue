<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { chaveNumeroAno, useOrdenacao } from '../../componentes/ordenacao'
import { computed } from 'vue'
import { formatarData, formatarMoeda } from '../receita/formato'
import { formatarDocumento } from './contratos'
import { useTiposDocumento } from '../tabelas/listas'
import {
  descreverAutor,
  FASES,
  formatarCompetencia,
  formatarPercentual,
  GRAVIDADES,
  SANCOES,
  SITUACOES_OCORRENCIA,
  TIPOS_OCORRENCIA,
  useHistoricoAteste,
} from './fiscalizacao'

/** Histórico do contrato no mês da fatura, para instruir e anexar ao ateste (pode ser impresso ou salvo em PDF). */
const props = defineProps<{ id: number; atesteId: number }>()
const tipos = useTiposDocumento()
const consulta = useHistoricoAteste(() => props.atesteId)
const h = computed(() => consulta.data.value ?? null)

function imprimir() {
  window.print()
}

const { linhas: resultados, ordenacao: ordenacaoResultados } = useOrdenacao(() => h.value?.ateste.resultados, {
  indicador: (r) => r.indicador,
  meta: (r) => r.meta,
  resultado: (r) => r.resultado,
  glosa: (r) => r.percentualGlosa,
  justificativa: (r) => r.justificativa,
})
const { linhas: designados, ordenacao: ordenacaoDesignados } = useOrdenacao(() => h.value?.designados, {
  funcao: (d) => d.descricaoPapel,
  servidor: (d) => d.nome,
  ato: (d) => d.atoDesignacao,
  periodo: (d) => d.dataInicio,
})
const { linhas: ocorrencias, ordenacao: ordenacaoOcorrencias } = useOrdenacao(() => h.value?.ocorrencias, {
  numero: (o) => chaveNumeroAno(o.numeroFormatado),
  data: (o) => o.dataOcorrencia,
  tipo: (o) => TIPOS_OCORRENCIA[o.tipo],
  assunto: (o) => o.assunto,
  gravidade: (o) => GRAVIDADES[o.gravidade],
  situacao: (o) => o.situacao,
})
const { linhas: processos, ordenacao: ordenacaoProcessos } = useOrdenacao(() => h.value?.processos, {
  processo: (p) => p.dataAbertura,
  infracao: (p) => p.infracao,
  fase: (p) => FASES[p.fase],
  sancao: (p) => SANCOES[p.sancaoAplicada ?? p.sancaoProposta],
})
const { linhas: atestesAnteriores, ordenacao: ordenacaoAtestes } = useOrdenacao(() => h.value?.atestesAnteriores, {
  mes: (a) => a.competencia,
  documento: (a) => a.documento,
  valor: (a) => a.valorDocumento,
  glosas: (a) => a.glosaTotal,
  atestado: (a) => a.valorAtestado,
  pagar: (a) => a.valorAPagar,
})
</script>

<template>
  <section class="q-gutter-y-md historico">
    <header class="nao-imprimir">
      <q-btn flat dense no-caps color="primary" icon="sym_r_arrow_back" label="Voltar para o contrato" :to="`/contratos/${id}`" />
    </header>

    <p v-if="consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="consulta.error.value" class="texto-alerta">Não foi possível carregar: {{ consulta.error.value.message }}</p>

    <template v-else-if="h">
      <div class="row items-start justify-between">
        <div>
          <p class="sobretitulo">Contratos · Histórico para o ateste</p>
          <h1 class="titulo-pagina">
            Contrato {{ h.contrato.numeroFormatado }} · {{ formatarCompetencia(h.ateste.competencia) }}
          </h1>
        </div>
        <q-btn class="nao-imprimir" unelevated color="primary" icon="sym_r_print" label="Imprimir ou salvar em PDF" @click="imprimir" />
      </div>

      <div class="bloco bg-creme">
        <div><span class="texto-secundario">Unidade Gestora</span> {{ h.contrato.unidadeGestora }}</div>
        <div><span class="texto-secundario">Processo</span> <span class="codigo">{{ h.contrato.processoAdministrativo }}</span></div>
        <div>
          <span class="texto-secundario">Contratada</span>
          {{ h.contrato.fornecedores.map((f) => `${f.nome} (${formatarDocumento(f.documento)})`).join('; ') }}
        </div>
        <div>
          <span class="texto-secundario">Vigência</span> {{ formatarData(h.contrato.dataInicioVigencia) }} a
          {{ formatarData(h.contrato.dataFinalAtual) }}
        </div>
        <div><span class="texto-secundario">Valor atualizado</span> {{ formatarMoeda(h.contrato.valorAtual) }}</div>
        <div class="objeto"><span class="texto-secundario">Objeto</span> {{ h.contrato.objeto }}</div>
      </div>

      <h2 class="secao">1. Documento atestado</h2>
      <table class="tabela">
        <tbody>
          <tr><th>Documento</th><td>{{ tipos.nome(h.ateste.tipoDocumento, h.ateste.dataEmissao) }} {{ h.ateste.numeroDocumento }}<template v-if="h.ateste.dataEmissao">, emitido em {{ formatarData(h.ateste.dataEmissao) }}</template></td></tr>
          <tr><th>Período do serviço</th><td>{{ formatarData(h.inicioCompetencia) }} a {{ formatarData(h.fimCompetencia) }}</td></tr>
          <tr><th>Valor do documento</th><td class="codigo">{{ formatarMoeda(h.ateste.valorDocumento) }}</td></tr>
          <tr><th>Glosa do IMR</th><td><span class="codigo">{{ formatarPercentual(h.ateste.percentualGlosaImr) }} = {{ formatarMoeda(h.ateste.valorGlosaImr) }}</span>
            <span v-if="h.contrato.glosaMaximaPercentual" class="texto-secundario">(limite do contrato: {{ formatarPercentual(h.contrato.glosaMaximaPercentual) }})</span></td></tr>
          <tr v-if="h.ateste.glosaAdicional"><th>Glosa adicional</th><td><span class="codigo">{{ formatarMoeda(h.ateste.glosaAdicional) }}</span> · {{ h.ateste.motivoGlosaAdicional }}</td></tr>
          <tr><th>Valor atestado</th><td class="codigo"><strong>{{ formatarMoeda(h.ateste.valorAtestado) }}</strong></td></tr>
          <template v-if="h.ateste.descontosMulta.length">
            <tr v-for="d in h.ateste.descontosMulta" :key="d.processoId">
              <th>Desconto de multa</th>
              <td><span class="codigo">{{ formatarMoeda(d.valor) }}</span> · processo {{ d.processoAdministrativo ?? 'sem número' }} (multa de {{ formatarMoeda(d.valorMulta) }})</td>
            </tr>
            <tr><th>Valor a pagar</th><td class="codigo"><strong>{{ formatarMoeda(h.ateste.valorAPagar) }}</strong></td></tr>
          </template>
          <tr><th>Situação</th><td>
            <template v-if="h.ateste.situacao === 'ATESTADO'">
              Atestado por {{ descreverAutor(h.ateste.responsavel, h.ateste.atestadoPorDirecao) }}
              em {{ h.ateste.dataAteste ? formatarData(h.ateste.dataAteste) : '' }}
            </template>
            <template v-else>Rascunho, ainda não atestado</template>
          </td></tr>
          <tr v-if="h.ateste.observacao"><th>Observação</th><td>{{ h.ateste.observacao }}</td></tr>
        </tbody>
      </table>

      <template v-if="h.ateste.resultados.length">
        <h2 class="secao">2. Avaliação do IMR no mês</h2>
        <table class="tabela">
          <thead><tr><ThOrdenavel :ordenacao="ordenacaoResultados" chave="indicador">Indicador</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoResultados" chave="meta">Meta</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoResultados" chave="resultado">Resultado</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoResultados" chave="glosa">Glosa</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoResultados" chave="justificativa">Justificativa</ThOrdenavel></tr></thead>
          <tbody>
            <tr v-for="r in resultados" :key="r.indicadorId">
              <td>{{ r.indicador }}</td>
              <td>{{ r.meta }}</td>
              <td class="codigo">{{ r.resultado.toLocaleString('pt-BR') }} {{ r.unidadeMedida ?? '' }}</td>
              <td class="codigo">{{ formatarPercentual(r.percentualGlosa) }}</td>
              <td>{{ r.justificativa ?? '—' }}</td>
            </tr>
          </tbody>
        </table>
      </template>

      <h2 class="secao">{{ h.ateste.resultados.length ? 3 : 2 }}. Gestor e fiscais designados no mês</h2>
      <p v-if="!h.designados.length" class="texto-alerta">Nenhum servidor designado no período.</p>
      <table v-else class="tabela">
        <thead><tr><ThOrdenavel :ordenacao="ordenacaoDesignados" chave="funcao">Função</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoDesignados" chave="servidor">Servidor</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoDesignados" chave="ato">Ato de designação</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoDesignados" chave="periodo">Período</ThOrdenavel></tr></thead>
        <tbody>
          <tr v-for="d in designados" :key="d.id">
            <td>{{ d.descricaoPapel }}</td>
            <td>{{ d.nome }} <span v-if="d.identificacao" class="texto-secundario">{{ d.identificacao }}</span></td>
            <td>{{ d.atoDesignacao ?? '—' }}</td>
            <td>{{ d.dataInicio ? formatarData(d.dataInicio) : '—' }} a {{ d.dataFim ? formatarData(d.dataFim) : 'atual' }}</td>
          </tr>
        </tbody>
      </table>

      <h2 class="secao">{{ h.ateste.resultados.length ? 4 : 3 }}. Ocorrências do mês e pendentes</h2>
      <p v-if="!h.ocorrencias.length" class="texto-secundario">Nenhuma ocorrência no mês nem pendente.</p>
      <table v-else class="tabela">
        <thead><tr><ThOrdenavel :ordenacao="ordenacaoOcorrencias" chave="numero">Nº</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoOcorrencias" chave="data">Data</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoOcorrencias" chave="tipo">Tipo</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoOcorrencias" chave="assunto">Assunto</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoOcorrencias" chave="gravidade">Gravidade</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoOcorrencias" chave="situacao">Situação</ThOrdenavel></tr></thead>
        <tbody>
          <tr v-for="o in ocorrencias" :key="o.id">
            <td class="codigo">{{ o.numeroFormatado }}</td>
            <td>{{ formatarData(o.dataOcorrencia) }}</td>
            <td>{{ TIPOS_OCORRENCIA[o.tipo] }}</td>
            <td>{{ o.assunto }}<div class="texto-secundario">{{ o.descricao }}</div></td>
            <td>{{ GRAVIDADES[o.gravidade] }}</td>
            <td>
              {{ SITUACOES_OCORRENCIA[o.situacao] }}
              <span v-if="o.dataEncerramento">em {{ formatarData(o.dataEncerramento) }}</span>
              <span v-else-if="o.prazoVencido" class="texto-alerta">(prazo vencido em {{ formatarData(o.prazoRegularizacao!) }})</span>
            </td>
          </tr>
        </tbody>
      </table>

      <h2 class="secao">{{ h.ateste.resultados.length ? 5 : 4 }}. Processos sancionatórios</h2>
      <p v-if="!h.processos.length" class="texto-secundario">Nenhum processo em andamento ou decidido no mês.</p>
      <table v-else class="tabela">
        <thead><tr><ThOrdenavel :ordenacao="ordenacaoProcessos" chave="processo">Processo</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoProcessos" chave="infracao">Infração</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoProcessos" chave="fase">Fase</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoProcessos" chave="sancao">Sanção</ThOrdenavel></tr></thead>
        <tbody>
          <tr v-for="p in processos" :key="p.id">
            <td class="codigo">{{ p.processoAdministrativo ?? '—' }}<div class="texto-secundario">aberto em {{ formatarData(p.dataAbertura) }}</div></td>
            <td>Art. 155, {{ p.infracao }}: {{ p.descricaoInfracao }}</td>
            <td>{{ FASES[p.fase] }}</td>
            <td>
              <template v-if="p.sancaoAplicada">{{ SANCOES[p.sancaoAplicada] }}</template>
              <template v-else>Proposta: {{ SANCOES[p.sancaoProposta] }}</template>
              <div v-if="p.valorMulta">Multa {{ formatarMoeda(p.valorMulta) }}</div>
            </td>
          </tr>
        </tbody>
      </table>
      <p v-if="h.multasADescontar" class="aviso aviso--alerta">
        <q-icon name="sym_r_warning" />Multas ainda a lançar em ateste (saldo após os atestes fechados): {{ formatarMoeda(h.multasADescontar) }}.
      </p>

      <template v-if="h.atestesAnteriores.length">
        <h2 class="secao">{{ h.ateste.resultados.length ? 6 : 5 }}. Atestes anteriores</h2>
        <table class="tabela">
          <thead><tr><ThOrdenavel :ordenacao="ordenacaoAtestes" chave="mes">Mês</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoAtestes" chave="documento">Documento</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoAtestes" chave="valor">Valor</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoAtestes" chave="glosas">Glosas</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoAtestes" chave="atestado">Atestado</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoAtestes" chave="pagar">A pagar</ThOrdenavel></tr></thead>
          <tbody>
            <tr v-for="a in atestesAnteriores" :key="a.id">
              <td>{{ formatarCompetencia(a.competencia) }}</td>
              <td>{{ a.documento }}</td>
              <td class="codigo">{{ formatarMoeda(a.valorDocumento) }}</td>
              <td class="codigo">{{ formatarMoeda(a.glosaTotal) }}</td>
              <td class="codigo">{{ formatarMoeda(a.valorAtestado) }}{{ a.situacao === 'RASCUNHO' ? ' (rascunho)' : '' }}</td>
              <td class="codigo">{{ formatarMoeda(a.valorAPagar) }}</td>
            </tr>
          </tbody>
        </table>
      </template>

      <p class="texto-secundario rodape">
        Gerado pelo GRP em {{ new Date(h.geradoEm).toLocaleString('pt-BR') }}. Base: Lei 14.133/2021, arts. 117, 140 e 155 a 163.
      </p>
    </template>
  </section>
</template>

<style scoped>
.historico { max-width: 1000px; }
.bloco { display: flex; flex-wrap: wrap; gap: 0.4rem 2rem; padding: 0.75rem 1rem; border-radius: 8px; border-left: 4px solid var(--grp-interface); }
.objeto { flex-basis: 100%; }
.secao { font-size: 1.05rem; margin: 1.25rem 0 0.4rem; color: var(--grp-primario); border-bottom: 1px solid var(--grp-interface); padding-bottom: 0.2rem; }
.tabela { width: 100%; border-collapse: collapse; font-size: 0.9rem; }
.tabela th { text-align: left; font-weight: 600; vertical-align: top; padding: 0.3rem 0.5rem; border-bottom: 2px solid var(--grp-interface); }
.tabela tbody th { border-bottom: 1px solid var(--grp-divisoria); width: 12rem; }
.tabela td { padding: 0.3rem 0.5rem; border-bottom: 1px solid var(--grp-divisoria); vertical-align: top; }
.rodape { margin-top: 1.5rem; font-size: 0.8rem; }
@media print {
  .nao-imprimir { display: none !important; }
  .historico { max-width: none; }
}
</style>

<style>
@media print {
  .q-header, .q-drawer, .q-footer { display: none !important; }
  .q-page-container { padding: 0 !important; }
}
</style>

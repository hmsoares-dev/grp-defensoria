<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'
import { formatarData, formatarMoeda, hojeIso } from '../receita/formato'
import { useNumeroRegra } from '../tabelas/regras'
import {
  agruparPorEtapa,
  type Obra,
  URL_MODELO_PLANILHA_FARO,
  useExcluirPlanilha,
  useImportarPlanilha,
  usePlanilha,
} from './obras'

/**
 * Planilha orçamentária contratada (FARO do TCE-SP): a contratada entrega a planilha no leiaute de 13 colunas,
 * o GRP importa, confere as contas e gera o arquivo para o FARO na aba Envio ao TCE-SP.
 */
const props = defineProps<{ obra: Obra }>()
const $q = useQuasar()
const { editar: podeEditar, completo: podeExcluir } = useAcesso('obras')

const obraId = computed(() => props.obra.id)
const planilha = usePlanilha(obraId)
const importar = useImportarPlanilha(obraId)
const excluir = useExcluirPlanilha(obraId)

const prazoFaro = useNumeroRegra('OBRA_FARO_PRAZO', hojeIso())

const arquivo = ref<File | null>(null)
const erro = ref<string | null>(null)
const aviso = ref<string | null>(null)

const grupos = computed(() => agruparPorEtapa(planilha.data.value?.itens ?? []))
const temItens = computed(() => (planilha.data.value?.itens.length ?? 0) > 0)
const numero = (v: number) => v.toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })

async function enviarArquivo() {
  erro.value = null
  aviso.value = null
  if (!arquivo.value) return void (erro.value = 'Escolha o arquivo da planilha (.xlsx ou .xls).')
  try {
    const r = await importar.mutateAsync(arquivo.value)
    arquivo.value = null
    aviso.value = `Planilha importada: ${r.itens.length} item(ns), preço total ${formatarMoeda(r.precoTotal)}.`
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível importar a planilha.'
  }
}

function confirmarImportacao() {
  if (!temItens.value) return void enviarArquivo()
  $q.dialog({
    title: 'Trocar a planilha?',
    message: 'A planilha atual será substituída inteira pela do arquivo escolhido.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Trocar', unelevated: true, color: 'primary' },
  }).onOk(enviarArquivo)
}

function confirmarExclusao() {
  $q.dialog({
    title: 'Excluir a planilha orçamentária?',
    message: 'Os itens importados serão apagados do GRP. Os envios já registrados continuam guardados.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync()
      aviso.value = 'Planilha excluída.'
    } catch (e) {
      erro.value = e instanceof ErroApi ? e.message : 'Não foi possível excluir.'
    }
  })
}
</script>

<template>
  <section class="q-gutter-y-md">
    <p class="texto-secundario q-my-none">
      Planilha orçamentária contratada, no leiaute do FARO do TCE-SP (13 colunas: fonte, data-base, etapa, sub-etapa,
      código, descrição, unidade, quantidade, custo unitário e total sem BDI, BDI, preço unitário e total com BDI). O
      FARO é obrigatório para contratos acima de {{ planilha.data.value ? formatarMoeda(planilha.data.value.limiteFaro) : 'um valor' }} e deve ser enviado<template v-if="prazoFaro"> em até {{ prazoFaro }} dias corridos</template> depois do Ajuste.
    </p>

    <template v-if="planilha.data.value">
      <p v-if="planilha.data.value.exigeFaro" class="aviso">
        <q-icon name="sym_r_info" />Este contrato passa de {{ formatarMoeda(planilha.data.value.limiteFaro) }}: o TCE-SP exige a planilha no FARO.
      </p>

      <div v-if="podeEditar" class="importar bg-creme row items-center q-col-gutter-md">
        <q-file
          v-model="arquivo"
          class="col-12 col-md-6"
          accept=".xlsx,.xls"
          label="Planilha da contratada (.xlsx ou .xls)"
          outlined
          dense
          clearable
        >
          <template #prepend><q-icon name="sym_r_upload_file" /></template>
        </q-file>
        <div class="col-12 col-md-6 row q-gutter-sm">
          <q-btn
            unelevated
            color="primary"
            no-caps
            icon="sym_r_upload"
            :label="temItens ? 'Trocar planilha' : 'Importar planilha'"
            :loading="importar.isPending.value"
            @click="confirmarImportacao"
          />
          <q-btn flat color="primary" no-caps icon="sym_r_download" label="Baixar modelo" :href="URL_MODELO_PLANILHA_FARO" />
        </div>
      </div>

      <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" />{{ aviso }}</p>
      <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>

      <p v-if="!temItens" class="vazio">
        Nenhuma planilha importada. Peça à contratada a planilha no leiaute do FARO (use “Baixar modelo”).
      </p>
      <template v-else>
        <div class="row q-gutter-md">
          <div class="cartao">
            <span class="texto-secundario">Itens</span><strong>{{ planilha.data.value.itens.length }}</strong>
          </div>
          <div class="cartao">
            <span class="texto-secundario">Custo total (sem BDI)</span>
            <strong>{{ formatarMoeda(planilha.data.value.custoTotal) }}</strong>
          </div>
          <div class="cartao">
            <span class="texto-secundario">Preço total (com BDI)</span>
            <strong>{{ formatarMoeda(planilha.data.value.precoTotal) }}</strong>
          </div>
          <div class="cartao">
            <span class="texto-secundario">Valor inicial do contrato</span>
            <strong>{{ formatarMoeda(obra.contrato.valorOriginal) }}</strong>
          </div>
        </div>
        <p class="texto-secundario q-my-none">
          Arquivo {{ planilha.data.value.arquivo }}
          <template v-if="planilha.data.value.importadaEm">
            · importado por {{ planilha.data.value.importadaPor }} em
            {{ formatarData(planilha.data.value.importadaEm.slice(0, 10)) }}
          </template>
          <q-btn
            v-if="podeExcluir"
            flat
            dense
            no-caps
            color="primary"
            icon="sym_r_delete"
            label="Excluir planilha"
            class="q-ml-sm"
            @click="confirmarExclusao"
          />
        </p>
        <ul v-if="planilha.data.value.avisos.length" class="avisos" aria-label="Conferência da planilha">
          <li v-for="a in planilha.data.value.avisos" :key="a"><q-icon name="sym_r_warning" color="warning" /> {{ a }}</li>
        </ul>

        <div class="tabela-rolagem">
          <q-markup-table flat bordered dense class="tabela-grp tabela-planilha">
            <thead>
              <tr>
                <th class="text-left">Código</th>
                <th class="text-left">Descrição</th>
                <th class="text-left">Fonte</th>
                <th class="text-left">Un.</th>
                <th class="text-right">Qtde</th>
                <th class="text-right">Custo unit.</th>
                <th class="text-right">Custo total</th>
                <th class="text-right">BDI %</th>
                <th class="text-right">Preço unit.</th>
                <th class="text-right">Preço total</th>
              </tr>
            </thead>
            <tbody>
              <template v-for="g in grupos" :key="g.etapa">
                <tr class="linha-etapa">
                  <td colspan="6">{{ g.etapa }}</td>
                  <td class="text-right codigo">{{ numero(g.custoTotal) }}</td>
                  <td></td>
                  <td></td>
                  <td class="text-right codigo">{{ numero(g.precoTotal) }}</td>
                </tr>
                <tr v-for="(i, n) in g.itens" :key="`${g.etapa}-${n}`">
                  <td class="codigo">{{ i.codigo }}</td>
                  <td class="quebra">
                    {{ i.descricao }}
                    <div class="texto-secundario pequeno">{{ i.subetapa }} · data-base {{ i.dataBase }}</div>
                  </td>
                  <td>{{ i.fonte }}</td>
                  <td>{{ i.unidade }}</td>
                  <td class="text-right codigo">{{ numero(i.quantidade) }}</td>
                  <td class="text-right codigo">{{ numero(i.custoUnitario) }}</td>
                  <td class="text-right codigo">{{ numero(i.custoTotal) }}</td>
                  <td class="text-right codigo">{{ numero(i.bdi) }}</td>
                  <td class="text-right codigo">{{ numero(i.precoUnitario) }}</td>
                  <td class="text-right codigo">{{ numero(i.precoTotal) }}</td>
                </tr>
              </template>
              <tr class="linha-total">
                <td colspan="6">Total</td>
                <td class="text-right codigo">{{ numero(planilha.data.value.custoTotal) }}</td>
                <td></td>
                <td></td>
                <td class="text-right codigo">{{ numero(planilha.data.value.precoTotal) }}</td>
              </tr>
            </tbody>
          </q-markup-table>
        </div>
        <p class="texto-secundario q-my-none">
          Para gerar o arquivo do FARO e registrar o envio, use a aba Envio ao TCE-SP.
        </p>
      </template>
    </template>
    <p v-else-if="planilha.isPending.value" class="texto-secundario">Carregando…</p>
  </section>
</template>

<style scoped>
.importar {
  padding: 0.75rem 1rem 1rem;
  border-radius: 8px;
  border: 1px solid var(--grp-interface);
  margin-left: 0;
}
.cartao {
  display: flex;
  flex-direction: column;
  padding: 0.5rem 1rem;
  border: 1px solid var(--grp-interface);
  border-radius: 8px;
  min-width: 180px;
}
.avisos { margin: 0; padding-left: 0; list-style: none; }
.avisos li { margin: 0.25rem 0; }
.tabela-rolagem { overflow-x: auto; }
.linha-etapa td { font-weight: 600; background: var(--grp-fundo-creme); }
.linha-total td { font-weight: 700; border-top: 2px solid var(--grp-interface); }
.quebra { white-space: normal; min-width: 260px; }
.pequeno { font-size: 0.75rem; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>

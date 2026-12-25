<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { formatarData, hojeIso } from '../receita/formato'
import { type AliquotaTributo, aliquotaEm, formatarAliquota, lerAliquota, type TributoRetencao, useEncerrarTributo, useSalvarTributo, useTributosRetencao } from './tributos'

/** Impostos que podem ser retidos no pagamento, com a alíquota de cada período. O que já foi pago não muda. */
const $q = useQuasar()
const consulta = useTributosRetencao()
const salvar = useSalvarTributo()
const encerrar = useEncerrarTributo()
const hoje = hojeIso()
const podeAlterar = computed(() => consulta.data.value?.podeAlterar === true)
const tributos = computed(() =>
  (consulta.data.value?.tributos ?? []).map((t) => ({
    t, atual: aliquotaEm(t, hoje), marcada: t.vigencias.find((v) => v.inicio > hoje),
  })),
)

const aberto = ref(false)
const editando = ref<TributoRetencao | null>(null)
/** 'aliquota' = inclusão ou nova alíquota; 'fim' = deixa de ser usado. */
const modo = ref<'aliquota' | 'fim'>('aliquota')
const form = reactive({ nome: '', descricao: '', aliquota: '', inicio: hoje, motivo: '' })
const erro = ref<string | null>(null)

function abrir(t: TributoRetencao | null, m: 'aliquota' | 'fim' = 'aliquota') {
  editando.value = t
  modo.value = m
  Object.assign(form, { nome: '', descricao: '', aliquota: '', inicio: hoje, motivo: '' })
  erro.value = null
  aberto.value = true
}

async function enviar() {
  const t = editando.value
  const n = lerAliquota(form.aliquota)
  if (!t && !form.nome.trim()) return void (erro.value = 'Informe o nome.')
  if (!form.inicio) return void (erro.value = 'Informe a data.')
  if (modo.value === 'aliquota' && Number.isNaN(n)) return void (erro.value = 'Informe a alíquota de 0 a 100, com até 4 casas decimais.')
  if (modo.value === 'aliquota' && !form.motivo.trim()) return void (erro.value = 'Informe o motivo ou a norma.')
  try {
    if (modo.value === 'fim') await encerrar.mutateAsync({ id: t!.id, aPartirDe: form.inicio })
    else {
      await salvar.mutateAsync({
        id: t?.id ?? null, nome: form.nome.trim(), descricao: form.descricao.trim() || null,
        vigencia: { aliquota: n, inicio: form.inicio, motivo: form.motivo.trim() },
      })
    }
    aberto.value = false
    $q.notify({ message: 'Salvo.', color: 'primary', icon: 'sym_r_check_circle', timeout: 2000 })
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

const colunas = colunasOrdenaveis([
  { name: 'aliquota', label: 'Alíquota', field: 'aliquota', align: 'right' as const },
  { name: 'inicio', label: 'Início', field: 'inicio', align: 'left' as const },
  { name: 'fim', label: 'Fim', field: (v: AliquotaTributo) => v.fim ?? '9999', align: 'left' as const },
  { name: 'motivo', label: 'Motivo', field: 'motivo', align: 'left' as const },
  { name: 'registro', label: 'Registrada por', field: 'registradoPor', align: 'left' as const },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between q-gutter-sm">
      <div>
        <p class="sobretitulo">Tabelas</p>
        <h1 class="titulo-pagina">Retenção de impostos</h1>
      </div>
      <q-btn v-if="podeAlterar" unelevated color="primary" icon="sym_r_add" label="Incluir imposto" @click="abrir(null)" />
    </header>
    <p class="texto-secundario q-mb-none">
      Impostos que podem ser retidos no pagamento a fornecedores. A alíquota daqui é a sugestão: ao registrar o pagamento,
      ela pode ser trocada pela da nota fiscal.
    </p>
    <p v-if="consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="consulta.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar os impostos.</p>
    <q-card v-for="{ t, atual, marcada } in tributos" :key="t.id" flat bordered>
      <q-card-section class="row items-start justify-between q-col-gutter-md">
        <div class="col-12 col-sm">
          <h2 class="titulo-imposto">{{ t.nome }}</h2>
          <p v-if="t.descricao" class="texto-secundario q-mb-sm">{{ t.descricao }}</p>
          <p class="q-mb-none">
            <template v-if="atual"><strong>{{ formatarAliquota(atual.aliquota) }}%</strong>, desde {{ formatarData(atual.inicio) }}<template v-if="atual.fim"> até {{ formatarData(atual.fim) }}</template></template>
            <template v-else>Fora de uso</template>
          </p>
          <p v-if="marcada" class="q-mb-none">A partir de {{ formatarData(marcada.inicio) }}: <strong>{{ formatarAliquota(marcada.aliquota) }}%</strong></p>
        </div>
        <div v-if="podeAlterar && !marcada" class="col-auto q-gutter-sm">
          <q-btn outline color="primary" icon="sym_r_edit" label="Mudar alíquota" :aria-label="`Mudar alíquota: ${t.nome}`" @click="abrir(t)" />
          <q-btn v-if="atual && !atual.fim" flat color="primary" label="Encerrar" :aria-label="`Encerrar: ${t.nome}`" @click="abrir(t, 'fim')" />
        </div>
      </q-card-section>
      <q-expansion-item :label="`Histórico (${t.vigencias.length})`" header-class="texto-secundario" dense>
        <q-table class="tabela-grp" flat dense :rows="t.vigencias" :columns="colunas" row-key="id" hide-bottom :pagination="{ rowsPerPage: 0 }">
          <template #body="{ row: v }: { row: AliquotaTributo }">
            <q-tr>
              <q-td class="text-right">{{ formatarAliquota(v.aliquota) }}%</q-td>
              <q-td class="text-no-wrap">{{ formatarData(v.inicio) }}</q-td>
              <q-td class="text-no-wrap">{{ v.fim ? formatarData(v.fim) : 'Sem fim' }}</q-td>
              <q-td class="quebra">{{ v.motivo }}</q-td>
              <q-td>{{ v.registradoPor === 'migracao' ? 'Instalação do GRP' : v.registradoPor }}</q-td>
            </q-tr>
          </template>
        </q-table>
      </q-expansion-item>
    </q-card>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-imposto">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-imposto" class="titulo-dialogo">{{ !editando ? 'Incluir imposto' : modo === 'fim' ? `Encerrar ${editando.nome}` : `Mudar alíquota: ${editando.nome}` }}</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md q-pt-none">
            <template v-if="!editando">
              <q-input v-model="form.nome" class="col-12" label="Nome *" maxlength="100" outlined dense />
              <q-input v-model="form.descricao" class="col-12" type="textarea" autogrow label="Quando se aplica" maxlength="500" outlined dense />
            </template>
            <q-input v-if="modo === 'aliquota'" v-model="form.aliquota" class="col-6" label="Alíquota *" suffix="%" inputmode="decimal" outlined dense />
            <q-input v-model="form.inicio" class="col-6" type="date" stack-label :label="modo === 'fim' ? 'Deixa de ser usado em *' : 'Vale a partir de *'" :min="hoje" outlined dense />
            <q-input v-if="modo === 'aliquota'" v-model="form.motivo" class="col-12" type="textarea" rows="2" label="Motivo ou norma *" maxlength="500" outlined dense />
            <div v-if="erro" class="col-12"><p role="alert" class="aviso aviso--alerta q-mb-none"><q-icon name="sym_r_error" />{{ erro }}</p></div>
          </q-card-section>
          <q-card-actions align="right" class="q-pa-md">
            <q-btn v-close-popup outline color="primary" label="Cancelar" />
            <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="salvar.isPending.value || encerrar.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 560px; }
.titulo-imposto { font-size: 1rem; font-weight: 700; margin: 0; color: var(--grp-primario); }
.quebra { white-space: normal; overflow-wrap: anywhere; }
</style>

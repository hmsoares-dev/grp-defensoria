<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useUsuarioAtual } from '../inicio/usuario'
import { formatarData, hojeIso } from '../receita/formato'
import {
  type Clima,
  CLIMAS,
  type DadosRegistroDiario,
  type Obra,
  type RegistroDiario,
  useDiario,
  useExcluirRegistroDiario,
  useSalvarRegistroDiario,
} from './obras'

/** Diário de obra (gestão interna): um registro por dia com tempo, equipe, atividades e ocorrências. */
const props = defineProps<{ obra: Obra }>()
const $q = useQuasar()
const usuario = useUsuarioAtual()
const perfis = computed(() => usuario.data.value?.perfis ?? [])
const podeEditar = computed(() => perfis.value.some((p) => p !== 'CONSULTA'))
const podeExcluir = computed(() => perfis.value.some((p) => p === 'GESTOR' || p === 'ADMINISTRADOR'))

const obraId = computed(() => props.obra.id)
const diario = useDiario(obraId)
const salvar = useSalvarRegistroDiario(obraId)
const excluir = useExcluirRegistroDiario(obraId)

const dialogo = ref(false)
const editando = ref<number | null>(null)
const vazio = (): DadosRegistroDiario => ({
  data: hojeIso(),
  climaManha: 'BOM',
  climaTarde: 'BOM',
  trabalhadores: 0,
  atividades: '',
  ocorrencias: null,
  responsavel: null,
})
const form = ref<DadosRegistroDiario>(vazio())
const erro = ref<string | null>(null)
const erroDialogo = ref<string | null>(null)
const aviso = ref<string | null>(null)
const filtro = ref('')

const clima = (c: Clima) => CLIMAS.find((x) => x.value === c)!
const registros = computed(() => {
  const t = filtro.value.trim().toLowerCase()
  const lista = diario.data.value ?? []
  return t
    ? lista.filter((r) => `${r.atividades} ${r.ocorrencias ?? ''} ${r.responsavel ?? ''}`.toLowerCase().includes(t))
    : lista
})
const comOcorrencia = computed(() => (diario.data.value ?? []).filter((r) => r.ocorrencias).length)
const diasImpraticaveis = computed(
  () => (diario.data.value ?? []).filter((r) => r.climaManha === 'IMPRATICAVEL' && r.climaTarde === 'IMPRATICAVEL').length,
)

function novo() {
  editando.value = null
  form.value = vazio()
  erroDialogo.value = null
  dialogo.value = true
}

function editar(r: RegistroDiario) {
  editando.value = r.id
  form.value = {
    data: r.data,
    climaManha: r.climaManha,
    climaTarde: r.climaTarde,
    trabalhadores: r.trabalhadores,
    atividades: r.atividades,
    ocorrencias: r.ocorrencias,
    responsavel: r.responsavel,
  }
  erroDialogo.value = null
  dialogo.value = true
}

async function gravar() {
  erroDialogo.value = null
  if (!form.value.atividades.trim()) return void (erroDialogo.value = 'Descreva as atividades do dia.')
  try {
    const r = await salvar.mutateAsync({
      id: editando.value,
      dados: { ...form.value, trabalhadores: Number(form.value.trabalhadores) || 0, ocorrencias: form.value.ocorrencias || null, responsavel: form.value.responsavel || null },
    })
    dialogo.value = false
    aviso.value = `Registro de ${formatarData(r.data)} salvo.`
  } catch (e) {
    erroDialogo.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar o registro.'
  }
}

function confirmarExclusao(r: RegistroDiario) {
  erro.value = null
  $q.dialog({
    title: `Excluir o registro de ${formatarData(r.data)}?`,
    message: 'O registro do diário será apagado.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync(r.id)
      aviso.value = `Registro de ${formatarData(r.data)} excluído.`
    } catch (e) {
      erro.value = e instanceof ErroApi ? e.message : 'Não foi possível excluir.'
    }
  })
}
</script>

<template>
  <section class="q-gutter-y-md">
    <p class="texto-secundario q-my-none">
      Diário de obra: um registro por dia com o tempo, a equipe, o que foi feito e as ocorrências. Controle interno:
      o TCE-SP não pede o diário.
    </p>

    <div class="row items-center q-col-gutter-md">
      <q-input v-model="filtro" class="col-12 col-md-5" label="Procurar nas atividades e ocorrências" outlined dense clearable>
        <template #prepend><q-icon name="sym_r_search" /></template>
      </q-input>
      <div class="col texto-secundario">
        {{ diario.data.value?.length ?? 0 }} registro(s) · {{ comOcorrencia }} com ocorrência · {{ diasImpraticaveis }} dia(s) impraticável(is)
      </div>
      <div class="col-auto">
        <q-btn v-if="podeEditar" unelevated color="primary" no-caps icon="sym_r_add" label="Novo registro" @click="novo" />
      </div>
    </div>

    <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" />{{ aviso }}</p>
    <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>

    <p v-if="diario.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="!registros.length" class="vazio">
      {{ filtro ? 'Nenhum registro encontrado.' : 'Nenhum registro no diário.' }}
    </p>
    <ol v-else class="registros">
      <li v-for="r in registros" :key="r.id" class="registro">
        <div class="row items-center justify-between">
          <strong>{{ formatarData(r.data) }}</strong>
          <div class="row items-center q-gutter-sm">
            <span class="texto-secundario">
              <q-icon :name="clima(r.climaManha).icone" /> manhã {{ clima(r.climaManha).label.toLowerCase() }}
              · <q-icon :name="clima(r.climaTarde).icone" /> tarde {{ clima(r.climaTarde).label.toLowerCase() }}
              · <q-icon name="sym_r_groups" /> {{ r.trabalhadores }} trabalhador(es)
            </span>
            <q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_edit" label="Editar" @click="editar(r)" />
            <q-btn v-if="podeExcluir" flat dense round color="negative" icon="sym_r_delete" :aria-label="`Excluir o registro de ${formatarData(r.data)}`" @click="confirmarExclusao(r)" />
          </div>
        </div>
        <p class="q-my-xs quebra">{{ r.atividades }}</p>
        <p v-if="r.ocorrencias" class="q-my-xs quebra ocorrencia"><q-icon name="sym_r_report" /> {{ r.ocorrencias }}</p>
        <p class="texto-secundario pequeno q-my-none">
          <template v-if="r.responsavel">Responsável: {{ r.responsavel }} · </template>
          registrado por {{ r.criadoPor }}
        </p>
      </li>
    </ol>

    <q-dialog v-model="dialogo">
      <q-card class="dialogo">
        <q-card-section>
          <h2 class="titulo-dialogo">{{ editando ? 'Editar registro do diário' : 'Novo registro do diário' }}</h2>
        </q-card-section>
        <q-card-section class="q-pt-none">
          <div class="row q-col-gutter-md">
            <q-input v-model="form.data" class="col-12 col-sm-4" type="date" stack-label label="Data *" outlined dense :max="hojeIso()" />
            <q-select v-model="form.climaManha" class="col-6 col-sm-4" :options="CLIMAS" emit-value map-options label="Tempo de manhã *" outlined dense />
            <q-select v-model="form.climaTarde" class="col-6 col-sm-4" :options="CLIMAS" emit-value map-options label="Tempo à tarde *" outlined dense />
            <q-input v-model.number="form.trabalhadores" class="col-12 col-sm-4" type="number" min="0" label="Trabalhadores na obra *" outlined dense />
            <q-input v-model="form.responsavel" class="col-12 col-sm-8" label="Responsável (engenheiro, fiscal…)" maxlength="150" outlined dense />
            <q-input v-model="form.atividades" class="col-12" type="textarea" autogrow label="Atividades do dia *" maxlength="4000" outlined dense />
            <q-input v-model="form.ocorrencias" class="col-12" type="textarea" autogrow label="Ocorrências (acidentes, paralisações, visitas, falta de material…)" maxlength="4000" outlined dense />
          </div>
          <p v-if="erroDialogo" role="alert" class="aviso aviso--alerta q-mt-md"><q-icon name="sym_r_error" />{{ erroDialogo }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" no-caps label="Cancelar" @click="dialogo = false" />
          <q-btn unelevated color="primary" no-caps label="Salvar" :loading="salvar.isPending.value" @click="gravar" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.registros { list-style: none; padding: 0; margin: 0; display: grid; gap: 0.75rem; }
.registro {
  border: 1px solid var(--grp-interface);
  border-left-width: 4px;
  border-radius: 8px;
  padding: 0.75rem 1rem;
}
.quebra { white-space: pre-wrap; }
.ocorrencia { color: var(--grp-alerta, #A1260D); }
.pequeno { font-size: 0.8rem; }
.dialogo { width: 720px; max-width: 95vw; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>

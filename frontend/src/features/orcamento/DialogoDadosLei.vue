<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { exercicios } from '../previsao/previsao'
import { type Loa, useAlterarLoa, useCriarLoa } from './orcamento'

/** Sem "loa": cria a LOA de um exercício. Com "loa": altera os dados da lei. */
const props = defineProps<{ loa?: Loa | null }>()
const aberto = defineModel<boolean>({ required: true })
const emit = defineEmits<{ salvo: [loa: Loa] }>()

const criar = useCriarLoa()
const alterar = useAlterarLoa()
const editando = computed(() => !!props.loa)
const salvando = computed(() => criar.isPending.value || alterar.isPending.value)

const form = reactive({ exercicio: new Date().getFullYear() + 1, numeroLei: '', dataLei: '', dataPublicacao: '', observacao: '' })
let versao: string | null = null
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

function preencher() {
  const l = props.loa
  versao = l?.versao ?? null
  Object.assign(form, {
    exercicio: l?.exercicio ?? new Date().getFullYear() + 1,
    numeroLei: l?.numeroLei ?? '',
    dataLei: l?.dataLei ?? '',
    dataPublicacao: l?.dataPublicacao ?? '',
    observacao: l?.observacao ?? '',
  })
  erros.value = {}
  erroGeral.value = null
}

async function salvar() {
  erroGeral.value = null
  erros.value = {}
  if (form.dataLei && form.dataPublicacao && form.dataPublicacao < form.dataLei) {
    erros.value.dataPublicacao = 'Não pode ser anterior à data da lei'
    return
  }
  const dados = {
    numeroLei: form.numeroLei.trim() || null,
    dataLei: form.dataLei || null,
    dataPublicacao: form.dataPublicacao || null,
    observacao: form.observacao.trim() || null,
  }
  try {
    const salva = props.loa
      ? await alterar.mutateAsync({ exercicio: props.loa.exercicio, versao: versao!, dados })
      : await criar.mutateAsync({ exercicio: form.exercicio, ...dados })
    emit('salvo', salva)
    aberto.value = false
  } catch (e) {
    erroGeral.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar. Tente novamente.'
    if (e instanceof ErroApi) erros.value = { ...e.campos }
  }
}
</script>

<template>
  <q-dialog v-model="aberto" @before-show="preencher">
    <q-card class="dialogo" role="dialog" aria-labelledby="titulo-dados-lei">
      <q-form novalidate @submit.prevent="salvar">
        <q-card-section>
          <h2 id="titulo-dados-lei" class="titulo-dialogo">
            {{ editando ? `Dados da LOA ${loa?.exercicio}` : 'Nova LOA' }}
          </h2>
          <p v-if="!editando" class="texto-secundario q-mb-none q-mt-sm">
            Os dados da lei podem ser preenchidos agora ou depois. Eles são obrigatórios só para publicar.
          </p>
        </q-card-section>
        <q-card-section class="q-gutter-y-md">
          <q-select
            v-if="!editando"
            v-model="form.exercicio"
            :options="exercicios()"
            label="Exercício *"
            outlined
            dense
          />
          <q-input
            v-model="form.numeroLei"
            label="Número da lei"
            placeholder="Ex.: 18.123"
            outlined
            dense
            maxlength="30"
            :error="!!erros.numeroLei"
            :error-message="erros.numeroLei"
          />
          <div class="row q-col-gutter-md">
            <q-input
              v-model="form.dataLei"
              class="col-6"
              type="date"
              label="Data da lei"
              stack-label
              outlined
              dense
              :error="!!erros.dataLei"
              :error-message="erros.dataLei"
            />
            <q-input
              v-model="form.dataPublicacao"
              class="col-6"
              type="date"
              label="Publicação no DOE"
              stack-label
              outlined
              dense
              :error="!!erros.dataPublicacao"
              :error-message="erros.dataPublicacao"
            />
          </div>
          <q-input
            v-model="form.observacao"
            label="Observação"
            type="textarea"
            autogrow
            outlined
            dense
            maxlength="500"
          />
          <p v-if="erroGeral" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGeral }}</p>
        </q-card-section>
        <q-card-actions align="right" class="q-pa-md">
          <q-btn v-close-popup outline color="primary" label="Cancelar" />
          <q-btn type="submit" unelevated color="primary" :label="editando ? 'Salvar' : 'Criar LOA'" :loading="salvando" />
        </q-card-actions>
      </q-form>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 560px; }
</style>

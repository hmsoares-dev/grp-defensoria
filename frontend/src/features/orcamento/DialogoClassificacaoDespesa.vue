<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { z } from 'zod'
import { ErroApi } from '../../api/cliente'
import { validar } from '../../componentes/validacao'
import { TIPOS_DESPESA, type TipoClassificacaoDespesa, useIncluirClassificacaoDespesa } from './orcamento'

const props = defineProps<{ tipo: TipoClassificacaoDespesa }>()
const aberto = defineModel<boolean>({ required: true })
const emit = defineEmits<{ salvo: [codigo: string] }>()

const config = computed(() => TIPOS_DESPESA[props.tipo])
const incluir = useIncluirClassificacaoDespesa()
const form = reactive({ codigo: '', descricao: '' })
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

function limpar() {
  Object.assign(form, { codigo: '', descricao: '' })
  erros.value = {}
  erroGeral.value = null
}

async function salvar() {
  erroGeral.value = null
  const esquema = z.object({
    codigo: z
      .string()
      .trim()
      .min(1, 'Informe o código')
      .regex(config.value.formato, `Use o formato ${config.value.exemplo}`),
    descricao: z.string().trim().min(1, 'Informe a descrição').max(300, 'No máximo 300 caracteres'),
  })
  erros.value = validar(esquema, form)
  if (Object.keys(erros.value).length) return
  try {
    const criado = await incluir.mutateAsync({
      tipo: props.tipo,
      codigo: form.codigo.trim(),
      descricao: form.descricao.trim(),
    })
    emit('salvo', criado.codigo)
    aberto.value = false
  } catch (e) {
    erroGeral.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar. Tente novamente.'
    if (e instanceof ErroApi) erros.value = { ...e.campos }
  }
}
</script>

<template>
  <q-dialog v-model="aberto" @before-show="limpar">
    <q-card class="dialogo" role="dialog" aria-labelledby="titulo-classificacao-despesa">
      <q-form novalidate @submit.prevent="salvar">
        <q-card-section>
          <h2 id="titulo-classificacao-despesa" class="titulo-dialogo">Adicionar {{ config.singular }}</h2>
        </q-card-section>
        <q-card-section class="q-gutter-y-md">
          <q-input
            v-model="form.codigo"
            label="Código *"
            outlined
            dense
            autofocus
            input-class="codigo"
            :placeholder="config.exemplo"
            :hint="`Formato ${config.exemplo}`"
            :error="!!erros.codigo"
            :error-message="erros.codigo"
          />
          <q-input
            v-model="form.descricao"
            label="Descrição *"
            outlined
            dense
            :error="!!erros.descricao"
            :error-message="erros.descricao"
          />
          <p v-if="erroGeral" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGeral }}</p>
        </q-card-section>
        <q-card-actions align="right" class="q-pa-md">
          <q-btn v-close-popup outline color="primary" label="Cancelar" />
          <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="incluir.isPending.value" />
        </q-card-actions>
      </q-form>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 540px; }
</style>

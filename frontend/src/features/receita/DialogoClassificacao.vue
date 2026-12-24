<script setup lang="ts">
import { useMutation, useQueryClient } from '@tanstack/vue-query'
import { computed, reactive, ref } from 'vue'
import { z } from 'zod'
import { ErroApi, postJson, putJson } from '../../api/cliente'
import { validar } from '../../componentes/validacao'
import { hojeIso } from './formato'

export type TipoClassificacao = 'natureza' | 'fonte'

/** Natureza de receita (analítica e vigência) ou fonte de recurso (ativa), como vem da API. */
export interface ItemClassificacao {
  id: number
  codigo: string
  descricao: string
  analitica?: boolean
  vigenciaInicio?: string
  vigenciaFim?: string | null
  ativa?: boolean
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

const CONFIG = {
  natureza: {
    nome: 'natureza de receita',
    caminho: '/naturezas-receita',
    formato: /^\d{4}\.\d{2}\.\d{2}$/,
    exemplo: '0000.00.00',
  },
  fonte: {
    nome: 'fonte de recurso',
    caminho: '/fontes-recurso',
    formato: /^\d{3}\.\d{3}\.\d{3}$/,
    exemplo: '000.000.000',
  },
} as const

function esquemaPara(tipo: TipoClassificacao) {
  const { formato, exemplo } = CONFIG[tipo]
  return z
    .object({
      codigo: z.string().trim().min(1, 'Informe o código').regex(formato, `Use o formato ${exemplo}`),
      descricao: z.string().trim().min(1, 'Informe a descrição').max(300, 'No máximo 300 caracteres'),
      analitica: z.boolean(),
      ativa: z.boolean(),
      vigenciaInicio: z.string(),
      vigenciaFim: z.string(),
    })
    .superRefine((d, ctx) => {
      if (tipo !== 'natureza') return
      if (!d.vigenciaInicio) {
        ctx.addIssue({ code: 'custom', path: ['vigenciaInicio'], message: 'Informe o início da vigência' })
      }
      if (d.vigenciaFim && d.vigenciaInicio && d.vigenciaFim < d.vigenciaInicio) {
        ctx.addIssue({ code: 'custom', path: ['vigenciaFim'], message: 'O fim não pode ser anterior ao início' })
      }
    })
}

/** Sem "item", inclui; com ele, altera. */
const props = defineProps<{ tipo: TipoClassificacao; item?: ItemClassificacao | null }>()
const aberto = defineModel<boolean>({ required: true })
const emit = defineEmits<{ salvo: [codigo: string] }>()

const config = computed(() => CONFIG[props.tipo])
const cliente = useQueryClient()
const gravar = useMutation({
  mutationFn: (corpo: unknown) =>
    props.item
      ? putJson<{ codigo: string }>(`${config.value.caminho}/${props.item.id}`, corpo, versao)
      : postJson<{ codigo: string }>(config.value.caminho, corpo),
  // O código e a descrição aparecem em várias telas (receitas, filtros, orçamento): recarrega tudo
  onSuccess: () => cliente.invalidateQueries(),
})

const vazio = () => ({ codigo: '', descricao: '', analitica: true, ativa: true, vigenciaInicio: hojeIso(), vigenciaFim: '' })
const form = reactive(vazio())
let versao: string | null = null
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

function preparar() {
  Object.assign(form, vazio())
  versao = props.item?.versao ?? null
  if (props.item) {
    const { codigo, descricao, analitica = true, ativa = true, vigenciaInicio = '', vigenciaFim } = props.item
    Object.assign(form, { codigo, descricao, analitica, ativa, vigenciaInicio, vigenciaFim: vigenciaFim ?? '' })
  }
  erros.value = {}
  erroGeral.value = null
}

async function salvar() {
  erroGeral.value = null
  erros.value = validar(esquemaPara(props.tipo), form)
  if (Object.keys(erros.value).length) return
  const corpo =
    props.tipo === 'natureza'
      ? {
          codigo: form.codigo.trim(),
          descricao: form.descricao.trim(),
          analitica: form.analitica,
          vigenciaInicio: form.vigenciaInicio,
          vigenciaFim: form.vigenciaFim || null,
        }
      : { codigo: form.codigo.trim(), descricao: form.descricao.trim(), ativa: form.ativa }
  try {
    const salvo = await gravar.mutateAsync(corpo)
    emit('salvo', salvo.codigo)
    aberto.value = false
  } catch (e) {
    if (e instanceof ErroApi) {
      erros.value = { ...e.campos }
      erroGeral.value = e.message
    } else {
      erroGeral.value = 'Não foi possível salvar. Tente novamente.'
    }
  }
}
</script>

<template>
  <q-dialog v-model="aberto" @before-show="preparar">
    <q-card class="dialogo" role="dialog" aria-labelledby="titulo-classificacao">
      <q-form novalidate @submit.prevent="salvar">
        <q-card-section>
          <h2 id="titulo-classificacao" class="titulo-dialogo">{{ item ? 'Alterar' : 'Adicionar' }} {{ config.nome }}</h2>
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
          <template v-if="tipo === 'natureza'">
            <div class="row q-col-gutter-md">
              <q-input
                v-model="form.vigenciaInicio"
                class="col-6"
                type="date"
                label="Início da vigência *"
                stack-label
                outlined
                dense
                :error="!!erros.vigenciaInicio"
                :error-message="erros.vigenciaInicio"
              />
              <q-input
                v-model="form.vigenciaFim"
                class="col-6"
                type="date"
                label="Fim da vigência"
                stack-label
                outlined
                dense
                hint="Deixe vazio se não tiver fim"
                :error="!!erros.vigenciaFim"
                :error-message="erros.vigenciaFim"
              />
            </div>
            <q-checkbox v-model="form.analitica" label="Analítica (pode receber lançamentos)" />
          </template>
          <q-checkbox v-else-if="item" v-model="form.ativa" label="Ativa (aparece para escolher em registros novos)" />

          <p v-if="erroGeral" role="alert" class="aviso aviso--alerta">
            <q-icon name="sym_r_error" />{{ erroGeral }}
          </p>
        </q-card-section>

        <q-card-actions align="right" class="q-pa-md">
          <q-btn v-close-popup outline color="primary" label="Cancelar" />
          <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="gravar.isPending.value" />
        </q-card-actions>
      </q-form>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 540px; }
</style>

<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'
import { formatarData, hojeIso } from '../receita/formato'
import { useNumeroRegra } from '../tabelas/regras'
import {
  type DadosRecebimento,
  type Obra,
  type Recebimento,
  type TipoRecebimento,
  urlTermoRecebimento,
  useExcluirRecebimento,
  useRecebimento,
  useSalvarRecebimento,
} from './obras'

/**
 * Recebimento da obra (Lei 14.133/2021, art. 140): provisório pelo fiscal, quando a contratada comunica o término,
 * e definitivo por servidor ou comissão. Registrar e excluir: Gestor ou Administrador.
 */
const props = defineProps<{ obra: Obra }>()
const $q = useQuasar()
const podeRegistrar = useAcesso('obras').completo

const obraId = computed(() => props.obra.id)
const recebimento = useRecebimento(obraId)
const salvar = useSalvarRecebimento(obraId)
const excluir = useExcluirRecebimento(obraId)

/** Usados quando o contrato não diz outro (Tabelas, Regras do sistema). */
const prazoUsual = useNumeroRegra('OBRA_RECEBIMENTO_DEFINITIVO', hojeIso())
const garantiaMinima = useNumeroRegra('OBRA_GARANTIA_MINIMA', hojeIso())

const dialogo = ref(false)
const tipo = ref<TipoRecebimento>('PROVISORIO')
const form = ref<DadosRecebimento>(vazio())
const erroDialogo = ref<string | null>(null)
const aviso = ref<string | null>(null)
const erro = ref<string | null>(null)

function vazio(): DadosRecebimento {
  return {
    dataComunicacao: null,
    dataRecebimento: hojeIso(),
    responsaveis: '',
    observacao: null,
    prazoDefinitivoDias: prazoUsual.value,
    garantiaAnos: garantiaMinima.value,
    registrarEncerramento: true,
  }
}

const titulo = (t: TipoRecebimento) => (t === 'PROVISORIO' ? 'Recebimento provisório' : 'Recebimento definitivo')

let versao: string | null = null
function abrir(t: TipoRecebimento, atual: Recebimento | null) {
  versao = atual?.versao ?? null
  tipo.value = t
  erroDialogo.value = null
  form.value = atual
    ? {
        dataComunicacao: atual.dataComunicacao,
        dataRecebimento: atual.dataRecebimento,
        responsaveis: atual.responsaveis,
        observacao: atual.observacao,
        prazoDefinitivoDias: atual.prazoDefinitivoDias ?? prazoUsual.value,
        garantiaAnos: atual.garantiaAnos ?? garantiaMinima.value,
        registrarEncerramento: false,
      }
    : vazio()
  dialogo.value = true
}

async function gravar() {
  erroDialogo.value = null
  if (!form.value.responsaveis.trim()) return void (erroDialogo.value = 'Informe quem recebeu a obra.')
  try {
    await salvar.mutateAsync({
      tipo: tipo.value,
      versao,
      dados: {
        ...form.value,
        dataComunicacao: form.value.dataComunicacao || null,
        observacao: form.value.observacao || null,
        prazoDefinitivoDias: Number(form.value.prazoDefinitivoDias) || null,
        garantiaAnos: Number(form.value.garantiaAnos) || null,
      },
    })
    dialogo.value = false
    aviso.value = `${titulo(tipo.value)} registrado.`
  } catch (e) {
    erroDialogo.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

function confirmarExclusao(t: TipoRecebimento) {
  erro.value = null
  $q.dialog({
    title: `Excluir o ${titulo(t).toLowerCase()}?`,
    message: 'O registro será apagado. A situação da obra não muda.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync(t)
      aviso.value = `${titulo(t)} excluído.`
    } catch (e) {
      erro.value = e instanceof ErroApi ? e.message : 'Não foi possível excluir.'
    }
  })
}
</script>

<template>
  <section class="q-gutter-y-md">
    <p class="texto-secundario q-my-none">
      Lei 14.133/2021, art. 140. O recebimento provisório é feito pelo fiscal quando a contratada comunica o término. O
      definitivo é feito por servidor ou comissão, depois de conferir que o contrato foi cumprido, e começa a garantia de
      no mínimo 5 anos pela solidez e segurança da obra. Os prazos são os do contrato. Para cada recebimento o GRP gera o
      termo em Word para assinar.
    </p>

    <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" />{{ aviso }}</p>
    <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>

    <p v-if="recebimento.isPending.value" class="texto-secundario">Carregando…</p>
    <template v-else-if="recebimento.data.value">
      <ul v-if="recebimento.data.value.avisos.length" class="avisos" aria-label="Avisos do recebimento">
        <li v-for="a in recebimento.data.value.avisos" :key="a"><q-icon name="sym_r_warning" color="warning" /> {{ a }}</li>
      </ul>

      <div class="row q-col-gutter-md">
        <div v-for="t in (['PROVISORIO', 'DEFINITIVO'] as const)" :key="t" class="col-12 col-md-6">
          <article class="cartao" :aria-label="titulo(t)">
            <div class="row items-center justify-between">
              <h2 class="titulo-secao q-my-none">{{ titulo(t) }}</h2>
              <q-icon
                :name="(t === 'PROVISORIO' ? recebimento.data.value.provisorio : recebimento.data.value.definitivo) ? 'sym_r_task_alt' : 'sym_r_pending'"
                size="sm"
                color="primary"
              />
            </div>
            <template v-if="t === 'PROVISORIO' ? recebimento.data.value.provisorio : recebimento.data.value.definitivo">
              <dl
                v-for="r in [(t === 'PROVISORIO' ? recebimento.data.value.provisorio : recebimento.data.value.definitivo)!]"
                :key="r.tipo"
                class="dados"
              >
                <template v-if="r.dataComunicacao">
                  <dt>Comunicação do término</dt><dd>{{ formatarData(r.dataComunicacao) }}</dd>
                </template>
                <dt>Data do recebimento</dt><dd>{{ formatarData(r.dataRecebimento) }}</dd>
                <dt>Recebido por</dt><dd class="quebra">{{ r.responsaveis }}</dd>
                <template v-if="r.prazoDefinitivo">
                  <dt>Prazo para o definitivo</dt><dd>{{ formatarData(r.prazoDefinitivo) }} ({{ r.prazoDefinitivoDias }} dias)</dd>
                </template>
                <template v-if="r.garantiaAte">
                  <dt>Garantia da obra</dt><dd>até {{ formatarData(r.garantiaAte) }} ({{ r.garantiaAnos }} anos)</dd>
                </template>
                <template v-if="r.observacao">
                  <dt>{{ t === 'PROVISORIO' ? 'Pendências e ressalvas' : 'Observações' }}</dt><dd class="quebra">{{ r.observacao }}</dd>
                </template>
              </dl>
              <div class="row q-gutter-sm">
                <q-btn flat dense no-caps color="primary" icon="sym_r_download" label="Baixar termo (Word)" :href="urlTermoRecebimento(obra.id, t)" />
                <template v-if="podeRegistrar">
                  <q-btn flat dense no-caps color="primary" icon="sym_r_edit" label="Corrigir" @click="abrir(t, t === 'PROVISORIO' ? recebimento.data.value.provisorio : recebimento.data.value.definitivo)" />
                  <q-btn flat dense no-caps color="negative" icon="sym_r_delete" label="Excluir" @click="confirmarExclusao(t)" />
                </template>
              </div>
            </template>
            <template v-else>
              <p class="texto-secundario">
                {{ t === 'DEFINITIVO' && !recebimento.data.value.provisorio ? 'Depois do recebimento provisório.' : 'Ainda não registrado.' }}
              </p>
              <q-btn
                v-if="podeRegistrar && (t === 'PROVISORIO' || recebimento.data.value.provisorio)"
                unelevated
                color="primary"
                no-caps
                icon="sym_r_add"
                :label="`Registrar ${titulo(t).toLowerCase()}`"
                @click="abrir(t, null)"
              />
            </template>
          </article>
        </div>
      </div>
      <p v-if="!podeRegistrar" class="texto-secundario">Só Gestor ou Administrador registra o recebimento.</p>
    </template>

    <q-dialog v-model="dialogo">
      <q-card class="dialogo">
        <q-card-section>
          <h2 class="titulo-dialogo">{{ titulo(tipo) }}</h2>
        </q-card-section>
        <q-card-section class="q-pt-none">
          <div class="row q-col-gutter-md">
            <q-input
              v-if="tipo === 'PROVISORIO'"
              v-model="form.dataComunicacao"
              class="col-12 col-sm-6"
              type="date"
              stack-label
              label="Comunicação do término pela contratada"
              outlined
              dense
              :max="hojeIso()"
            />
            <q-input v-model="form.dataRecebimento" class="col-12 col-sm-6" type="date" stack-label label="Data do recebimento *" outlined dense :max="hojeIso()" />
            <q-input
              v-model="form.responsaveis"
              class="col-12"
              type="textarea"
              autogrow
              maxlength="500"
              :label="tipo === 'PROVISORIO' ? 'Recebido por (fiscal do contrato) *' : 'Recebido por (servidor ou comissão) *'"
              hint="Um nome por linha ou separados por ponto e vírgula: cada um ganha uma linha de assinatura no termo."
              outlined
              dense
            />
            <q-input
              v-if="tipo === 'PROVISORIO'"
              v-model.number="form.prazoDefinitivoDias"
              class="col-12 col-sm-6"
              type="number"
              min="1"
              label="Prazo para o definitivo (dias)"
              :hint="`O do contrato; ${prazoUsual ?? 'o de Tabelas'} se não houver outro.`"
              outlined
              dense
            />
            <q-input
              v-else
              v-model.number="form.garantiaAnos"
              class="col-12 col-sm-6"
              type="number"
              :min="garantiaMinima ?? 1"
              label="Garantia da obra (anos)"
              :hint="`No mínimo ${garantiaMinima ?? 'o de Tabelas'} (art. 140, § 6º).`"
              outlined
              dense
            />
            <q-input
              v-model="form.observacao"
              class="col-12"
              type="textarea"
              autogrow
              maxlength="4000"
              :label="tipo === 'PROVISORIO' ? 'Pendências e ressalvas' : 'Observações'"
              outlined
              dense
            />
            <q-checkbox
              v-if="tipo === 'DEFINITIVO'"
              v-model="form.registrarEncerramento"
              class="col-12"
              label="Registrar também a situação 90 - Encerrada - cumprimento integral (vai ao TCE-SP na atualização semestral)"
            />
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
.titulo-secao { font-size: 1.1rem; font-weight: 600; }
.cartao {
  border: 1px solid var(--grp-interface);
  border-radius: 8px;
  padding: 1rem;
  height: 100%;
}
.dados { display: grid; grid-template-columns: max-content 1fr; gap: 0.25rem 1rem; margin: 0.75rem 0; }
.dados dt { color: var(--grp-texto-secundario); }
.dados dd { margin: 0; }
.quebra { white-space: pre-wrap; }
.avisos { margin: 0; padding-left: 0; list-style: none; }
.avisos li { margin: 0.25rem 0; }
.dialogo { width: 680px; max-width: 95vw; }
</style>

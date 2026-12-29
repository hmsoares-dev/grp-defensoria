<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { formatarData, hojeIso } from '../receita/formato'
import { opcoesUnidade, useUnidades } from '../unidades/unidades'
import {
  buscarPrazoSugerido,
  copiarCampos,
  type DetalheRegistro,
  type Especie,
  registroVazio,
  useGravar,
  useOpcoesControle,
  useProcessos,
  useRegistros,
} from './controleInterno'

/** Inclui ou altera um apontamento ou um pedido. Sem "detalhe", inclui. */
const props = defineProps<{ especie: Especie; detalhe?: DetalheRegistro; processoId?: number }>()
const emit = defineEmits<{ salvo: [id: number]; fechar: [] }>()

const pedido = props.especie === 'PEDIDO'
const atual = props.detalhe?.registro
const form = reactive(copiarCampos(registroVazio(props.especie, props.processoId ?? null), atual))
const erro = ref<string | null>(null)
const hoje = hojeIso()

const processos = useProcessos()
const apontamentos = useRegistros('APONTAMENTO')
const unidades = useUnidades()
const opcoes = useOpcoesControle()
const { gravar, gravando } = useGravar()

const opcoesProcesso = computed(() =>
  (processos.data.value ?? []).map((p) => ({ value: p.id, label: `${p.numero} · ${p.assunto}${p.exercicio ? ` (${p.exercicio})` : ''}` })),
)
const anteriores = computed(() =>
  (apontamentos.data.value ?? [])
    .filter((r) => r.id !== atual?.id)
    .map((r) => ({ value: r.id, label: `${r.exercicio ?? r.dataDocumento.slice(0, 4)} · ${r.titulo}` })),
)

const sugerido = ref<string | null>(null)
async function sugerirPrazo() {
  sugerido.value = null
  const dia = form.dataCiencia
  if (!dia || dia.length !== 10 || form.prazo) return
  // sem sugestão, a pessoa digita o prazo
  const prazo = await buscarPrazoSugerido(dia).catch(() => null)
  if (form.dataCiencia === dia && !form.prazo) sugerido.value = prazo
}
function usarSugestao() {
  form.prazo = sugerido.value
  sugerido.value = null
}

async function salvar() {
  const faltam = [
    [pedido ? form.orgao : form.processoId, pedido ? 'quem fez o pedido' : 'o processo'],
    [form.titulo.trim(), 'o título'],
    [form.descricao.trim(), pedido ? 'o que foi pedido' : 'o que o Tribunal apontou'],
    [form.tipo, 'o tipo'],
    [form.assunto, 'o assunto'],
    [pedido || form.documento, 'em que documento está'],
    [form.dataDocumento, 'a data do documento'],
  ].filter(([v]) => !v)
  if (faltam.length) return void (erro.value = `Informe ${faltam.map(([, n]) => n).join(', ')}.`)
  const dados = { ...form, dataCiencia: form.dataCiencia || null, prazo: form.prazo || null }
  const r = await gravar(
    atual
      ? { metodo: 'PUT', caminho: `/registros/${atual.id}`, dados, versao: props.detalhe!.versao }
      : { metodo: 'POST', caminho: '/registros', dados },
  )
  erro.value = r.erro
  if (!r.erro) emit('salvo', (r.resposta as DetalheRegistro).registro.id)
}
</script>

<template>
  <q-card class="dialogo" role="dialog" aria-labelledby="titulo-registro">
    <q-form novalidate @submit.prevent="salvar">
      <q-card-section>
        <h2 id="titulo-registro" class="titulo-dialogo">{{ atual ? 'Alterar' : 'Novo' }} {{ pedido ? 'pedido extraordinário' : 'apontamento' }}</h2>
      </q-card-section>
      <q-card-section class="q-pt-none corpo">
        <div class="row q-col-gutter-md">
          <q-select v-if="pedido" v-model="form.orgao" class="col-12 col-sm-6" :options="opcoes('TCE_ORGAO', atual?.orgao, form.dataDocumento)" label="Quem pediu *" emit-value map-options outlined dense />
          <SelectPesquisavel
            v-model="form.processoId as number | null"
            :class="pedido ? 'col-12 col-sm-6' : 'col-12'"
            :opcoes="opcoesProcesso"
            :rotulo="pedido ? 'Processo do Tribunal' : 'Processo do Tribunal *'"
            vazio="Cadastre primeiro em Processos do Tribunal"
          />
          <q-input v-model="form.titulo" class="col-12" label="Título *" maxlength="200" outlined dense />
          <q-input v-model="form.descricao" class="col-12" type="textarea" :label="pedido ? 'O que foi pedido *' : 'O que o Tribunal apontou *'" maxlength="10000" outlined dense />
          <q-select
            v-model="form.tipo"
            class="col-12 col-sm-6"
            :options="opcoes(pedido ? 'TCE_TIPO_PEDIDO' : 'TCE_TIPO_APONTAMENTO', atual?.tipo, form.dataDocumento)"
            label="Tipo *"
            emit-value
            map-options
            outlined
            dense
          />
          <q-select v-model="form.assunto" class="col-12 col-sm-6" :options="opcoes('TCE_ASSUNTO', atual?.assunto, form.dataDocumento)" label="Assunto *" emit-value map-options outlined dense />
          <q-select v-if="!pedido" v-model="form.documento" class="col-12 col-sm-5" :options="opcoes('TCE_ORIGEM', atual?.documento, form.dataDocumento)" label="Está em qual documento *" emit-value map-options outlined dense />
          <q-input v-model="form.numeroDocumento" :class="pedido ? 'col-12 col-sm-8' : 'col-6 col-sm-4'" :label="pedido ? 'Número do ofício ou da requisição' : 'Número ou folha'" maxlength="100" outlined dense />
          <q-input v-model="form.dataDocumento" :class="pedido ? 'col-12 col-sm-4' : 'col-6 col-sm-3'" type="date" stack-label label="Data do documento *" :max="hoje" outlined dense />
          <q-input v-model="form.dataCiencia" class="col-6 col-sm-4" type="date" stack-label :label="pedido ? 'Recebido em' : 'Ciência em'" :max="hoje" outlined dense @blur="sugerirPrazo" />
          <q-input v-model="form.prazo" class="col-6 col-sm-4" type="date" stack-label label="Prazo para responder" outlined dense />
          <div v-if="sugerido && !form.prazo" class="col-12 col-sm-4">
            <q-btn flat dense no-caps color="primary" icon="sym_r_event" :label="`Usar ${formatarData(sugerido)}`" @click="usarSugestao" />
            <div class="texto-secundario dica">Sugestão pela regra de Tabelas. Confira no documento do Tribunal.</div>
          </div>
          <SelectPesquisavel
            v-if="!pedido"
            v-model="form.anteriorId as number | null"
            class="col-12"
            :opcoes="anteriores"
            rotulo="Repete qual apontamento anterior?"
            hint="Deixe em branco se é a primeira vez"
          />
        </div>
        <h3 class="titulo-secao">Na Defensoria</h3>
        <div class="row q-col-gutter-md">
          <q-input v-model="form.responsavel" class="col-12 col-sm-6" label="Responsável por responder" maxlength="150" outlined dense />
          <q-input v-model="form.processoInterno" class="col-12 col-sm-6" label="Processo interno (SEI)" maxlength="50" outlined dense />
          <SelectPesquisavel v-model="form.unidadeId as number | null" class="col-12" :opcoes="opcoesUnidade(unidades.data.value, form.unidadeId)" rotulo="Unidade da Defensoria" />
        </div>
        <p v-if="erro" role="alert" class="aviso aviso--alerta q-mt-md"><q-icon name="sym_r_error" />{{ erro }}</p>
      </q-card-section>
      <q-card-actions align="right">
        <q-btn outline color="primary" no-caps label="Cancelar" @click="emit('fechar')" />
        <q-btn unelevated color="primary" no-caps type="submit" label="Salvar" :loading="gravando" />
      </q-card-actions>
    </q-form>
  </q-card>
</template>

<style scoped>
.dialogo { width: 760px; max-width: 95vw; }
.corpo { max-height: 72vh; overflow-x: hidden; overflow-y: auto; }
.titulo-secao { font-size: 1.05rem; line-height: 1.5rem; font-weight: 600; margin: 20px 0 8px; }
.dica { font-size: 0.8em; }
</style>

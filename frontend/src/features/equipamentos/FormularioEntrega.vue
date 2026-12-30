<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { hojeIso } from '../receita/formato'
import { opcoesUnidade, useUnidades } from '../unidades/unidades'
import CampoSugestoes from './CampoSugestoes.vue'
import { copiarCampos, type DadosEntrega, type DetalheAparelho, type Entrega, useGravar, useOpcoesEquipamentos } from './equipamentos'

/** Entrega o equipamento a alguém ou corrige uma entrega. Sem "entrega", registra uma nova. */
const props = defineProps<{ aparelhoId: number; entrega?: Entrega }>()
const emit = defineEmits<{ salvo: [detalhe: DetalheAparelho]; fechar: [] }>()

const hoje = hojeIso()
const form = reactive(copiarCampos<DadosEntrega>(
  { responsavel: '', matricula: null, cargo: null, unidadeId: null, dataEntrega: hoje, acessorios: null, estado: null, sei: null, observacao: null }, props.entrega,
))
const erro = ref<string | null>(null)
const unidades = useUnidades()
const opcoes = useOpcoesEquipamentos()
const { gravar, gravando } = useGravar()
const acessorios = computed(() => opcoes('EQUIPAMENTO_ACESSORIO').map((o) => o.label))
const estados = computed(() => opcoes('EQUIPAMENTO_ESTADO').map((o) => o.label))

async function salvar() {
  const faltam = [[form.responsavel.trim(), 'o responsável'], [form.dataEntrega, 'a data da entrega']].filter(([v]) => !v)
  if (faltam.length) return void (erro.value = `Informe ${faltam.map(([, n]) => n).join(' e ')}.`)
  const r = await gravar(
    props.entrega
      ? { metodo: 'PUT', caminho: `/entregas/${props.entrega.id}`, dados: form, versao: props.entrega.versao }
      : { metodo: 'POST', caminho: `/aparelhos/${props.aparelhoId}/entregas`, dados: form },
  )
  erro.value = r.erro
  if (!r.erro) emit('salvo', r.resposta as DetalheAparelho)
}
</script>

<template>
  <q-card class="dialogo" role="dialog" aria-labelledby="titulo-entrega">
    <q-form novalidate @submit.prevent="salvar">
      <q-card-section>
        <h2 id="titulo-entrega" class="titulo-dialogo">{{ entrega ? 'Alterar a entrega' : 'Entregar o equipamento' }}</h2>
        <p class="texto-secundario q-mb-none">
          {{ entrega && !entrega.termoRecebimentoEstado.falta ? 'O termo já foi assinado e não muda com esta correção.' : 'Ao salvar, o GRP monta o termo de recebimento com estes dados.' }}
        </p>
      </q-card-section>
      <q-card-section class="q-pt-none corpo">
        <div class="row q-col-gutter-md">
          <q-input v-model="form.responsavel" class="col-12 col-sm-8" label="Responsável *" maxlength="150" outlined dense />
          <q-input v-model="form.matricula" class="col-12 col-sm-4" label="Matrícula" maxlength="30" outlined dense />
          <q-input v-model="form.cargo" class="col-12 col-sm-5" label="Cargo" maxlength="150" outlined dense />
          <SelectPesquisavel v-model="form.unidadeId as number | null" class="col-12 col-sm-7" :opcoes="opcoesUnidade(unidades.data.value, form.unidadeId)" rotulo="Unidade da Defensoria" />
          <q-input v-model="form.dataEntrega" class="col-12 col-sm-5" type="date" stack-label label="Entregue em *" :max="hoje" outlined dense />
          <q-input v-model="form.sei" class="col-12 col-sm-7" label="Nº do SEI com o termo de recebimento" maxlength="50" hint="Só se o termo for para o SEI" outlined dense />
          <CampoSugestoes v-model="form.acessorios" class="col-12" rotulo="Acessórios entregues" :sugestoes="acessorios" :maximo="500" varios />
          <CampoSugestoes v-model="form.estado" class="col-12" rotulo="Estado do equipamento" :sugestoes="estados" :maximo="200" />
          <q-input v-model="form.observacao" class="col-12" type="textarea" rows="2" label="Observação" maxlength="1000" outlined dense />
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
.dialogo { width: 720px; max-width: 95vw; }
.corpo { max-height: 70vh; overflow-x: hidden; overflow-y: auto; }
</style>

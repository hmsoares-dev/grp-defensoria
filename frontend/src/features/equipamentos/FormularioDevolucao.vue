<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { hojeIso } from '../receita/formato'
import CampoSugestoes from './CampoSugestoes.vue'
import { type Desfecho, type DetalheAparelho, type Entrega, type SituacaoAparelho, SITUACOES, useGravar, useOpcoesEquipamentos } from './equipamentos'

/** Registra a devolução ou o extravio. Se a entrega já foi encerrada, corrige o que foi informado. */
const props = defineProps<{ entrega: Entrega }>()
const emit = defineEmits<{ salvo: [detalhe: DetalheAparelho]; fechar: [] }>()

const hoje = hojeIso()
const e = props.entrega
const corrigindo = e.desfecho !== null
const form = reactive({
  desfecho: (e.desfecho ?? 'DEVOLVIDO') as Desfecho,
  data: e.dataDevolucao ?? hoje,
  recebedor: e.recebedor,
  acessorios: corrigindo ? e.acessoriosDevolvidos : e.acessorios,
  estado: e.estadoDevolucao,
  sei: e.seiDevolucao,
  observacao: e.observacaoDevolucao,
  destino: 'DISPONIVEL' as SituacaoAparelho,
})
const extravio = computed(() => form.desfecho === 'EXTRAVIADO')
const erro = ref<string | null>(null)
const opcoes = useOpcoesEquipamentos()
const { gravar, gravando } = useGravar()
const acessorios = computed(() => opcoes('EQUIPAMENTO_ACESSORIO').map((o) => o.label))
const estados = computed(() => opcoes('EQUIPAMENTO_ESTADO').map((o) => o.label))
const destinos = (['DISPONIVEL', 'MANUTENCAO', 'BAIXADO'] as const).map((value) => ({ value, label: SITUACOES[value] }))

async function salvar() {
  const faltam = [
    [form.data, 'a data'],
    [extravio.value || form.recebedor?.trim(), 'quem recebeu o equipamento'],
    [!extravio.value || form.observacao?.trim(), 'o que aconteceu'],
  ].filter(([v]) => !v)
  if (faltam.length) return void (erro.value = `Informe ${faltam.map(([, n]) => n).join(' e ')}.`)
  const caminho = `/entregas/${e.id}/devolucao`
  const r = await gravar(corrigindo ? { metodo: 'PUT', caminho, dados: form, versao: e.versao } : { metodo: 'POST', caminho, dados: form })
  erro.value = r.erro
  if (!r.erro) emit('salvo', r.resposta as DetalheAparelho)
}
</script>

<template>
  <q-card class="dialogo" role="dialog" aria-labelledby="titulo-devolucao">
    <q-form novalidate @submit.prevent="salvar">
      <q-card-section>
        <h2 id="titulo-devolucao" class="titulo-dialogo">{{ corrigindo ? (extravio ? 'Alterar o extravio' : 'Alterar a devolução') : 'Registrar a devolução' }}</h2>
        <p class="texto-secundario q-mb-none">Equipamento com {{ e.responsavel }}.</p>
      </q-card-section>
      <q-card-section class="q-pt-none corpo">
        <div v-if="!corrigindo" role="radiogroup" aria-label="O que aconteceu" class="q-mb-md">
          <q-radio v-model="form.desfecho" val="DEVOLVIDO" label="Foi devolvido" />
          <q-radio v-model="form.desfecho" val="EXTRAVIADO" label="Foi perdido, furtado ou roubado" />
        </div>
        <div class="row q-col-gutter-md">
          <q-input v-model="form.data" class="col-12 col-sm-5" type="date" stack-label :label="extravio ? 'Quando aconteceu *' : 'Devolvido em *'" :min="e.dataEntrega" :max="hoje" outlined dense />
          <q-input v-if="!extravio" v-model="form.recebedor" class="col-12 col-sm-7" label="Quem recebeu na Defensoria *" maxlength="150" outlined dense />
          <template v-if="!extravio">
            <CampoSugestoes v-model="form.acessorios" class="col-12" rotulo="Acessórios devolvidos" :sugestoes="acessorios" :maximo="500" varios />
            <CampoSugestoes v-model="form.estado" class="col-12" rotulo="Estado do equipamento" :sugestoes="estados" :maximo="200" />
            <q-select v-if="!corrigindo" v-model="form.destino" class="col-12 col-sm-5" :options="destinos" label="O equipamento fica *" emit-value map-options outlined dense />
          </template>
          <q-input
            v-model="form.sei"
            class="col-12 col-sm-7"
            :label="extravio ? 'Nº do SEI do extravio' : 'Nº do SEI com o termo de devolução'"
            maxlength="50"
            :hint="extravio ? undefined : 'Só se o termo for para o SEI'"
            outlined
            dense
          />
          <q-input
            v-model="form.observacao"
            class="col-12"
            type="textarea"
            rows="2"
            :label="extravio ? 'O que aconteceu e o número do boletim de ocorrência *' : 'Observação'"
            maxlength="1000"
            outlined
            dense
          />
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

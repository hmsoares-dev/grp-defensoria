<script setup lang="ts">
import { reactive, ref } from 'vue'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { hojeIso } from '../receita/formato'
import { opcoesUnidade, useUnidades } from '../unidades/unidades'
import { copiarCampos, type DadosDistribuicao, type Distribuicao, type Licenca, useGravar } from './equipamentos'

/** Entrega licenças a uma pessoa ou Unidade, ou corrige uma entrega. */
const props = defineProps<{ licenca: Licenca; distribuicao?: Distribuicao }>()
const emit = defineEmits<{ salvo: []; fechar: [] }>()

const hoje = hojeIso()
const form = reactive(copiarCampos<DadosDistribuicao>(
  { responsavel: null, matricula: null, cargo: null, unidadeId: null, dataEntrega: hoje, quantidade: 1, conta: null, sei: null, observacao: null }, props.distribuicao,
))
const erro = ref<string | null>(null)
const unidades = useUnidades()
const { gravar, gravando } = useGravar()

async function salvar() {
  const faltam = [[form.responsavel?.trim() || form.unidadeId, 'o responsável ou a Unidade'], [form.dataEntrega, 'a data'], [form.quantidade, 'a quantidade']].filter(([v]) => !v)
  if (faltam.length) return void (erro.value = `Informe ${faltam.map(([, n]) => n).join(', ')}.`)
  const dados = { ...form, quantidade: Number(form.quantidade) }
  const d = props.distribuicao
  const r = await gravar(
    d
      ? { metodo: 'PUT', caminho: `/licencas/distribuicoes/${d.id}`, dados, versao: d.versao }
      : { metodo: 'POST', caminho: `/licencas/${props.licenca.id}/distribuicoes`, dados },
  )
  erro.value = r.erro
  if (!r.erro) emit('salvo')
}
</script>

<template>
  <q-card class="dialogo" role="dialog" aria-labelledby="titulo-distribuicao">
    <q-form novalidate @submit.prevent="salvar">
      <q-card-section>
        <h2 id="titulo-distribuicao" class="titulo-dialogo">{{ distribuicao ? 'Alterar a entrega' : 'Distribuir licença' }}</h2>
        <p class="texto-secundario q-mb-none">{{ licenca.produto }}: {{ licenca.saldo }} de {{ licenca.quantidade }} disponíveis.</p>
      </q-card-section>
      <q-card-section class="q-pt-none corpo">
        <div class="row q-col-gutter-md">
          <q-input v-model="form.responsavel" class="col-12 col-sm-8" label="Responsável" maxlength="150" hint="Em branco se a licença é da Unidade toda" outlined dense />
          <q-input v-model="form.matricula" class="col-12 col-sm-4" label="Matrícula" maxlength="30" outlined dense />
          <q-input v-model="form.cargo" class="col-12 col-sm-5" label="Cargo" maxlength="150" outlined dense />
          <SelectPesquisavel v-model="form.unidadeId as number | null" class="col-12 col-sm-7" :opcoes="opcoesUnidade(unidades.data.value, form.unidadeId)" rotulo="Unidade da Defensoria" />
          <q-input v-model="form.dataEntrega" class="col-6 col-sm-5" type="date" stack-label label="Entregue em *" :max="hoje" outlined dense />
          <q-input v-model="form.quantidade" class="col-6 col-sm-7" type="number" min="1" step="1" label="Quantidade *" outlined dense />
          <q-input v-model="form.conta" class="col-12 col-sm-7" label="Conta ou computador" maxlength="200" hint="Ex.: e-mail institucional. Nunca a senha" outlined dense />
          <q-input v-model="form.sei" class="col-12 col-sm-5" label="Nº do SEI" maxlength="50" outlined dense />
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

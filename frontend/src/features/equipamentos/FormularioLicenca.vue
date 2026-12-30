<script setup lang="ts">
import { reactive, ref } from 'vue'
import { copiarCampos, type DadosLicenca, type DetalheLicenca, useGravar, useOpcoesEquipamentos } from './equipamentos'

/** Inclui ou altera uma licença de software. Sem "detalhe", inclui. */
const props = defineProps<{ detalhe?: DetalheLicenca }>()
const emit = defineEmits<{ salvo: [id: number]; fechar: [] }>()

const atual = props.detalhe?.licenca
const form = reactive(copiarCampos<DadosLicenca>(
  { produto: '', fabricante: null, tipo: null, quantidade: null, inicio: null, fim: null, contrato: null, sei: null, observacao: null }, atual,
))
const erro = ref<string | null>(null)
const opcoes = useOpcoesEquipamentos()
const { gravar, gravando } = useGravar()

async function salvar() {
  const faltam = [[form.produto.trim(), 'o produto'], [form.tipo, 'o tipo'], [form.quantidade, 'a quantidade']].filter(([v]) => !v)
  if (faltam.length) return void (erro.value = `Informe ${faltam.map(([, n]) => n).join(', ')}.`)
  const dados = { ...form, quantidade: Number(form.quantidade), inicio: form.inicio || null, fim: form.fim || null }
  const r = await gravar(
    atual ? { metodo: 'PUT', caminho: `/licencas/${atual.id}`, dados, versao: props.detalhe!.versao } : { metodo: 'POST', caminho: '/licencas', dados },
  )
  erro.value = r.erro
  if (!r.erro) emit('salvo', (r.resposta as DetalheLicenca).licenca.id)
}
</script>

<template>
  <q-card class="dialogo" role="dialog" aria-labelledby="titulo-licenca">
    <q-form novalidate @submit.prevent="salvar">
      <q-card-section><h2 id="titulo-licenca" class="titulo-dialogo">{{ atual ? 'Alterar licença' : 'Nova licença' }}</h2></q-card-section>
      <q-card-section class="q-pt-none corpo">
        <div class="row q-col-gutter-md">
          <q-input v-model="form.produto" class="col-12 col-sm-7" label="Produto *" maxlength="200" outlined dense />
          <q-input v-model="form.fabricante" class="col-12 col-sm-5" label="Fabricante" maxlength="150" outlined dense />
          <q-select v-model="form.tipo" class="col-12 col-sm-7" :options="opcoes('LICENCA_TIPO', atual?.tipo)" label="Tipo *" emit-value map-options outlined dense />
          <q-input v-model="form.quantidade" class="col-12 col-sm-5" type="number" min="1" step="1" label="Quantidade contratada *" outlined dense />
          <q-input v-model="form.inicio" class="col-6" type="date" stack-label label="Início da validade" outlined dense />
          <q-input v-model="form.fim" class="col-6" type="date" stack-label label="Fim da validade" hint="Em branco se não vence" outlined dense />
          <q-input v-model="form.contrato" class="col-12 col-sm-6" label="Contrato" maxlength="100" outlined dense />
          <q-input v-model="form.sei" class="col-12 col-sm-6" label="Nº do SEI" maxlength="50" outlined dense />
          <q-input v-model="form.observacao" class="col-12" type="textarea" rows="2" label="Observação" maxlength="1000" hint="Não escreva aqui senha nem chave de ativação" outlined dense />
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
.dialogo { width: 680px; max-width: 95vw; }
.corpo { max-height: 72vh; overflow-x: hidden; overflow-y: auto; }
</style>

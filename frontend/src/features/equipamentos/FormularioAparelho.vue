<script setup lang="ts">
import { reactive, ref } from 'vue'
import { copiarCampos, type DadosAparelho, type DetalheAparelho, ESPECIES, type EspecieAparelho, formatarLinha, useGravar, useOpcoesEquipamentos } from './equipamentos'

/** Inclui ou altera um celular ou modem. Sem "detalhe", inclui. */
const props = defineProps<{ especie: EspecieAparelho; detalhe?: DetalheAparelho }>()
const emit = defineEmits<{ salvo: [id: number]; fechar: [] }>()

const atual = props.detalhe?.aparelho
const nome = ESPECIES[props.especie].um
const form = reactive(copiarCampos<DadosAparelho>(
  { especie: props.especie, modelo: '', imei: '', imei2: null, linha: null, operadora: null, patrimonio: null, contrato: null, observacao: null }, atual,
))
form.linha = formatarLinha(form.linha)
const erro = ref<string | null>(null)
const opcoes = useOpcoesEquipamentos()
const { gravar, gravando } = useGravar()

async function salvar() {
  const faltam = [[form.modelo.trim(), 'o modelo'], [form.imei.trim(), 'o IMEI']].filter(([v]) => !v)
  if (faltam.length) return void (erro.value = `Informe ${faltam.map(([, n]) => n).join(' e ')}.`)
  const r = await gravar(
    atual
      ? { metodo: 'PUT', caminho: `/aparelhos/${atual.id}`, dados: form, versao: props.detalhe!.versao }
      : { metodo: 'POST', caminho: '/aparelhos', dados: form },
  )
  erro.value = r.erro
  if (!r.erro) emit('salvo', (r.resposta as DetalheAparelho).aparelho.id)
}
</script>

<template>
  <q-card class="dialogo" role="dialog" aria-labelledby="titulo-aparelho">
    <q-form novalidate @submit.prevent="salvar">
      <q-card-section><h2 id="titulo-aparelho" class="titulo-dialogo">{{ atual ? 'Alterar' : 'Novo' }} {{ nome }}</h2></q-card-section>
      <q-card-section class="q-pt-none corpo">
        <div class="row q-col-gutter-md">
          <q-input v-model="form.modelo" class="col-12" label="Modelo *" maxlength="150" outlined dense />
          <q-input v-model="form.imei" class="col-12 col-sm-6" label="IMEI *" maxlength="25" hint="No celular, digite *#06# para ver" outlined dense />
          <q-input v-model="form.imei2" class="col-12 col-sm-6" label="Segundo IMEI" maxlength="25" hint="Só em aparelho de dois chips" outlined dense />
          <q-input v-model="form.linha" class="col-12 col-sm-6" label="Número da linha" maxlength="25" hint="Com DDD. Em branco se está sem chip" outlined dense />
          <q-select v-model="form.operadora" class="col-12 col-sm-6" :options="opcoes('EQUIPAMENTO_OPERADORA', atual?.operadora)" label="Operadora" emit-value map-options outlined dense clearable clear-icon="sym_r_close" />
          <q-input v-model="form.patrimonio" class="col-12 col-sm-6" label="Número de patrimônio" maxlength="50" outlined dense />
          <q-input v-model="form.contrato" class="col-12 col-sm-6" label="Contrato" maxlength="100" outlined dense />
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
.dialogo { width: 680px; max-width: 95vw; }
.corpo { max-height: 72vh; overflow-x: hidden; overflow-y: auto; }
</style>

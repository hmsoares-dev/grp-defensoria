<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { copiarCampos, type DadosAparelho, type DetalheAparelho, formatarLinha, useGravar, useOpcoesEquipamentos } from './equipamentos'
import { atual as periodoAtual, camposDeHoje, exibirValor, naFrase, type TipoEquipamento } from './tipos'

/** Inclui ou altera um equipamento, com os campos do tipo dele. Sem "detalhe", inclui. */
const props = defineProps<{ tipo: TipoEquipamento; detalhe?: DetalheAparelho }>()
const emit = defineEmits<{ salvo: [id: number]; fechar: [] }>()

const atual = props.detalhe?.aparelho
const regra = periodoAtual(props.tipo.periodos)
const campos = camposDeHoje(props.tipo)
const form = reactive(copiarCampos<DadosAparelho>(
  { tipoId: props.tipo.id, modelo: '', imei: null, imei2: null, linha: null, operadora: null, patrimonio: null, contrato: null, observacao: null, valores: {} }, atual,
))
form.linha = formatarLinha(form.linha)
form.valores = Object.fromEntries(
  campos.map(({ campo }) => {
    const v = atual?.valores[campo.id] ?? null
    return [campo.id, v && campo.formato === 'NUMERO' ? exibirValor('NUMERO', v) : v]
  }),
)
const erro = ref<string | null>(null)
const opcoes = useOpcoesEquipamentos()
const { gravar, gravando } = useGravar()
/** As opções de hoje, mais a que o equipamento já tem. */
const opcoesDe = (id: number, lista: string[]) => [...new Set([...lista, atual?.valores[id]].filter((o): o is string => !!o))]
const simNao = [{ value: 'SIM', label: 'Sim' }, { value: 'NAO', label: 'Não' }]

const faltam = computed(() => [
  ...(form.modelo.trim() ? [] : ['modelo']),
  ...(!regra.usaImei || form.imei?.trim() ? [] : ['IMEI']),
  ...campos.filter(({ campo, regra: r }) => r.obrigatorio && !form.valores[campo.id]?.trim()).map(({ regra: r }) => r.nome),
])
async function salvar() {
  if (faltam.value.length) return void (erro.value = `Preencha: ${faltam.value.join(', ')}.`)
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
      <q-card-section><h2 id="titulo-aparelho" class="titulo-dialogo">{{ atual ? 'Alterar' : 'Incluir' }} {{ naFrase(regra.nome) }}</h2></q-card-section>
      <q-card-section class="q-pt-none corpo">
        <div class="row q-col-gutter-md">
          <q-input v-model="form.modelo" class="col-12" label="Modelo *" maxlength="150" outlined dense />
          <template v-if="regra.usaImei">
            <q-input v-model="form.imei" class="col-12 col-sm-6" label="IMEI *" maxlength="25" hint="No celular, digite *#06# para ver" outlined dense />
            <q-input v-model="form.imei2" class="col-12 col-sm-6" label="Segundo IMEI" maxlength="25" hint="Só com dois chips" outlined dense />
          </template>
          <template v-if="regra.usaLinha">
            <q-input v-model="form.linha" class="col-12 col-sm-6" label="Número da linha" maxlength="25" hint="Com DDD. Em branco se está sem chip" outlined dense />
            <q-select v-model="form.operadora" class="col-12 col-sm-6" :options="opcoes('EQUIPAMENTO_OPERADORA', atual?.operadora)" label="Operadora" emit-value map-options outlined dense clearable clear-icon="sym_r_close" />
          </template>
          <template v-for="{ campo, regra: r } in campos" :key="campo.id">
            <q-select
              v-if="campo.formato === 'LISTA' || campo.formato === 'SIM_NAO'"
              v-model="form.valores[campo.id]"
              class="col-12 col-sm-6"
              :options="campo.formato === 'LISTA' ? opcoesDe(campo.id, r.opcoes) : simNao"
              :label="r.nome + (r.obrigatorio ? ' *' : '')"
              emit-value
              map-options
              outlined
              dense
              clearable
              clear-icon="sym_r_close"
            />
            <q-input
              v-else
              v-model="form.valores[campo.id]"
              class="col-12 col-sm-6"
              :type="campo.formato === 'DATA' ? 'date' : 'text'"
              :inputmode="campo.formato === 'NUMERO' ? 'decimal' : undefined"
              :stack-label="campo.formato === 'DATA'"
              :label="r.nome + (r.obrigatorio ? ' *' : '')"
              maxlength="500"
              outlined
              dense
            />
          </template>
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

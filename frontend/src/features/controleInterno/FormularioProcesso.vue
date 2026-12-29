<script setup lang="ts">
import { reactive, ref } from 'vue'
import { hojeIso } from '../receita/formato'
import { copiarCampos, type DetalheProcesso, processoVazio, useGravar, useOpcoesControle } from './controleInterno'

/** Inclui ou altera um processo do TCE-SP. Sem "detalhe", inclui. */
const props = defineProps<{ detalhe?: DetalheProcesso }>()
const emit = defineEmits<{ salvo: [id: number]; fechar: [] }>()
const atual = props.detalhe?.processo
const form = reactive(copiarCampos(processoVazio(), atual))
const erro = ref<string | null>(null)
const opcoes = useOpcoesControle()
const { gravar, gravando } = useGravar()

async function salvar() {
  if (!form.numero.trim() || !form.tipo || !form.assunto.trim()) return void (erro.value = 'Informe o número, o tipo e o assunto.')
  const dados = { ...form, exercicio: form.exercicio ? Number(form.exercicio) : null, dataDecisao: form.dataDecisao || null }
  const r = await gravar(
    atual ? { metodo: 'PUT', caminho: `/processos/${atual.id}`, dados, versao: props.detalhe!.versao } : { metodo: 'POST', caminho: '/processos', dados },
  )
  erro.value = r.erro
  if (!r.erro) emit('salvo', (r.resposta as DetalheProcesso).processo.id)
}
</script>

<template>
  <q-card class="dialogo" role="dialog" aria-labelledby="titulo-processo">
    <q-form novalidate @submit.prevent="salvar">
      <q-card-section><h2 id="titulo-processo" class="titulo-dialogo">{{ atual ? `Alterar ${atual.numero}` : 'Novo processo do Tribunal' }}</h2></q-card-section>
      <q-card-section class="q-pt-none corpo">
        <div class="row q-col-gutter-md">
          <q-input v-model="form.numero" class="col-12 col-sm-5" label="Número do processo *" hint="Como no TCE-SP: TC-002036.989.24-2" maxlength="30" outlined dense />
          <q-select v-model="form.tipo" class="col-8 col-sm-5" :options="opcoes('TCE_TIPO_PROCESSO', atual?.tipo)" label="Tipo *" emit-value map-options outlined dense />
          <q-input v-model="form.exercicio" class="col-4 col-sm-2" label="Exercício" mask="####" unmasked-value outlined dense />
          <q-input v-model="form.assunto" class="col-12" label="Assunto *" maxlength="500" outlined dense />
          <q-input v-model="form.relator" class="col-12 col-sm-7" label="Relator" maxlength="150" outlined dense />
          <q-input v-model="form.fiscalizacao" class="col-12 col-sm-5" label="Diretoria de fiscalização" hint="Exemplo: GDF-6" maxlength="100" outlined dense />
          <q-select v-model="form.resultado" class="col-12 col-sm-7" :options="opcoes('TCE_RESULTADO', atual?.resultado, form.dataDecisao)" label="Resultado do julgamento" emit-value map-options outlined dense clearable clear-icon="sym_r_close" />
          <q-input v-model="form.dataDecisao" class="col-12 col-sm-5" type="date" stack-label label="Data da decisão" :max="hojeIso()" outlined dense />
          <q-input v-model="form.link" class="col-12" label="Link no site do Tribunal" maxlength="500" outlined dense />
          <q-input v-model="form.observacao" class="col-12" type="textarea" autogrow label="Observação" maxlength="2000" outlined dense />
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
.corpo { max-height: 72vh; overflow-x: hidden; overflow-y: auto; }
</style>

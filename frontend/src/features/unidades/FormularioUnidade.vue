<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import AvisoDaConsulta from '../consultas/AvisoDaConsulta.vue'
import { usePreenchimento } from '../consultas/preenchimento'
import { formatarData, hojeIso } from '../receita/formato'
import { useListasSistema, valeEm } from '../tabelas/listas'
import {
  dadosDaUnidade,
  type DadosUnidade,
  dentroDe,
  type DetalheUnidade,
  opcoesRegional,
  opcoesUnidade,
  unidadeVazia,
  useMudarUnidade,
  useUnidades,
} from './unidades'

/** Inclui, corrige ou registra mudança de uma Unidade ou Regional. Sem "detalhe", inclui. */
const props = defineProps<{ detalhe?: DetalheUnidade; regional?: boolean }>()
const emit = defineEmits<{ salvo: [id: number]; fechar: [] }>()

const hoje = hojeIso()
const unidade = props.detalhe?.unidade
const ehRegional = unidade?.regional ?? props.regional === true
const encerrada = unidade?.situacao === 'ENCERRADA'
const oQue = ehRegional ? 'Regional' : 'Unidade'

const lista = useUnidades()
const listas = useListasSistema()
const mudar = useMudarUnidade()

type Modo = 'incluir' | 'corrigir' | 'mudar'
const modo = ref<Modo>(!unidade ? 'incluir' : encerrada ? 'mudar' : 'corrigir')
const form = reactive<DadosUnidade>(unidade ? dadosDaUnidade(unidade, hoje) : unidadeVazia(ehRegional, hoje))
const erro = ref<string | null>(null)
const { iniciar, peloCep, avisoCep, consultandoCep } = usePreenchimento(form)
iniciar()

const titulo = !unidade ? `Nova ${oQue}` : encerrada ? `Voltar a usar ${unidade.nome}` : `Alterar ${unidade.nome}`
const comData = computed(() => modo.value !== 'corrigir')

const tipos = computed(() =>
  (listas.data.value?.listas.find((l) => l.codigo === 'TIPO_UNIDADE')?.itens ?? [])
    .filter((i) => i.codigo === unidade?.tipo || i.periodos.some((p) => valeEm(p, hoje)))
    .map((i) => ({ value: i.codigo, label: i.periodos[0].descricao })),
)
const regionais = computed(() => opcoesRegional(lista.data.value, form.regionalId))
/** Menos ela mesma e as que já ficam dentro dela. */
const superiores = computed(() => {
  const fora = unidade ? new Set([unidade.id, ...dentroDe(lista.data.value, unidade.id).map((u) => u.id)]) : null
  return opcoesUnidade(lista.data.value, form.superiorId).filter((o) => !fora?.has(o.value))
})
const superior = computed(() => lista.data.value?.find((u) => u.id === form.superiorId))

async function gravar() {
  erro.value = null
  if (!form.nome.trim()) return void (erro.value = 'Informe o nome.')
  if (comData.value && (!form.inicio || !form.motivo?.trim())) return void (erro.value = 'Informe a data e o motivo.')
  const dados = { ...form }
  try {
    const r = await mudar.mutateAsync(
      modo.value === 'incluir'
        ? { tipo: 'incluir', dados }
        : { tipo: modo.value, id: unidade!.id, versao: props.detalhe!.versao, dados },
    )
    emit('salvo', r ? r.id : unidade!.id)
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}
</script>

<template>
  <q-card class="dialogo" role="dialog" aria-labelledby="titulo-unidade">
    <q-form novalidate @submit.prevent="gravar">
      <q-card-section><h2 id="titulo-unidade" class="titulo-dialogo">{{ titulo }}</h2></q-card-section>
      <q-card-section class="q-pt-none corpo">
        <div v-if="unidade && !encerrada" class="column">
          <q-radio v-model="modo" val="corrigir" color="primary" label="Corrigir ou completar os dados" />
          <q-radio v-model="modo" val="mudar" color="primary" :label="`A ${oQue} mudou a partir de uma data (os dados de antes ficam no histórico)`" />
        </div>
        <div v-if="comData" class="row q-col-gutter-md">
          <q-input
            v-model="form.inicio"
            class="col-12 col-sm-4"
            type="date"
            stack-label
            :label="modo === 'incluir' ? 'Em uso desde *' : encerrada ? 'Volta a ser usada em *' : 'Mudou em *'"
            outlined
            dense
          />
          <q-input v-model="form.motivo" class="col-12 col-sm-8" label="Motivo *" maxlength="500" outlined dense />
        </div>

        <div class="row q-col-gutter-md">
          <q-input v-model="form.nome" class="col-12 col-sm-9" :label="`Nome da ${oQue} *`" maxlength="300" outlined dense autofocus />
          <q-input v-model="form.sigla" class="col-12 col-sm-3" label="Sigla" maxlength="20" outlined dense />
          <template v-if="!ehRegional">
            <q-select v-model="form.tipo" class="col-12 col-sm-4" :options="tipos" label="Tipo *" emit-value map-options outlined dense />
            <SelectPesquisavel
              v-model="form.superiorId as number | null"
              class="col-12 col-sm-8"
              :opcoes="superiores"
              rotulo="Fica dentro de qual Unidade?"
              hint="Deixe em branco se não fica dentro de outra"
            />
            <div class="col-12">
              <p v-if="superior" class="aviso q-my-none">
                <q-icon name="sym_r_map" />Regional:
                {{ superior.regionalNome ? `${superior.regionalNome}, a mesma de ${superior.nome}` : `a de ${superior.nome}, que ainda não tem Regional` }}.
              </p>
              <SelectPesquisavel
                v-else
                v-model="form.regionalId as number | null"
                :opcoes="regionais"
                rotulo="Regional"
                :hint="regionais.length ? undefined : 'Cadastre primeiro em Unidades da Defensoria › Regionais'"
              />
            </div>
          </template>
        </div>

        <h3 class="titulo-secao">Endereço</h3>
        <div class="row q-col-gutter-md">
          <q-input v-model="form.cep" class="col-5 col-sm-3" label="CEP" mask="#####-###" outlined dense :loading="consultandoCep" @update:model-value="peloCep" />
          <q-input v-model="form.logradouro" class="col-12 col-sm-9" label="Logradouro (rua, avenida…)" maxlength="300" outlined dense />
          <q-input v-model="form.numero" class="col-5 col-sm-3" label="Número" maxlength="20" outlined dense />
          <q-input v-model="form.complemento" class="col-7 col-sm-4" label="Complemento" maxlength="100" outlined dense />
          <q-input v-model="form.bairro" class="col-12 col-sm-5" label="Bairro" maxlength="100" outlined dense />
          <q-input v-model="form.municipio" class="col-9 col-sm-10" label="Município" maxlength="100" outlined dense />
          <q-input v-model="form.uf" class="col-3 col-sm-2" label="UF" maxlength="2" outlined dense />
          <AvisoDaConsulta :aviso="avisoCep" />
        </div>
        <q-input v-model="form.observacao" type="textarea" autogrow label="Observação" maxlength="2000" outlined dense />
        <q-toggle
          v-if="!ehRegional && modo !== 'mudar'"
          v-model="form.noPortal"
          color="primary"
          label="O fornecedor pode escolher esta Unidade no portal, ao enviar a nota fiscal"
        />
        <p v-if="modo === 'mudar' && form.inicio && form.inicio > hoje" class="texto-secundario q-mb-none">
          Os dados novos passam a valer sozinhos em {{ formatarData(form.inicio) }}.
        </p>
        <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
      </q-card-section>
      <q-card-actions align="right">
        <q-btn outline color="primary" no-caps label="Cancelar" @click="emit('fechar')" />
        <q-btn unelevated color="primary" no-caps type="submit" label="Salvar" :loading="mudar.isPending.value" />
      </q-card-actions>
    </q-form>
  </q-card>
</template>

<style scoped>
.dialogo { width: 760px; max-width: 95vw; }
.corpo { max-height: 72vh; overflow-x: hidden; overflow-y: auto; }
.corpo > .row { margin-bottom: 16px; }
.corpo > .column { margin-bottom: 20px; }
.titulo-secao { font-size: 1.05rem; line-height: 1.5rem; font-weight: 600; margin: 4px 0 8px; }
</style>

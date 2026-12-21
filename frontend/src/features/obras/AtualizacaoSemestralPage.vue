<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useAcesso } from '../inicio/usuario'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarData, hojeIso } from '../receita/formato'
import {
  baixarArquivo,
  type LinhaSemestral,
  parametrosSemestre,
  useAtualizacaoSemestral,
  useRegistrarEnviosSemestre,
} from './obras'
import SeloSituacao from './SeloSituacao.vue'

/**
 * Obras › Atualização semestral: no fim de junho e de dezembro, o TCE-SP pede a situação de cada obra em andamento.
 * A tela lista as obras do semestre, mostra o que falta, baixa um .zip com um arquivo JSON por obra e registra o envio.
 */
const podeEditar = useAcesso('obras').editar
const unidades = useUnidadesGestoras()

const hoje = new Date()
const anoAtual = hoje.getFullYear()
const filtro = reactive({
  ano: anoAtual,
  mes: hoje.getMonth() < 6 ? 6 : 12,
  unidadeGestoraId: null as number | null,
})
const lista = useAtualizacaoSemestral(filtro)
const registrar = useRegistrarEnviosSemestre()

const anos = Array.from({ length: 6 }, (_, i) => anoAtual + 1 - i)
const semestres = [
  { value: 6, label: '1º semestre (situação em 30/06)' },
  { value: 12, label: '2º semestre (situação em 31/12)' },
]
const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))

const linhas = computed(() => lista.data.value ?? [])
const prontas = computed(() => linhas.value.filter((l) => l.pendencias.length === 0))
const enviadas = computed(() => linhas.value.filter((l) => l.envio))
const selecionadas = ref<LinhaSemestral[]>([])

const erro = ref<string | null>(null)
const aviso = ref<string | null>(null)
const baixando = ref(false)

async function baixarZip() {
  erro.value = null
  baixando.value = true
  try {
    await baixarArquivo(`/obras/atualizacao-semestral/arquivo${parametrosSemestre(filtro)}`, 'audesp-atualizacao-semestral.zip')
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível gerar o arquivo.'
  } finally {
    baixando.value = false
  }
}

// ---------- Registrar envio ----------
const aberto = ref(false)
const form = reactive({ dataEnvio: hojeIso() as string | null, protocolo: '' })
const erroEnvio = ref<string | null>(null)

function abrirEnvio() {
  form.dataEnvio = hojeIso()
  form.protocolo = ''
  erroEnvio.value = null
  aberto.value = true
}

async function salvarEnvio() {
  if (!form.dataEnvio) return void (erroEnvio.value = 'Informe a data do envio.')
  try {
    const r = await registrar.mutateAsync({
      ano: filtro.ano,
      mes: filtro.mes,
      obraIds: selecionadas.value.filter((l) => l.pendencias.length === 0).map((l) => l.obra.id),
      dataEnvio: form.dataEnvio,
      protocolo: form.protocolo.trim() || null,
    })
    aberto.value = false
    selecionadas.value = []
    aviso.value = `Envio registrado para ${r.length} obra(s).`
  } catch (e) {
    erroEnvio.value = e instanceof ErroApi ? e.message : 'Não foi possível registrar o envio.'
  }
}

const colunas = colunasOrdenaveis([
  { name: 'obra', label: 'Obra', field: (l: LinhaSemestral) => l.obra.nome, align: 'left' as const },
  { name: 'situacao', label: 'Situação que vai para o TCE-SP', field: (l: LinhaSemestral) => l.situacao?.codigo, align: 'left' as const },
  { name: 'conferencia', label: 'Conferência', field: (l: LinhaSemestral) => l.pendencias.length, align: 'left' as const },
  { name: 'envio', label: 'Envio', field: (l: LinhaSemestral) => l.envio?.dataEnvio, align: 'left' as const },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <p class="sobretitulo">Obras</p>
      <h1 class="titulo-pagina">Atualização semestral de obras</h1>
    </header>
    <p class="texto-secundario q-my-none">
      O TCE-SP pede, a cada semestre, a situação de todas as obras não encerradas (Audesp, “Atualização Semestral de
      Obras”). Vale a última situação registrada até o fim do semestre. Obras sem situação no semestre vão como “em
      execução”.
    </p>

    <div class="filtros bg-creme" role="search" aria-label="Semestre">
      <div class="row q-col-gutter-md">
      <q-select v-model="filtro.ano" class="col-6 col-md-2" :options="anos" label="Ano" outlined dense />
      <q-select
        v-model="filtro.mes"
        class="col-6 col-md-4"
        :options="semestres"
        label="Semestre"
        emit-value
        map-options
        outlined
        dense
      />
      <SelectPesquisavel v-model="filtro.unidadeGestoraId" class="col-12 col-md-6" :opcoes="opcoesUg" rotulo="Unidade Gestora" />
      </div>
    </div>

    <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" />{{ aviso }}</p>
    <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.error.value" class="texto-alerta">Não foi possível carregar: {{ lista.error.value.message }}</p>
    <template v-else>
      <div class="row items-center justify-between q-gutter-sm">
        <p class="q-my-none" aria-live="polite">
          {{ linhas.length }} obra(s) no semestre · <strong>{{ prontas.length }}</strong> pronta(s) para gerar ·
          {{ enviadas.length }} já enviada(s)
        </p>
        <div class="row q-gutter-sm">
          <q-btn
            unelevated
            color="primary"
            no-caps
            icon="sym_r_folder_zip"
            label="Baixar arquivos (.zip)"
            :disable="prontas.length === 0"
            :loading="baixando"
            @click="baixarZip"
          />
          <q-btn
            v-if="podeEditar"
            outline
            color="primary"
            no-caps
            icon="sym_r_send"
            :label="`Registrar envio (${selecionadas.length})`"
            :disable="selecionadas.length === 0"
            @click="abrirEnvio"
          />
        </div>
      </div>
      <p class="texto-secundario q-my-none pequeno">
        O .zip leva um arquivo por obra pronta. Obras com pendências ficam fora até serem corrigidas.
      </p>

      <p v-if="linhas.length === 0" class="vazio">Nenhuma obra para informar neste semestre.</p>
      <q-table
        v-else
        v-model:selected="selecionadas"
        class="tabela-grp"
        flat
        bordered
        dense
        :rows="linhas"
        :columns="colunas"
        :row-key="(l: LinhaSemestral) => l.obra.id"
        :selection="podeEditar ? 'multiple' : 'none'"
        hide-bottom
        :pagination="{ rowsPerPage: 0 }"
      >
        <template #body="props">
          <q-tr :props="props">
            <q-td v-if="podeEditar" auto-width>
              <q-checkbox
                v-model="props.selected"
                :disable="props.row.pendencias.length > 0"
                :aria-label="`Selecionar ${props.row.obra.nome}`"
              />
            </q-td>
            <q-td class="quebra">
              <router-link :to="`/obras/${props.row.obra.id}?aba=situacoes`">{{ props.row.obra.nome }}</router-link>
              <div class="texto-secundario pequeno">
                Contrato {{ props.row.obra.contrato.numeroAno }} · UG {{ props.row.obra.contrato.unidadeGestoraCodigo }}
              </div>
            </q-td>
            <q-td class="quebra">
              <template v-if="props.row.situacao">
                <SeloSituacao :grupo="props.row.situacao.grupo" class="q-mr-sm" />
                {{ props.row.situacao.codigo }} - {{ props.row.situacao.descricao }}
              </template>
              <span v-else class="texto-secundario">Sem situação registrada</span>
              <div v-if="props.row.dataSituacao" class="texto-secundario pequeno">
                data informada: {{ formatarData(props.row.dataSituacao) }}
              </div>
            </q-td>
            <q-td class="quebra">
              <ul v-if="props.row.pendencias.length" class="pendencias texto-alerta">
                <li v-for="p in props.row.pendencias" :key="p">{{ p }}</li>
              </ul>
              <span v-else class="texto-verde"><q-icon name="sym_r_check_circle" /> Pronta</span>
            </q-td>
            <q-td>
              <template v-if="props.row.envio">
                {{ formatarData(props.row.envio.dataEnvio) }}
                <div v-if="props.row.envio.protocolo" class="texto-secundario pequeno">
                  protocolo {{ props.row.envio.protocolo }}
                </div>
              </template>
              <span v-else class="texto-secundario">Não enviada</span>
            </q-td>
          </q-tr>
        </template>
      </q-table>
    </template>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-envio-semestral">
        <q-form novalidate @submit.prevent="salvarEnvio">
          <q-card-section>
            <h2 id="titulo-envio-semestral" class="titulo-dialogo">Registrar envio ao TCE-SP</h2>
            <p class="texto-secundario q-mb-none">
              {{ selecionadas.length }} obra(s) · {{ filtro.mes === 6 ? '1º' : '2º' }} semestre de {{ filtro.ano }}
            </p>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <q-input
              v-model="form.dataEnvio"
              class="col-12 col-sm-5"
              type="date"
              stack-label
              label="Data do envio *"
              outlined
              dense
              :max="hojeIso()"
            />
            <q-input v-model="form.protocolo" class="col-12 col-sm-7" label="Protocolo do Audesp" maxlength="60" outlined dense />
            <p v-if="erroEnvio" role="alert" class="col-12 aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroEnvio }}</p>
          </q-card-section>
          <q-card-actions align="right" class="q-pa-md">
            <q-btn v-close-popup outline color="primary" label="Cancelar" />
            <q-btn type="submit" unelevated color="primary" label="Registrar" :loading="registrar.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.filtros {
  padding: 1rem;
  border-radius: 8px;
  border: 1px solid var(--grp-interface);
}
.pequeno { font-size: 0.75rem; }
.quebra { white-space: normal; min-width: 200px; }
.pendencias { margin: 0; padding-left: 1.1rem; font-size: 0.8rem; }
.dialogo { width: 100%; max-width: 560px; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>

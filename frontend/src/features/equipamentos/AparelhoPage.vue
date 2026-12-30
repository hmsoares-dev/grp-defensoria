<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAcesso } from '../inicio/usuario'
import { formatarData } from '../receita/formato'
import DialogoTermo from './DialogoTermo.vue'
import { type DetalheAparelho, type Entrega, ESPECIES, type EspecieAparelho, formatarLinha, type SituacaoAparelho, SITUACOES, useAparelho, useGravar } from './equipamentos'
import FormularioAparelho from './FormularioAparelho.vue'
import FormularioDevolucao from './FormularioDevolucao.vue'
import FormularioEntrega from './FormularioEntrega.vue'
import SeiTexto from './SeiTexto.vue'

/** Página do celular ou modem: os dados, com quem está, os termos e todas as entregas. */
const props = defineProps<{ id: number; especie: EspecieAparelho }>()
const router = useRouter()
const $q = useQuasar()
const { editar: podeEditar, completo: podeExcluir } = useAcesso('equipamentos')
const consulta = useAparelho(() => props.id)
const { gravar, gravando } = useGravar()
const nomes = computed(() => ESPECIES[props.especie])

const detalhe = computed(() => consulta.data.value)
const a = computed(() => detalhe.value?.aparelho)
const entregas = computed(() => detalhe.value?.entregas ?? [])

const alterando = ref(false)
const entregando = reactive<{ aberto: boolean; entrega?: Entrega }>({ aberto: false })
const devolvendo = reactive<{ aberto: boolean; entrega?: Entrega }>({ aberto: false })
const termo = reactive<{ aberto: boolean; entrega?: Entrega; devolucao: boolean }>({ aberto: false, devolucao: false })
const abrirEntrega = (entrega?: Entrega) => Object.assign(entregando, { aberto: true, entrega })
const abrirDevolucao = (entrega: Entrega) => Object.assign(devolvendo, { aberto: true, entrega })
const abrirTermo = (entrega: Entrega, devolucao: boolean) => Object.assign(termo, { aberto: true, entrega, devolucao })

/** Depois de registrar, o termo novo já aparece para ser levado ao SEI. */
function entregaSalva(d: DetalheAparelho) {
  const nova = !entregando.entrega
  entregando.aberto = false
  if (nova) abrirTermo(d.entregas[0], false)
}
function devolucaoSalva(d: DetalheAparelho) {
  const antes = devolvendo.entrega!
  devolvendo.aberto = false
  const e = d.entregas.find((x) => x.id === antes.id)
  if (!antes.desfecho && e?.termoDevolucao) abrirTermo(e, true)
}

// ---------- Situação ----------
const mudando = ref(false)
const erroSituacao = ref<string | null>(null)
const nova = reactive<{ situacao: SituacaoAparelho | null; motivo: string; versao: string }>({ situacao: null, motivo: '', versao: '' })
const situacoes = computed(() =>
  Object.entries(SITUACOES)
    .filter(([s]) => s !== 'EM_USO' && s !== a.value?.situacao)
    .map(([value, label]) => ({ value, label })),
)
function abrirSituacao() {
  Object.assign(nova, { situacao: null, motivo: '', versao: detalhe.value!.versao })
  erroSituacao.value = null
  mudando.value = true
}
async function salvarSituacao() {
  if (!nova.situacao || !nova.motivo.trim()) return void (erroSituacao.value = 'Escolha a situação e informe o motivo.')
  const { versao, ...dados } = nova
  erroSituacao.value = (await gravar({ metodo: 'PUT', caminho: `/aparelhos/${props.id}/situacao`, dados, versao })).erro
  if (!erroSituacao.value) mudando.value = false
}

function confirmar(title: string, message: string, rotulo: string, caminho: string, sair = false) {
  $q.dialog({
    title,
    message,
    cancel: { label: 'Voltar', outline: true, color: 'primary' },
    ok: { label: rotulo, unelevated: true, color: 'negative' },
  }).onOk(async () => {
    const { erro } = await gravar({ metodo: 'DELETE', caminho }, sair)
    if (erro) $q.notify({ message: erro, color: 'negative' })
    else if (sair) void router.push(nomes.value.rota)
  })
}
const excluir = () => confirmar(`Excluir “${a.value?.modelo}”?`, 'Só para cadastro feito por engano. Para tirar de uso, mude a situação para baixado.', 'Excluir', `/aparelhos/${props.id}`, true)
const excluirEntrega = (e: Entrega) =>
  confirmar('Excluir a entrega?', `Só para entrega registrada por engano. Se ${e.responsavel} já devolveu o aparelho, registre a devolução.`, 'Excluir', `/entregas/${e.id}`)
const cancelarDevolucao = (e: Entrega) =>
  confirmar('Cancelar o que foi registrado?', `O aparelho volta a constar com ${e.responsavel}.${e.termoDevolucao ? ' O termo de devolução é apagado.' : ''}`, 'Cancelar o registro', `/entregas/${e.id}/devolucao`)
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <q-btn flat dense no-caps color="primary" icon="sym_r_arrow_back" :label="nomes.muitos" :to="nomes.rota" />
      <p class="sobretitulo q-mt-sm">{{ especie === 'CELULAR' ? 'Celular' : 'Modem' }} institucional</p>
      <div class="cabecalho">
        <h1 class="titulo-pagina">{{ a?.modelo ?? nomes.muitos }}</h1>
        <div v-if="a" class="botoes">
          <q-btn v-if="podeExcluir && !entregas.length" flat no-caps color="negative" icon="sym_r_delete" label="Excluir" @click="excluir" />
          <template v-if="podeEditar">
            <q-btn outline no-caps color="primary" icon="sym_r_edit" label="Alterar" @click="alterando = true" />
            <q-btn v-if="!a.atual" outline no-caps color="primary" label="Mudar a situação" @click="abrirSituacao" />
            <q-btn v-if="a.situacao === 'DISPONIVEL'" unelevated no-caps color="primary" label="Entregar" @click="abrirEntrega()" />
            <q-btn v-if="a.atual" unelevated no-caps color="primary" label="Registrar a devolução" @click="abrirDevolucao(a.atual)" />
          </template>
        </div>
      </div>
    </header>

    <p v-if="consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="consulta.error.value" role="alert" class="aviso aviso--alerta">
      <q-icon name="sym_r_error" />Não foi possível carregar: {{ consulta.error.value.message }}
    </p>

    <template v-else-if="a">
      <dl class="dados bg-creme">
        <div><dt>Situação</dt><dd><strong>{{ SITUACOES[a.situacao] }}</strong></dd></div>
        <div><dt>Número da linha</dt><dd>{{ formatarLinha(a.linha) || 'Sem linha' }}{{ a.operadoraNome ? `, ${a.operadoraNome}` : '' }}</dd></div>
        <div><dt>IMEI</dt><dd>{{ a.imei }}<template v-if="a.imei2"><br />{{ a.imei2 }}</template></dd></div>
        <div v-if="a.patrimonio"><dt>Patrimônio</dt><dd>{{ a.patrimonio }}</dd></div>
        <div v-if="a.contrato"><dt>Contrato</dt><dd>{{ a.contrato }}</dd></div>
        <template v-if="a.atual">
          <div><dt>Responsável</dt><dd><strong>{{ a.atual.responsavel }}</strong></dd></div>
          <div v-if="a.atual.unidadeNome"><dt>Unidade</dt><dd>{{ a.atual.unidadeNome }}</dd></div>
          <div><dt>Entregue em</dt><dd>{{ formatarData(a.atual.dataEntrega) }}</dd></div>
          <div><dt>Termo de recebimento no SEI</dt><dd><SeiTexto :sei="a.atual.sei" :falta="a.atual.faltaSei" /></dd></div>
        </template>
        <div v-if="a.motivoSituacao" class="largo"><dt>Motivo da situação</dt><dd class="texto-livre">{{ a.motivoSituacao }}</dd></div>
        <div v-if="a.observacao" class="largo"><dt>Observação</dt><dd class="texto-livre">{{ a.observacao }}</dd></div>
      </dl>

      <section>
        <h2 class="titulo-secao">Entregas ({{ entregas.length }})</h2>
        <p v-if="!entregas.length" class="texto-secundario">Este aparelho ainda não foi entregue a ninguém.</p>
        <q-card v-for="(e, i) in entregas" :key="e.id" flat bordered class="q-mb-md">
          <q-card-section class="cabecalho q-pb-none">
            <h3 class="nome">{{ e.responsavel }}<span v-if="!e.desfecho" class="texto-secundario"> · está com o aparelho</span></h3>
            <span class="texto-secundario detalhe">Registrada por {{ e.registradoPor }}</span>
          </q-card-section>
          <q-card-section class="lados">
            <div>
              <h4 class="titulo-lado">Recebimento em {{ formatarData(e.dataEntrega) }}</h4>
              <dl class="linhas">
                <div v-if="e.matricula || e.cargo"><dt>Matrícula e cargo</dt><dd>{{ [e.matricula, e.cargo].filter(Boolean).join(', ') }}</dd></div>
                <div v-if="e.unidadeNome"><dt>Unidade</dt><dd>{{ e.unidadeNome }}</dd></div>
                <div v-if="e.linha"><dt>Linha</dt><dd>{{ formatarLinha(e.linha) }}</dd></div>
                <div v-if="e.acessorios"><dt>Acessórios</dt><dd>{{ e.acessorios }}</dd></div>
                <div v-if="e.estado"><dt>Estado</dt><dd>{{ e.estado }}</dd></div>
                <div><dt>Termo no SEI</dt><dd><SeiTexto :sei="e.sei" :falta="e.faltaSei" /></dd></div>
                <div v-if="e.observacao"><dt>Observação</dt><dd class="texto-livre">{{ e.observacao }}</dd></div>
              </dl>
              <div class="botoes">
                <q-btn outline dense no-caps class="q-px-sm" color="primary" icon="sym_r_description" label="Termo de recebimento" @click="abrirTermo(e, false)" />
                <q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_edit" :label="e.sei ? 'Alterar entrega' : 'Alterar ou informar o SEI'" @click="abrirEntrega(e)" />
                <q-btn v-if="podeExcluir && !e.desfecho" flat dense no-caps color="primary" icon="sym_r_delete" label="Excluir entrega" @click="excluirEntrega(e)" />
              </div>
            </div>
            <div v-if="e.desfecho && e.dataDevolucao">
              <h4 class="titulo-lado">{{ e.desfecho === 'EXTRAVIADO' ? 'Extravio' : 'Devolução' }} em {{ formatarData(e.dataDevolucao) }}</h4>
              <dl class="linhas">
                <div v-if="e.recebedor"><dt>Recebido por</dt><dd>{{ e.recebedor }}</dd></div>
                <div v-if="e.acessoriosDevolvidos"><dt>Acessórios</dt><dd>{{ e.acessoriosDevolvidos }}</dd></div>
                <div v-if="e.estadoDevolucao"><dt>Estado</dt><dd>{{ e.estadoDevolucao }}</dd></div>
                <div v-if="e.seiDevolucao || e.faltaSeiDevolucao">
                  <dt>{{ e.termoDevolucao ? 'Termo no SEI' : 'SEI' }}</dt><dd><SeiTexto :sei="e.seiDevolucao" :falta="e.faltaSeiDevolucao" /></dd>
                </div>
                <div v-if="e.observacaoDevolucao"><dt>Observação</dt><dd class="texto-livre">{{ e.observacaoDevolucao }}</dd></div>
              </dl>
              <div class="botoes">
                <q-btn v-if="e.termoDevolucao" outline dense no-caps class="q-px-sm" color="primary" icon="sym_r_description" label="Termo de devolução" @click="abrirTermo(e, true)" />
                <q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_edit" :label="e.seiDevolucao ? 'Alterar' : 'Alterar ou informar o SEI'" @click="abrirDevolucao(e)" />
                <q-btn v-if="podeExcluir && i === 0" flat dense no-caps color="primary" icon="sym_r_undo" label="Cancelar o registro" @click="cancelarDevolucao(e)" />
              </div>
            </div>
          </q-card-section>
        </q-card>
      </section>
    </template>

    <q-dialog v-model="alterando">
      <FormularioAparelho v-if="detalhe" :especie="detalhe.aparelho.especie" :detalhe="detalhe" @fechar="alterando = false" @salvo="alterando = false" />
    </q-dialog>
    <q-dialog v-model="entregando.aberto">
      <FormularioEntrega :aparelho-id="id" :entrega="entregando.entrega" @fechar="entregando.aberto = false" @salvo="entregaSalva" />
    </q-dialog>
    <q-dialog v-model="devolvendo.aberto">
      <FormularioDevolucao v-if="devolvendo.entrega" :entrega="devolvendo.entrega" @fechar="devolvendo.aberto = false" @salvo="devolucaoSalva" />
    </q-dialog>
    <q-dialog v-model="termo.aberto">
      <DialogoTermo v-if="termo.entrega" :entrega="termo.entrega" :devolucao="termo.devolucao" @fechar="termo.aberto = false" />
    </q-dialog>
    <q-dialog v-model="mudando">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-situacao">
        <q-card-section><h2 id="titulo-situacao" class="titulo-dialogo">Mudar a situação</h2></q-card-section>
        <q-card-section class="q-pt-none q-gutter-y-md">
          <q-select v-model="nova.situacao" :options="situacoes" label="Nova situação *" emit-value map-options outlined dense />
          <q-input v-model="nova.motivo" type="textarea" rows="3" label="Motivo *" maxlength="1000" outlined dense />
          <p v-if="erroSituacao" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroSituacao }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" no-caps label="Cancelar" @click="mudando = false" />
          <q-btn unelevated color="primary" no-caps label="Salvar" :loading="gravando" @click="salvarSituacao" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.botoes { display: flex; flex-wrap: wrap; gap: 8px; }
.cabecalho { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px; }
.titulo-secao { font-size: 1.05rem; line-height: 1.5rem; font-weight: 600; margin: 8px 0; }
.nome { font-size: 1rem; line-height: 1.5rem; font-weight: 700; margin: 0; }
.nome span { font-weight: 400; }
.titulo-lado { font-size: 0.95rem; line-height: 1.4rem; font-weight: 600; margin: 0 0 8px; }
.detalhe { font-size: 0.85em; }
.dialogo { width: 560px; max-width: 95vw; }
.dados { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 16px; margin: 12px 0 0; padding: 16px; border-radius: 8px; }
.dados .largo { grid-column: 1 / -1; }
.dados dt, .linhas dt { color: var(--grp-texto-secundario); font-size: 0.85em; }
.dados dd, .linhas dd { margin: 0; }
.lados { display: grid; grid-template-columns: repeat(auto-fit, minmax(300px, 1fr)); gap: 24px; }
.linhas { display: grid; gap: 8px; margin: 0 0 12px; }
.linhas > div { display: grid; grid-template-columns: 130px 1fr; gap: 8px; align-items: baseline; }
.texto-livre { white-space: pre-line; }
</style>

<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAcesso } from '../inicio/usuario'
import { formatarData, hojeIso } from '../receita/formato'
import { type Distribuicao, useGravar, useLicenca } from './equipamentos'
import FormularioDistribuicao from './FormularioDistribuicao.vue'
import FormularioLicenca from './FormularioLicenca.vue'
import ValidadeTexto from './ValidadeTexto.vue'

/** Página da licença: o que foi contratado e com quem está cada uma. */
const props = defineProps<{ id: number }>()
const router = useRouter()
const $q = useQuasar()
const hoje = hojeIso()
const { editar: podeEditar, completo: podeExcluir } = useAcesso('equipamentos')
const consulta = useLicenca(() => props.id)
const { gravar, gravando } = useGravar()

const detalhe = computed(() => consulta.data.value)
const l = computed(() => detalhe.value?.licenca)
const distribuicoes = computed(() => detalhe.value?.distribuicoes ?? [])
const alterando = ref(false)
const distribuindo = reactive<{ aberto: boolean; distribuicao?: Distribuicao }>({ aberto: false })
const abrirDistribuicao = (distribuicao?: Distribuicao) => Object.assign(distribuindo, { aberto: true, distribuicao })

const retirando = ref(false)
const erroRetirada = ref<string | null>(null)
const r = reactive({ id: 0, versao: '', nome: '', entrega: '', data: hoje, motivo: null as string | null })
const quem = (d: Distribuicao) => d.responsavel ?? d.unidadeNome ?? ''
function abrirRetirada(d: Distribuicao) {
  Object.assign(r, { id: d.id, versao: d.versao, nome: quem(d), entrega: d.dataEntrega, data: d.dataRetirada ?? hoje, motivo: d.motivoRetirada })
  erroRetirada.value = null
  retirando.value = true
}
async function salvarRetirada() {
  if (!r.data) return void (erroRetirada.value = 'Informe a data.')
  const dados = { data: r.data, motivo: r.motivo }
  erroRetirada.value = (await gravar({ metodo: 'PUT', caminho: `/licencas/distribuicoes/${r.id}/retirada`, dados, versao: r.versao })).erro
  if (!erroRetirada.value) retirando.value = false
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
    else if (sair) void router.push('/equipamentos')
  })
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <q-btn flat dense no-caps color="primary" icon="sym_r_arrow_back" label="Licenças" to="/equipamentos" />
      <p class="sobretitulo q-mt-sm">Licença de software</p>
      <div class="cabecalho">
        <h1 class="titulo-pagina">{{ l?.produto ?? 'Licença' }}</h1>
        <div v-if="l" class="botoes">
          <q-btn v-if="podeExcluir && !distribuicoes.length" flat no-caps color="negative" icon="sym_r_delete" label="Excluir" @click="confirmar(`Excluir “${l.produto}”?`, 'Só para cadastro feito por engano.', 'Excluir', `/licencas/${id}`, true)" />
          <template v-if="podeEditar">
            <q-btn outline no-caps color="primary" icon="sym_r_edit" label="Alterar" @click="alterando = true" />
            <q-btn unelevated no-caps color="primary" label="Distribuir" @click="abrirDistribuicao()" />
          </template>
        </div>
      </div>
    </header>

    <p v-if="consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="consulta.error.value" role="alert" class="aviso aviso--alerta">
      <q-icon name="sym_r_error" />Não foi possível carregar: {{ consulta.error.value.message }}
    </p>

    <template v-else-if="l">
      <dl class="dados bg-creme">
        <div><dt>Disponíveis</dt><dd><strong>{{ l.saldo }}</strong> de {{ l.quantidade }} contratadas</dd></div>
        <div><dt>Distribuídas</dt><dd>{{ l.distribuidas }}</dd></div>
        <div><dt>Fim da validade</dt><dd><ValidadeTexto :fim="l.fim" :validade="l.validade" /></dd></div>
        <div v-if="l.inicio"><dt>Início da validade</dt><dd>{{ formatarData(l.inicio) }}</dd></div>
        <div><dt>Tipo</dt><dd>{{ l.tipoNome }}</dd></div>
        <div v-if="l.fabricante"><dt>Fabricante</dt><dd>{{ l.fabricante }}</dd></div>
        <div v-if="l.contrato"><dt>Contrato</dt><dd>{{ l.contrato }}</dd></div>
        <div v-if="l.sei"><dt>SEI</dt><dd>{{ l.sei }}</dd></div>
        <div v-if="l.observacao" class="largo"><dt>Observação</dt><dd class="texto-livre">{{ l.observacao }}</dd></div>
      </dl>
      <p v-if="l.saldo < 0" class="aviso aviso--alerta"><q-icon name="sym_r_warning" />Há mais licenças distribuídas do que contratadas.</p>

      <section>
        <h2 class="titulo-secao">Com quem está ({{ distribuicoes.length }})</h2>
        <p v-if="!distribuicoes.length" class="texto-secundario">Nenhuma licença distribuída.</p>
        <q-markup-table v-else flat bordered dense wrap-cells class="tabela-grp">
          <thead>
            <tr>
              <th class="text-left">Responsável</th><th class="text-left">Unidade</th><th class="text-left">Conta ou computador</th><th class="text-right">Quantidade</th>
              <th class="text-left">Entregue em</th><th class="text-left">SEI</th><th class="text-left">Retirada</th><th v-if="podeEditar" aria-label="Ações"></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="d in distribuicoes" :key="d.id" :class="{ encerrada: d.dataRetirada }">
              <td>
                {{ d.responsavel }}<span v-if="!d.responsavel" class="texto-secundario">Toda a Unidade</span>
                <div class="texto-secundario detalhe">{{ [d.matricula, d.cargo].filter(Boolean).join(', ') }}</div>
                <div v-if="d.observacao" class="texto-secundario detalhe texto-livre">{{ d.observacao }}</div>
              </td>
              <td>{{ d.unidadeNome }}</td>
              <td>{{ d.conta }}</td>
              <td class="text-right">{{ d.quantidade }}</td>
              <td>{{ formatarData(d.dataEntrega) }}</td>
              <td>{{ d.sei }}</td>
              <td>
                <template v-if="d.dataRetirada">{{ formatarData(d.dataRetirada) }}<div class="texto-secundario detalhe">{{ d.motivoRetirada }}</div></template>
                <span v-else>Em uso</span>
              </td>
              <td v-if="podeEditar" class="text-right text-no-wrap">
                <q-btn v-if="!d.dataRetirada" flat dense no-caps color="primary" label="Retirar" :aria-label="`Retirar de ${quem(d)}`" @click="abrirRetirada(d)" />
                <q-btn v-else-if="podeExcluir" flat dense no-caps color="primary" label="Cancelar retirada" :aria-label="`Cancelar retirada de ${quem(d)}`" @click="confirmar('Cancelar a retirada?', `A licença volta a constar com ${quem(d)}.`, 'Cancelar a retirada', `/licencas/distribuicoes/${d.id}/retirada`)" />
                <q-btn flat dense round color="primary" icon="sym_r_edit" :aria-label="`Alterar entrega para ${quem(d)}`" @click="abrirDistribuicao(d)" />
                <q-btn v-if="podeExcluir" flat dense round color="primary" icon="sym_r_delete" :aria-label="`Excluir entrega para ${quem(d)}`" @click="confirmar('Excluir a entrega?', 'Só para entrega registrada por engano. Se a licença voltou, use Retirar, que mantém o histórico.', 'Excluir', `/licencas/distribuicoes/${d.id}`)" />
              </td>
            </tr>
          </tbody>
        </q-markup-table>
      </section>
    </template>

    <q-dialog v-model="alterando">
      <FormularioLicenca v-if="detalhe" :detalhe="detalhe" @fechar="alterando = false" @salvo="alterando = false" />
    </q-dialog>
    <q-dialog v-model="distribuindo.aberto">
      <FormularioDistribuicao v-if="l" :licenca="l" :distribuicao="distribuindo.distribuicao" @fechar="distribuindo.aberto = false" @salvo="distribuindo.aberto = false" />
    </q-dialog>
    <q-dialog v-model="retirando">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-retirada">
        <q-card-section><h2 id="titulo-retirada" class="titulo-dialogo">Retirar a licença de {{ r.nome }}</h2></q-card-section>
        <q-card-section class="q-pt-none q-gutter-y-md">
          <q-input v-model="r.data" type="date" stack-label label="Retirada em *" :min="r.entrega" :max="hoje" outlined dense />
          <q-input v-model="r.motivo" type="textarea" rows="2" label="Motivo" maxlength="500" outlined dense />
          <p v-if="erroRetirada" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroRetirada }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" no-caps label="Cancelar" @click="retirando = false" />
          <q-btn unelevated color="primary" no-caps label="Salvar" :loading="gravando" @click="salvarRetirada" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.botoes { display: flex; flex-wrap: wrap; gap: 8px; }
.cabecalho { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px; }
.titulo-secao { font-size: 1.05rem; line-height: 1.5rem; font-weight: 600; margin: 8px 0; }
.dialogo { width: 520px; max-width: 95vw; }
.dados { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 16px; margin: 12px 0 0; padding: 16px; border-radius: 8px; }
.dados .largo { grid-column: 1 / -1; }
.dados dt { color: var(--grp-texto-secundario); font-size: 0.85em; }
.dados dd { margin: 0; }
.detalhe { font-size: 0.85em; }
.encerrada td { color: var(--grp-texto-secundario); }
.texto-livre { white-space: pre-line; }
</style>

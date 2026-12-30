<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { formatarData } from '../receita/formato'
import DialogoTermo from './DialogoTermo.vue'
import { semAcento, SITUACOES_TERMO, type SituacaoTermo, type Termo, TERMOS, useTermos } from './equipamentos'
import TermoTexto from './TermoTexto.vue'
import { rotaEquipamento } from './tipos'

/** Todos os termos de recebimento e de devolução, e onde está a assinatura de cada um. */
const lista = useTermos()
const todos = computed(() => lista.data.value ?? [])
const texto = ref<string | null>('')
const situacao = ref<SituacaoTermo | null>(null)
const cartoes = computed(() =>
  (Object.keys(SITUACOES_TERMO) as SituacaoTermo[])
    .map((s) => ({ s, nome: SITUACOES_TERMO[s], total: todos.value.filter((t) => t.estado.situacao === s).length }))
    // o que esta Defensoria não usa não ocupa espaço
    .filter((c) => c.total || !['FALTA_SEI', 'SEI'].includes(c.s)),
)
const filtrados = computed(() => {
  const p = semAcento((texto.value ?? '').trim())
  return todos.value.filter(
    (t) =>
      (!situacao.value || t.estado.situacao === situacao.value) &&
      (!p || semAcento([t.responsavel, t.recebedor, t.unidadeNome, t.modelo, t.tipoNome, t.sei, t.estado.envio?.nome].join(' ')).includes(p)),
  )
})
const { linhas, ordenacao } = useOrdenacao(() => filtrados.value, {
  data: (t) => t.data,
  termo: (t) => TERMOS[t.termo],
  equipamento: (t) => `${t.tipoNome} ${t.modelo}`,
  responsavel: (t) => t.responsavel,
  unidade: (t) => t.unidadeNome,
  situacao: (t) => SITUACOES_TERMO[t.estado.situacao],
})

const aberto = reactive<{ mostra: boolean; termo?: Termo }>({ mostra: false })
const atual = computed(() => todos.value.find((t) => t.entregaId === aberto.termo?.entregaId && t.termo === aberto.termo.termo) ?? aberto.termo)
const abrir = (termo: Termo) => Object.assign(aberto, { mostra: true, termo })
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <p class="sobretitulo">Licenças e equipamentos</p>
      <h1 class="titulo-pagina">Termos</h1>
      <p class="texto-secundario q-mb-none">O termo nasce ao registrar a entrega ou a devolução. Abra para ler, enviar para a pessoa assinar ou baixar.</p>
    </header>
    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar os termos.</p>
    <template v-else>
      <div class="cartoes">
        <button v-for="c in cartoes" :key="c.s" type="button" class="cartao" :class="{ marcado: situacao === c.s }" :aria-pressed="situacao === c.s" @click="situacao = situacao === c.s ? null : c.s">
          <strong>{{ c.total }}</strong><span>{{ c.nome }}</span>
        </button>
      </div>
      <q-input v-model="texto" label="Pesquisar" placeholder="Pessoa, Unidade, equipamento ou SEI" outlined dense clearable clear-icon="sym_r_close" class="pesquisa">
        <template #prepend><q-icon name="sym_r_search" /></template>
      </q-input>
      <span class="texto-secundario">Mostrando {{ filtrados.length }} de {{ todos.length }}.</span>
      <p v-if="!filtrados.length" class="vazio">{{ todos.length ? 'Nada encontrado com esses filtros.' : 'Nenhum termo ainda. Abra um equipamento e use o botão Entregar.' }}</p>
      <q-markup-table v-else flat bordered dense wrap-cells class="tabela-grp">
        <thead>
          <tr>
            <ThOrdenavel :ordenacao="ordenacao" chave="data">Data</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="termo">Termo</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="responsavel">Responsável</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="unidade">Unidade</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="equipamento">Equipamento</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="situacao">Assinatura</ThOrdenavel>
            <th class="text-right">Ações</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="t in linhas" :key="`${t.entregaId}${t.termo}`">
            <td>{{ formatarData(t.data) }}</td>
            <td>{{ TERMOS[t.termo] }}</td>
            <td>{{ t.responsavel }}</td>
            <td>{{ t.unidadeNome }}</td>
            <td><router-link :to="rotaEquipamento(t.aparelhoId)">{{ t.tipoNome }} {{ t.modelo }}</router-link></td>
            <td><TermoTexto :estado="t.estado" :sei="t.sei" /></td>
            <td class="text-right">
              <q-btn flat dense no-caps color="primary" icon="sym_r_description" label="Abrir termo" :aria-label="`Abrir ${TERMOS[t.termo].toLowerCase()} de ${t.responsavel}`" @click="abrir(t)" />
            </td>
          </tr>
        </tbody>
      </q-markup-table>
    </template>

    <q-dialog v-model="aberto.mostra">
      <DialogoTermo
        v-if="atual"
        :entrega-id="atual.entregaId"
        :termo="atual.termo"
        :texto="atual.texto"
        :sei="atual.sei"
        :estado="atual.estado"
        :assina="atual.termo === 'DEVOLUCAO' ? atual.recebedor : atual.responsavel"
        @fechar="aberto.mostra = false"
      />
    </q-dialog>
  </section>
</template>

<style scoped>
.cartoes { display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: 12px; }
.cartao {
  display: flex; flex-direction: column; gap: 2px; padding: 12px 16px; text-align: left; font: inherit; color: inherit;
  background: transparent; border: 1px solid var(--grp-interface); border-radius: 8px; cursor: pointer;
}
.cartao strong { font-size: 1.5rem; line-height: 2rem; }
.cartao.marcado { outline: 2px solid var(--q-primary); }
.pesquisa { max-width: 480px; }
.vazio { border: 1px dashed var(--grp-interface); border-radius: 8px; padding: 2rem; text-align: center; color: var(--grp-texto-secundario); }
</style>

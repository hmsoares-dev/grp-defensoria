<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref, watch } from 'vue'
import { ErroApi } from '../../api/cliente'
import { cnpjValido } from '../contratos/contratos'
import { useAcesso } from '../inicio/usuario'
import { useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarData } from '../receita/formato'
import { textoEnvio, useAtualizarCatalogo, useAtualizarDominios, useAtualizarPdm, useCatalogo, useDominios, useSalvarUnidadePncp, useSituacaoPdm, useSituacaoPncp, useTodosEnvios } from './licitacoes'

const $q = useQuasar()
const situacao = useSituacaoPncp()
const unidades = useUnidadesGestoras()
const dominios = useDominios()
const envios = useTodosEnvios()
const salvar = useSalvarUnidadePncp()
const atualizar = useAtualizarDominios()
const pode = useAcesso('licitacoes.pncp')
const podeCatalogo = useAcesso('pca.aprovacao')
const catalogo = useCatalogo()
const atualizarCatalogo = useAtualizarCatalogo()
const pdm = useSituacaoPdm()
const atualizarPdm = useAtualizarPdm()

const status = computed(() => situacao.data.value?.status ?? null)
const formUg = reactive<Record<number, { cnpjOrgao: string; codigoUnidade: string; versao: string | null }>>({})
const erro = ref<string | null>(null)

watch(
  [() => unidades.data.value, () => situacao.data.value],
  ([ugs, s]) => {
    for (const u of ugs ?? []) {
      const c = s?.unidades.find((x) => x.unidadeGestoraId === u.id)
      formUg[u.id] = { cnpjOrgao: c?.cnpjOrgao ?? '', codigoUnidade: c?.codigoUnidade ?? '', versao: c?.versao ?? null }
    }
  },
  { immediate: true },
)

async function gravar(ugId: number) {
  erro.value = null
  if (!cnpjValido(formUg[ugId]!.cnpjOrgao)) return void (erro.value = 'CNPJ do órgão inválido.')
  try {
    await salvar.mutateAsync({ ugId, ...formUg[ugId]! })
    $q.notify({ type: 'positive', message: 'Dados da UG no PNCP salvos.' })
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

async function carregarCatalogo() {
  erro.value = null
  try {
    const r = await atualizarCatalogo.mutateAsync()
    const p = await atualizarPdm.mutateAsync()
    $q.notify({
      type: 'positive',
      message: `Catálogo atualizado: ${r.MATERIAL} classes de material, ${r.SERVICO} grupos de serviço e ${p.total.toLocaleString('pt-BR')} PDMs.`,
    })
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível atualizar.'
  }
}

async function atualizarTabelas() {
  erro.value = null
  try {
    const r = await atualizar.mutateAsync()
    $q.notify({ type: 'positive', message: `Tabelas atualizadas: ${Object.entries(r).map(([k, v]) => `${k} (${v})`).join(', ')}` })
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível atualizar.'
  }
}

const tabelas = computed(() => Object.entries(dominios.data.value?.tabelas ?? {}) as [string, { codigo: number; nome: string; ativo: boolean }[]][])
const nomes: Record<string, string> = {
  MODALIDADE: 'Modalidades',
  INSTRUMENTO_CONVOCATORIO: 'Instrumentos convocatórios',
  MODO_DISPUTA: 'Modos de disputa',
  CRITERIO_JULGAMENTO: 'Critérios de julgamento',
  AMPARO_LEGAL: 'Amparos legais',
  CATEGORIA_ITEM_PCA: 'Categorias do PCA',
  CATALOGO: 'Catálogos',
  TIPO_DOCUMENTO: 'Tipos de documento',
  TIPO_BENEFICIO: 'Benefícios ME/EPP',
}

const { linhas: enviosRecentes, ordenacao } = useOrdenacao(() => envios.data.value?.slice(0, 50), {
  quando: (e) => e.enviadoEm,
  oque: (e) => e.operacao,
  ambiente: (e) => e.ambiente,
  resultado: (e) => textoEnvio(e),
  por: (e) => e.enviadoPor,
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <p class="sobretitulo">Planejamento e Licitações</p>
      <h1 class="titulo-pagina">Integração com o PNCP</h1>
      <p class="texto-secundario q-mb-none">
        Portal Nacional de Contratações Públicas (Lei 14.133, art. 174). O GRP publica o PCA, as contratações, os documentos e os resultados.
      </p>
    </header>

    <div v-if="status" class="situacao bg-creme">
      <div>
        <span class="texto-secundario">Ambiente:</span>
        <strong>{{ status.ambiente === 'PRODUCAO' ? ' Produção (portal oficial)' : ' Treinamento (testes, nada é publicado de verdade)' }}</strong>
      </div>
      <div class="texto-secundario">Endereço: <span class="codigo">{{ status.enderecoBase }}</span></div>
      <div>
        <q-icon :name="status.configurado ? 'sym_r_check_circle' : 'sym_r_warning'" :color="status.configurado ? 'positive' : 'negative'" />
        {{
          status.configurado
            ? 'Usuário do PNCP configurado no servidor.'
            : 'Usuário e senha do PNCP ainda não configurados. A equipe de TI define GRP_PNCP_USUARIO e GRP_PNCP_SENHA (e GRP_PNCP_AMBIENTE=PRODUCAO quando for para valer). Enquanto isso, dá para ver a prévia do que seria enviado.'
        }}
      </div>
    </div>
    <p v-if="erro" role="alert" class="texto-alerta">{{ erro }}</p>

    <div class="bloco">
      <h2 class="subtitulo">Unidades Gestoras no PNCP</h2>
      <p class="texto-secundario">CNPJ do órgão e código da unidade cadastrada no PNCP (a UASG do Compras.gov.br, ex.: 990037), usados em todos os envios da UG.</p>
      <div v-for="u in unidades.data.value" :key="u.id" class="row q-col-gutter-sm items-center q-mb-sm">
        <div class="col-12 col-md-5">{{ u.codigo }} · {{ u.nome }}</div>
        <template v-if="formUg[u.id]">
          <q-input v-model="formUg[u.id]!.cnpjOrgao" class="col-6 col-md-3" label="CNPJ do órgão" mask="XX.XXX.XXX/XXXX-##" outlined dense :readonly="!pode.editar.value" />
          <q-input v-model="formUg[u.id]!.codigoUnidade" class="col-4 col-md-2" label="Código da unidade (UASG)" outlined dense :readonly="!pode.editar.value" />
          <div class="col-2 col-md-2">
            <q-btn v-if="pode.editar.value" outline color="primary" icon="sym_r_save" label="Salvar" @click="gravar(u.id)" />
          </div>
        </template>
      </div>
    </div>

    <div class="bloco">
      <div class="row items-center justify-between">
        <h2 class="subtitulo">Tabelas de domínio do PNCP</h2>
        <q-btn v-if="pode.editar.value" outline color="primary" icon="sym_r_sync" label="Atualizar do PNCP" :loading="atualizar.isPending.value" @click="atualizarTabelas" />
      </div>
      <p class="texto-secundario">Modalidades, amparos legais e demais códigos usados nos envios. Vieram com a instalação; atualize quando o PNCP mudar.</p>
      <q-list bordered separator class="rounded-borders">
        <q-expansion-item v-for="[t, codigos] in tabelas" :key="t" :label="`${nomes[t] ?? t} (${codigos.filter((c) => c.ativo).length})`" dense>
          <div class="q-pa-sm">
            <div v-for="c in codigos" :key="c.codigo" :class="{ inativo: !c.ativo }">{{ c.codigo }} · {{ c.nome }}</div>
          </div>
        </q-expansion-item>
      </q-list>
    </div>

    <div class="bloco">
      <div class="row items-center justify-between">
        <h2 class="subtitulo">Classes, grupos de serviço e PDMs</h2>
        <q-btn v-if="podeCatalogo.editar.value" outline color="primary" icon="sym_r_sync" label="Atualizar do Compras.gov.br" :loading="atualizarCatalogo.isPending.value || atualizarPdm.isPending.value" @click="carregarCatalogo" />
      </div>
      <p class="texto-secundario q-mb-none">
        O PNCP exige a classe (CATMAT) ou o grupo (CATSER) em cada item do PCA.
        {{
          catalogo.data.value?.length
            ? `${catalogo.data.value.filter((c) => c.tipo === 'MATERIAL').length} classes e ${catalogo.data.value.filter((c) => c.tipo === 'SERVICO').length} grupos carregados.`
            : 'Lista ainda não carregada: atualize para escolher a classe numa lista, em vez de digitar o código e o nome.'
        }}
        {{
          pdm.data.value?.total
            ? `${pdm.data.value.total.toLocaleString('pt-BR')} PDMs (padrões descritivos de material) para pesquisar no DFD e no PCA.`
            : 'PDMs ainda não carregados: atualize para pesquisar o código ao preencher o DFD.'
        }}
      </p>
      <p v-if="atualizarCatalogo.isPending.value || atualizarPdm.isPending.value" role="status" class="texto-secundario q-mt-sm q-mb-none">
        Buscando no Compras.gov.br. A lista de PDMs é grande e pode levar alguns minutos; não feche esta tela.
      </p>
    </div>

    <div class="bloco">
      <h2 class="subtitulo">Últimos envios</h2>
      <p v-if="!envios.data.value?.length" class="texto-secundario">Nenhum envio ainda.</p>
      <q-markup-table v-else flat bordered dense class="tabela-grp">
        <thead>
          <tr><ThOrdenavel :ordenacao="ordenacao" chave="quando">Quando</ThOrdenavel><ThOrdenavel :ordenacao="ordenacao" chave="oque">O quê</ThOrdenavel><ThOrdenavel :ordenacao="ordenacao" chave="ambiente">Ambiente</ThOrdenavel><ThOrdenavel :ordenacao="ordenacao" chave="resultado">Resultado</ThOrdenavel><ThOrdenavel :ordenacao="ordenacao" chave="por">Por</ThOrdenavel></tr>
        </thead>
        <tbody>
          <tr v-for="e in enviosRecentes" :key="e.id">
            <td>{{ formatarData(e.enviadoEm.slice(0, 10)) }} {{ e.enviadoEm.slice(11, 16) }}</td>
            <td>
              <router-link v-if="e.processoId" :to="`/licitacoes/processos/${e.processoId}?aba=pncp`">{{ e.operacao }}</router-link>
              <router-link v-else-if="e.pcaId" :to="`/pca/planos/${e.pcaId}`">{{ e.operacao }}</router-link>
              <span v-else>{{ e.operacao }}</span>
            </td>
            <td>{{ e.ambiente === 'PRODUCAO' ? 'Produção' : 'Treinamento' }}</td>
            <td :class="e.sucesso || (e.situacao === 'ENVIANDO' && !e.aConferir) ? '' : 'texto-alerta'">{{ textoEnvio(e) }}</td>
            <td>{{ e.enviadoPor }}</td>
          </tr>
        </tbody>
      </q-markup-table>
    </div>
  </section>
</template>

<style scoped>
.situacao { padding: 0.75rem 1rem; border-radius: 8px; border-left: 4px solid var(--grp-interface); display: flex; flex-direction: column; gap: 0.25rem; }
.bloco { border: 1px solid var(--grp-interface); border-radius: 8px; padding: 1rem; }
.subtitulo { font-size: 1.1rem; font-weight: 600; margin: 0 0 0.5rem; color: var(--q-primary); }
.inativo { opacity: 0.5; text-decoration: line-through; }
</style>

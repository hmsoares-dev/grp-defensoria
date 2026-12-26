<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { cnpjValido } from '../contratos/contratos'
import { useAcesso } from '../inicio/usuario'
import { formatarData } from '../receita/formato'
import { type DadosEmpresa, type Empresa, type Servico, SERVICOS, useEmpresasFrota, useSalvarEmpresa } from './frota'

/** Frota › Empresas contratadas: locadora, aplicativo, cartão combustível e oficinas. */
/** Cadastros do DIM: exigem acesso completo à Frota. */
const podeEditar = useAcesso('frota').completo
const lista = useEmpresasFrota()
const salvar = useSalvarEmpresa()
const opcoesServico = (Object.keys(SERVICOS) as Servico[]).map((s) => ({ value: s, label: SERVICOS[s].rotulo }))

const dialogo = ref(false)
const editando = ref<number | null>(null)
const editandoVersao = ref<string | null>(null)
const vazio = (): DadosEmpresa => ({ servico: 'LOCACAO', nome: '', cnpj: null, numeroContrato: null, vigenciaFim: null, ativa: true })
const form = ref<DadosEmpresa>(vazio())
const erro = ref<string | null>(null)

function abrir(e: Empresa | null) {
  editando.value = e?.id ?? null
  editandoVersao.value = e?.versao ?? null
  form.value = e
    ? { servico: e.servico, nome: e.nome, cnpj: e.cnpj, numeroContrato: e.numeroContrato, vigenciaFim: e.vigenciaFim, ativa: e.ativa }
    : vazio()
  erro.value = null
  dialogo.value = true
}

async function gravar() {
  erro.value = null
  if (form.value.cnpj && !cnpjValido(form.value.cnpj)) return void (erro.value = 'CNPJ inválido.')
  try {
    await salvar.mutateAsync({ id: editando.value, versao: editandoVersao.value, dados: { ...form.value, vigenciaFim: form.value.vigenciaFim || null } })
    dialogo.value = false
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

const { linhas: empresas, ordenacao } = useOrdenacao(() => lista.data.value, {
  servico: (e) => SERVICOS[e.servico].rotulo,
  empresa: (e) => e.nome,
  cnpj: (e) => e.cnpj,
  contrato: (e) => e.numeroContrato,
  vigencia: (e) => e.vigenciaFim,
  situacao: (e) => (e.ativa ? 'Ativa' : 'Inativa'),
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Frota</p>
        <h1 class="titulo-pagina">Empresas contratadas</h1>
        <p class="texto-secundario q-my-none">A empresa ativa de cada serviço já vem preenchida nos atestados.</p>
      </div>
      <q-btn v-if="podeEditar" unelevated color="primary" no-caps icon="sym_r_add" label="Nova empresa" @click="abrir(null)" />
    </header>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="!lista.data.value?.length" class="vazio">Nenhuma empresa cadastrada.</p>
    <q-markup-table v-else flat bordered dense class="tabela-grp">
      <thead>
        <tr>
          <ThOrdenavel :ordenacao="ordenacao" chave="servico">Serviço</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="empresa">Empresa</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="cnpj">CNPJ</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="contrato">Contrato</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="vigencia">Vigência até</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="situacao">Situação</ThOrdenavel>
          <th></th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="e in empresas" :key="e.id">
          <td><q-icon :name="SERVICOS[e.servico].icone" class="icone-interface" /> {{ SERVICOS[e.servico].rotulo }}</td>
          <td><strong>{{ e.nome }}</strong></td>
          <td class="codigo">{{ e.cnpj ?? '—' }}</td>
          <td>{{ e.numeroContrato ?? '—' }}</td>
          <td>{{ e.vigenciaFim ? formatarData(e.vigenciaFim) : '—' }}</td>
          <td><q-badge :color="e.ativa ? 'primary' : 'grey-7'" :label="e.ativa ? 'Ativa' : 'Inativa'" /></td>
          <td class="text-right"><q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_edit" label="Editar" @click="abrir(e)" /></td>
        </tr>
      </tbody>
    </q-markup-table>

    <q-dialog v-model="dialogo">
      <q-card class="dialogo">
        <q-card-section><h2 class="titulo-dialogo">{{ editando ? 'Editar empresa' : 'Nova empresa' }}</h2></q-card-section>
        <q-card-section class="q-pt-none">
          <div class="row q-col-gutter-md">
            <q-select v-model="form.servico" class="col-12" :options="opcoesServico" emit-value map-options label="Serviço *" outlined dense />
            <q-input v-model="form.nome" class="col-12" label="Nome da empresa *" maxlength="200" outlined dense />
            <q-input v-model="form.cnpj" class="col-12 col-sm-6" label="CNPJ" mask="XX.XXX.XXX/XXXX-##" outlined dense />
            <q-input v-model="form.numeroContrato" class="col-12 col-sm-6" label="Nº do contrato" maxlength="30" outlined dense />
            <q-input v-model="form.vigenciaFim" class="col-12 col-sm-6" type="date" stack-label label="Vigência até" outlined dense />
            <div class="col-12 col-sm-6 row items-center"><q-toggle v-model="form.ativa" color="primary" label="Empresa ativa" /></div>
          </div>
          <p v-if="erro" role="alert" class="aviso aviso--alerta q-mt-md"><q-icon name="sym_r_error" />{{ erro }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" no-caps label="Cancelar" @click="dialogo = false" />
          <q-btn unelevated color="primary" no-caps label="Salvar" :loading="salvar.isPending.value" @click="gravar" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.dialogo { width: 560px; max-width: 95vw; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>

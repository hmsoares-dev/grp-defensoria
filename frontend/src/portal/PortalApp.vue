<script setup lang="ts">
import { watch } from 'vue'
import { useRouter } from 'vue-router'
import { formatarDocumento } from '../componentes/documento'
import { sair, sessao } from './portal'

const router = useRouter()
// a sessão pode terminar no meio do uso, por falta de uso ou porque o acesso foi retirado
watch(sessao, (s, antes) => {
  if (!s && antes) void router.push({ name: 'entrar' })
})
</script>

<template>
  <q-layout view="hHh lpR fff">
    <q-header class="cabecalho">
      <q-toolbar class="cabecalho__linha">
        <div class="cabecalho__marca">
          <span class="cabecalho__nome">Portal do fornecedor</span>
          <span class="cabecalho__orgao">Defensoria Pública do Estado de São Paulo</span>
        </div>
        <q-space />
        <template v-if="sessao">
          <div class="cabecalho__empresa gt-sm">
            <strong>{{ sessao.fornecedor }}</strong>
            <span>{{ formatarDocumento(sessao.documento) }}</span>
          </div>
          <q-btn flat round icon="sym_r_account_circle" aria-label="Minha conta" class="cabecalho__conta">
            <q-menu>
              <q-list class="conta">
                <q-item>
                  <q-item-section>
                    <q-item-label>{{ sessao.nome }}</q-item-label>
                    <q-item-label caption>{{ sessao.email }}</q-item-label>
                    <q-item-label caption>{{ sessao.fornecedor }}</q-item-label>
                  </q-item-section>
                </q-item>
                <q-separator />
                <q-item v-close-popup clickable to="/senha"><q-item-section>Trocar senha</q-item-section></q-item>
                <q-item v-close-popup clickable @click="sair"><q-item-section>Sair</q-item-section></q-item>
              </q-list>
            </q-menu>
          </q-btn>
        </template>
      </q-toolbar>
      <nav v-if="sessao" aria-label="Menu" class="abas">
        <router-link to="/" class="abas__item" exact-active-class="abas__item--ativo">Meus envios</router-link>
        <router-link to="/enviar" class="abas__item" exact-active-class="abas__item--ativo">Enviar documentos</router-link>
        <router-link v-if="sessao.pagamentosLiberados" to="/pagamentos" class="abas__item" exact-active-class="abas__item--ativo">
          Pagamentos
        </router-link>
      </nav>
    </q-header>
    <q-page-container>
      <q-page padding class="pagina"><router-view /></q-page>
    </q-page-container>
  </q-layout>
</template>

<style scoped>
.cabecalho { background: var(--grp-fundo); color: var(--grp-texto); border-bottom: 3px solid var(--grp-interface); }
.cabecalho__linha, .abas, .pagina { width: 100%; max-width: 1040px; margin: 0 auto; }
.cabecalho__marca { display: flex; flex-direction: column; line-height: 1.25; padding: 0.5rem 0; }
.cabecalho__nome { color: var(--grp-primario); font-weight: 800; font-size: 1.2rem; }
.cabecalho__orgao, .cabecalho__empresa span { color: var(--grp-texto-secundario); font-size: 0.8rem; }
.cabecalho__empresa { display: flex; flex-direction: column; text-align: right; line-height: 1.3; font-size: 0.9rem; }
.cabecalho__conta { color: var(--grp-primario); }
.conta { min-width: 240px; }
.abas { display: flex; gap: 0.25rem; padding: 0 0.75rem; overflow-x: auto; }
.abas__item { padding: 0.5rem 0.75rem; color: var(--grp-texto); text-decoration: none; border-bottom: 3px solid transparent; white-space: nowrap; }
.abas__item--ativo { color: var(--grp-primario); font-weight: 700; border-bottom-color: var(--grp-primario); }
</style>

<script setup lang="ts">
import { useQuasar } from 'quasar'
import { ErroApi } from '../api/cliente'
import { type Aparencia, useEscolherTema } from '../features/inicio/usuario'
import type { NomeTema } from '../tema/temas'

/** Escolha do tema das telas, no alto de todas elas. Fica guardada para o usuário, em qualquer computador. */
defineProps<{ aparencia: Aparencia }>()

const $q = useQuasar()
const escolher = useEscolherTema()

const DETALHES: Record<NomeTema, { icone: string; explicacao: string }> = {
  CLARO: { icone: 'sym_r_light_mode', explicacao: 'Fundo branco, padrão da Defensoria' },
  ESCURO: { icone: 'sym_r_dark_mode', explicacao: 'Fundo escuro, com menos brilho na tela' },
  ALTO_CONTRASTE: { icone: 'sym_r_contrast', explicacao: 'Fundo preto e cores fortes, para enxergar melhor' },
}

async function trocar(tema: NomeTema) {
  try {
    await escolher.mutateAsync(tema)
  } catch (e) {
    $q.notify({ message: e instanceof ErroApi ? e.message : 'Não foi possível guardar o tema.', color: 'negative' })
  }
}
</script>

<template>
  <q-btn v-if="aparencia.temas.length > 1" flat round dense icon="sym_r_contrast" class="seletor-tema" aria-label="Aparência" title="Aparência">
    <q-menu anchor="bottom right" self="top right">
      <q-list role="radiogroup" aria-label="Aparência" class="seletor-tema__lista">
        <q-item-label header class="texto-secundario">Aparência</q-item-label>
        <q-item v-for="t in aparencia.temas" :key="t.codigo" v-close-popup tag="label">
          <q-item-section avatar>
            <q-radio :model-value="aparencia.tema" :val="t.codigo" :aria-label="t.nome" color="primary" @update:model-value="trocar" />
          </q-item-section>
          <q-item-section>
            <q-item-label>{{ t.nome }}</q-item-label>
            <q-item-label class="texto-secundario seletor-tema__explicacao">{{ DETALHES[t.codigo].explicacao }}</q-item-label>
          </q-item-section>
          <q-item-section side><q-icon :name="DETALHES[t.codigo].icone" class="icone-interface" /></q-item-section>
        </q-item>
      </q-list>
    </q-menu>
  </q-btn>
</template>

<style scoped>
.seletor-tema { color: var(--grp-primario); margin-left: 0.5rem; flex: none; }
.seletor-tema__lista { min-width: 320px; }
.seletor-tema__explicacao { font-size: 0.8rem; }
</style>

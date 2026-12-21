import { nextTick, type Ref, useTemplateRef, watch } from 'vue'

/**
 * Leva a página até o aviso quando ele aparece: em lista comprida, quem clica numa linha lá embaixo
 * não veria a mensagem do topo. O elemento que envolve os avisos precisa ter ref="areaAvisos".
 */
export function useMostrarAviso(...mensagens: Ref<string | null>[]) {
  const area = useTemplateRef<HTMLElement>('areaAvisos')
  watch(mensagens, async (novas) => {
    if (!novas.some(Boolean)) return
    await nextTick()
    area.value?.scrollIntoView?.({ block: 'center' })
  })
}

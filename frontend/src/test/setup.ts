import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/vue'
import { afterEach } from 'vitest'

afterEach(() => cleanup())

// jsdom não implementa scrollTo, usado pelos menus do Quasar
Element.prototype.scrollTo = function () {}

// jsdom não tem ResizeObserver (usado pelo q-tabs do Quasar)
globalThis.ResizeObserver ??= class {
  observe() {}
  unobserve() {}
  disconnect() {}
} as unknown as typeof ResizeObserver

import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/vue'
import { afterEach } from 'vitest'

afterEach(() => cleanup())

// jsdom não implementa scrollTo, usado pelos menus do Quasar
Element.prototype.scrollTo = function () {}

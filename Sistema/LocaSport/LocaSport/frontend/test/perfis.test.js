import assert from 'node:assert/strict'
import { test } from 'node:test'
import { ehAdministrador, ehSuperAdmin } from '../src/auth.js'
import { consultaRelatorio } from '../src/paginacaoReservas.js'

test('painel aceita os dois perfis administrativos e reserva a gestão global', () => {
  for (const perfil of ['SuperAdmin', 'superadmin', 'Administrador', 'Cliente', undefined]) {
    const global = perfil?.toLowerCase() === 'superadmin'
    assert.equal(ehAdministrador({ perfil }), global || perfil === 'Administrador')
    assert.equal(ehSuperAdmin({ perfil }), global)
  }
})

test('filtro do responsável segue na paginação e no relatório completo', () => {
  const rotas = consultaRelatorio({ administrador: '9', arena: '11' }, 1, 0, false)
  for (const url of [rotas.completo, rotas.pagina]) {
    const params = new URL(url, 'https://local.invalid').searchParams
    assert.equal(params.get('administrador'), '9')
    assert.equal(params.get('arena'), '11')
  }
})

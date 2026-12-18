
// Funções de autenticação compartilhadas pelo front web.

export const API_URL = '/backend'
let usuarioAtual = null
let csrfPendente

export function limparAutenticacaoAntiga() {
  for (const tipo of ['localStorage', 'sessionStorage']) {
    try {
      for (const chave of ['token', 'usuario', 'locasport_token', 'locasport_usuario']) {
        window[tipo].removeItem(chave)
      }
    } catch {
      // O navegador pode bloquear o acesso ao armazenamento.
    }
  }
}

export async function requisicaoApi(caminho, opcoes = {}) {
  if (!caminho.startsWith('/') || caminho.startsWith('//') || caminho.includes('\\')) {
    throw new Error('Rota da API inválida.')
  }
  const rota = new URL(caminho.startsWith(API_URL + '/') ? caminho : API_URL + caminho, window.location.origin)
  if (!rota.pathname.startsWith(API_URL + '/')) throw new Error('Rota da API inválida.')
  const headers = new Headers(opcoes.headers)
  const metodo = (opcoes.method || 'GET').toUpperCase()
  if (!['GET', 'HEAD', 'OPTIONS'].includes(metodo)) {
    csrfPendente ??= fetch(API_URL + '/auth/csrf', { credentials: 'same-origin', cache: 'no-store' })
      .then(resposta => {
        if (!resposta.ok) throw new Error('Não foi possível iniciar a proteção da sessão.')
        return resposta.json()
      })
      .finally(() => { csrfPendente = undefined })
    headers.set('X-CSRF-TOKEN', (await csrfPendente).token)
  }
  return fetch(rota, { ...opcoes, headers, credentials: 'same-origin' })
}

export function apenasDigitos(valor) {
  return valor.replace(/\D/g, '')
}

export function formatarCpf(valor) {
  const digitos = apenasDigitos(valor).slice(0, 11)

  return digitos
    .replace(/(\d{3})(\d)/, '$1.$2')
    .replace(/(\d{3})(\d)/, '$1.$2')
    .replace(/(\d{3})(\d{1,2})$/, '$1-$2')
}

export function cpfValido(valor) {
  const cpf = apenasDigitos(valor)

  if (cpf.length !== 11 || /^(\d)\1{10}$/.test(cpf)) {
    return false
  }

  const calcularDigito = (base) => {
    let soma = 0
    for (let i = 0; i < base.length; i++) {
      soma += Number(base[i]) * (base.length + 1 - i)
    }
    const resto = (soma * 10) % 11
    return resto === 10 ? 0 : resto
  }

  const primeiro = calcularDigito(cpf.slice(0, 9))
  const segundo = calcularDigito(cpf.slice(0, 10))

  return primeiro === Number(cpf[9]) && segundo === Number(cpf[10])
}

function mensagemPorStatus(status, mensagemApi) {
  if (status === 400) return mensagemApi || 'Verifique o CPF e a senha informados.'
  if (status === 401) return 'CPF ou senha inválidos.'
  if (status === 423) return mensagemApi || 'Conta temporariamente bloqueada. Tente novamente mais tarde.'
  if (status === 429) return 'Muitas tentativas de login. Aguarde alguns minutos e tente novamente.'
  if (status >= 500) return 'O servidor está indisponível no momento. Tente novamente em instantes.'
  return mensagemApi || 'Não foi possível fazer login.'
}

async function consultarJson(caminho, opcoes = {}) {
  let resposta

  try {
    resposta = await requisicaoApi(caminho, {
      ...opcoes,
      headers: {
        'Content-Type': 'application/json'
      }
    })
  } catch (falha) {
    throw new Error('Não foi possível conectar ao servidor. Verifique sua internet.', { cause: falha })
  }

  const texto = await resposta.text()
  let dados
  try {
    dados = texto ? JSON.parse(texto) : null
  } catch {
    dados = texto
  }
  return { resposta, dados }
}

export async function login(cpf, senha) {
  const { resposta, dados } = await consultarJson('/auth/web/login', {
    method: 'POST',
    body: JSON.stringify({ cpf: apenasDigitos(cpf), senha })
  })

  if (!resposta.ok) {
    const mensagemApi = typeof dados === 'string' ? dados : dados?.mensagem || dados?.message || dados?.detail
    throw new Error(mensagemPorStatus(resposta.status, mensagemApi))
  }

  if (!dados || typeof dados !== 'object') throw new Error('Resposta de login inválida.')
  usuarioAtual = dados
  return { usuario: dados }
}

export async function recuperarSessao(signal) {
  const resposta = await requisicaoApi('/auth/me', { signal, cache: 'no-store' })
  if (resposta.status === 401) return null
  if (!resposta.ok) throw new Error('Não foi possível verificar sua sessão.')
  usuarioAtual = await resposta.json()
  return usuarioAtual
}

export async function encerrarSessao() {
  const resposta = await requisicaoApi('/auth/logout', { method: 'POST' })
  if (!resposta.ok && resposta.status !== 401) {
    throw new Error('Não foi possível encerrar todas as sessões. Tente novamente.')
  }
  usuarioAtual = null
  return resposta.ok
}

export function ehSuperAdmin(usuario) {
  return usuario?.perfil?.toLowerCase() === 'superadmin'
}

export function ehAdministrador(usuario) {
  return ehSuperAdmin(usuario) || usuario?.perfil?.toLowerCase() === 'administrador'
}

// ---------- Configurações da conta ----------

// Mesmas regras de senha do backend (UsuarioService.validarSenha).
export function validarNovaSenha(senha) {
  if (!senha || senha.length < 8) return 'A senha deve ter no mínimo 8 caracteres.'
  if (!/[A-Z]/.test(senha)) return 'A senha deve ter pelo menos uma letra maiúscula.'
  if (!/[a-z]/.test(senha)) return 'A senha deve ter pelo menos uma letra minúscula.'
  if (!/[0-9]/.test(senha)) return 'A senha deve ter pelo menos um número.'
  if (!/[^a-zA-Z0-9]/.test(senha)) return 'A senha deve ter pelo menos um caractere especial.'
  return ''
}

export function emailValido(email) {
  return /^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/.test(email)
}

export async function requisicaoConta(caminho, opcoes = {}) {
  const { resposta, dados } = await consultarJson(caminho, opcoes)

  if (!resposta.ok) {
    if (resposta.status === 401) {
      throw new Error('Sua sessão expirou. Saia e entre novamente.')
    }
    const mensagem = typeof dados === 'string' ? dados : dados?.detail || dados?.mensagem || dados?.message
    throw new Error(mensagem || `Erro ${resposta.status} ao salvar os dados.`)
  }

  return dados
}

export function buscarMinhaConta() {
  return requisicaoConta('/api/usuarios/me')
}

export function atualizarMinhaConta(dados) {
  return requisicaoConta('/api/usuarios/me', {
    method: 'PATCH',
    body: JSON.stringify(dados)
  })
}

export function cadastrarAdministrador(dados) {
  return requisicaoConta('/api/usuarios/administrador', {
    method: 'POST',
    body: JSON.stringify(dados)
  })
}

export function alterarMinhaSenha(dados) {
  return requisicaoConta('/auth/senha', {
    method: 'PUT',
    body: JSON.stringify(dados)
  })
}

// Atualiza o nome guardado na sessão, sem precisar logar de novo.
export function atualizarUsuarioSalvo(alteracoes) {
  usuarioAtual = { ...usuarioAtual, ...alteracoes }
  return usuarioAtual
}

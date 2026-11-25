// Funções de autenticação compartilhadas pelo front web.

export const API_URL =
  import.meta.env.VITE_API_URL ||
  'https://locasport-api-b8c2gagrd8hqhmc9.southafricanorth-01.azurewebsites.net'

const TEMPO_LIMITE_MS = 20000
const CHAVE_TOKEN = 'token'
const CHAVE_USUARIO = 'usuario'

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

export async function login(cpf, senha) {
  let resposta
  const controle = new AbortController()
  const limite = setTimeout(() => controle.abort(), TEMPO_LIMITE_MS)

  try {
    resposta = await fetch(`${API_URL}/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ cpf: apenasDigitos(cpf), senha }),
      signal: controle.signal
    })
  } catch (falha) {
    if (falha.name === 'AbortError') {
      throw new Error('O servidor demorou para responder. Tente novamente em instantes.', { cause: falha })
    }
    throw new Error('Não foi possível conectar ao servidor. Verifique sua internet.', { cause: falha })
  } finally {
    clearTimeout(limite)
  }

  const texto = await resposta.text()
  let dados
  try {
    dados = texto ? JSON.parse(texto) : {}
  } catch {
    dados = { mensagem: texto }
  }

  if (!resposta.ok) {
    const mensagemApi = dados.mensagem || dados.message || dados.detail
    throw new Error(mensagemPorStatus(resposta.status, mensagemApi))
  }

  const token = dados.accessToken || dados.token
  if (!token) {
    throw new Error('Resposta de login inválida do servidor.')
  }

  return {
    token,
    usuario: {
      id: dados.usuarioId,
      nome: dados.nome,
      perfil: dados.perfil,
      expiraEm: Date.now() + Number(dados.expiresIn || 0) * 1000
    }
  }
}

export function salvarSessao({ token, usuario }) {
  localStorage.setItem(CHAVE_TOKEN, token)
  localStorage.setItem(CHAVE_USUARIO, JSON.stringify(usuario))
}

export function obterUsuario() {
  try {
    return JSON.parse(localStorage.getItem(CHAVE_USUARIO)) || null
  } catch {
    return null
  }
}

export function sessaoValida() {
  const token = localStorage.getItem(CHAVE_TOKEN)
  const usuario = obterUsuario()

  if (!token || !usuario) {
    return false
  }

  if (usuario.expiraEm && Date.now() >= usuario.expiraEm) {
    encerrarSessao()
    return false
  }

  return true
}

export function encerrarSessao() {
  localStorage.removeItem(CHAVE_TOKEN)
  localStorage.removeItem(CHAVE_USUARIO)
}

export function ehAdministrador(usuario) {
  return usuario?.perfil?.toLowerCase() === 'administrador'
}

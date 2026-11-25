
// Autenticação do app mobile LocaSport.
import { Platform } from 'react-native';
import * as SecureStore from 'expo-secure-store';

export const API_URL =
  process.env.EXPO_PUBLIC_API_URL ||
  'https://locasport-api-b8c2gagrd8hqhmc9.southafricanorth-01.azurewebsites.net';

const TEMPO_LIMITE_MS = 20000;
const CHAVE_TOKEN = 'locasport_token';
const CHAVE_USUARIO = 'locasport_usuario';

// Armazenamento seguro no celular e localStorage para testes web.
const armazenamento = {
  async salvar(chave, valor) {
    if (Platform.OS === 'web') {
      return localStorage.setItem(chave, valor);
    }
    return SecureStore.setItemAsync(chave, valor);
  },

  async ler(chave) {
    if (Platform.OS === 'web') {
      return localStorage.getItem(chave);
    }
    return SecureStore.getItemAsync(chave);
  },

  async remover(chave) {
    if (Platform.OS === 'web') {
      return localStorage.removeItem(chave);
    }
    return SecureStore.deleteItemAsync(chave);
  },
};

export function apenasDigitos(valor) {
  return valor.replace(/\D/g, '');
}

export function formatarCpf(valor) {
  return apenasDigitos(valor)
    .slice(0, 11)
    .replace(/(\d{3})(\d)/, '$1.$2')
    .replace(/(\d{3})(\d)/, '$1.$2')
    .replace(/(\d{3})(\d{1,2})$/, '$1-$2');
}

export function cpfValido(valor) {
  const cpf = apenasDigitos(valor);

  if (cpf.length !== 11 || /^(\d)\1{10}$/.test(cpf)) {
    return false;
  }

  const calcularDigito = (base) => {
    let soma = 0;

    for (let i = 0; i < base.length; i++) {
      soma += Number(base[i]) * (base.length + 1 - i);
    }

    const resto = (soma * 10) % 11;
    return resto === 10 ? 0 : resto;
  };

  return (
    calcularDigito(cpf.slice(0, 9)) === Number(cpf[9]) &&
    calcularDigito(cpf.slice(0, 10)) === Number(cpf[10])
  );
}

function mensagemPorStatus(status, mensagemApi) {
  if (status === 400) {
    return mensagemApi || 'Verifique o CPF e a senha informados.';
  }

  if (status === 401) {
    return 'CPF ou senha inválidos.';
  }

  if (status === 423) {
    return mensagemApi || 'Conta temporariamente bloqueada. Tente novamente mais tarde.';
  }

  if (status === 429) {
    return 'Muitas tentativas de login. Aguarde alguns minutos e tente novamente.';
  }

  if (status >= 500) {
    return 'O servidor está indisponível no momento. Tente novamente em instantes.';
  }

  return mensagemApi || 'Não foi possível fazer login.';
}

async function interpretarResposta(resposta, valorPadrao = {}) {
  const texto = await resposta.text();

  let dados;

  try {
    dados = texto ? JSON.parse(texto) : valorPadrao;
  } catch {
    dados = { mensagem: texto };
  }

  return { texto, dados };
}

export async function login(cpf, senha) {
  const controle = new AbortController();
  const limite = setTimeout(() => controle.abort(), TEMPO_LIMITE_MS);

  let resposta;

  try {
    resposta = await fetch(`${API_URL}/auth/login`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({
        cpf: apenasDigitos(cpf),
        senha,
      }),
      signal: controle.signal,
    });
  } catch (falha) {
    if (falha.name === 'AbortError') {
      throw new Error('O servidor demorou para responder. Tente novamente em instantes.');
    }

    throw new Error('Não foi possível conectar ao servidor. Verifique sua internet.');
  } finally {
    clearTimeout(limite);
  }

  const { dados } = await interpretarResposta(resposta);

  if (!resposta.ok) {
    const mensagemApi =
      dados.mensagem || dados.message || dados.detail;

    throw new Error(mensagemPorStatus(resposta.status, mensagemApi));
  }

  const token = dados.accessToken || dados.token;

  if (dados.perfil?.toLowerCase() !== 'cliente') {
    throw new Error('O aplicativo é exclusivo para clientes.');
  }

  if (!token) {
    throw new Error('Resposta de login inválida do servidor.');
  }

  const usuario = {
    id: dados.usuarioId,
    nome: dados.nome,
    perfil: dados.perfil,
    expiraEm: Date.now() + Number(dados.expiresIn || 0) * 1000,
  };

  await armazenamento.salvar(CHAVE_TOKEN, token);
  await armazenamento.salvar(CHAVE_USUARIO, JSON.stringify(usuario));

  return usuario;
}

export async function cadastrarUsuario(dados) {
  const controle = new AbortController();
  const limite = setTimeout(() => controle.abort(), TEMPO_LIMITE_MS);

  let resposta;

  try {
    resposta = await fetch(`${API_URL}/api/usuarios`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({
        nome: dados.nome.trim(),
        email: dados.email.trim(),
        telefone: dados.telefone.trim(),
        cpf: apenasDigitos(dados.cpf),
        senha: dados.senha,
        confirmarSenha: dados.confirmarSenha,
      }),
      signal: controle.signal,
    });
  } catch (falha) {
    if (falha.name === 'AbortError') {
      throw new Error('O servidor demorou para responder. Tente novamente.');
    }

    throw new Error('Não foi possível conectar ao servidor. Verifique sua internet.');
  } finally {
    clearTimeout(limite);
  }

  const { dados: resultado } = await interpretarResposta(resposta);

  if (!resposta.ok) {
    throw new Error(
      resultado.mensagem ||
      resultado.message ||
      resultado.detail ||
      'Não foi possível realizar o cadastro.'
    );
  }

  return resultado;
}

export async function obterToken() {
  return armazenamento.ler(CHAVE_TOKEN);
}

// Consulta as quadras ativas de arenas ativas para o cliente autenticado.
export async function listarQuadrasDisponiveis() {
  const token = await obterToken();

  if (!token) {
    throw new Error('Sua sessão expirou. Faça login novamente.');
  }

  const controle = new AbortController();
  const limite = setTimeout(() => controle.abort(), TEMPO_LIMITE_MS);

  let resposta;

  try {
    resposta = await fetch(`${API_URL}/quadras/disponiveis`, {
      method: 'GET',
      headers: {
        Authorization: `Bearer ${token}`,
        Accept: 'application/json',
      },
      signal: controle.signal,
    });
  } catch (falha) {
    if (falha.name === 'AbortError') {
      throw new Error('O servidor demorou para responder. Tente novamente.');
    }

    throw new Error('Não foi possível conectar ao servidor. Verifique sua internet.');
  } finally {
    clearTimeout(limite);
  }

  const { texto, dados } = await interpretarResposta(resposta, []);

  if (!resposta.ok) {
    console.error('ERRO NA API DE QUADRAS:', {
      status: resposta.status,
      resposta: texto,
      dados,
    });

    if (resposta.status === 401) {
      throw new Error('Sua sessão expirou. Faça login novamente.');
    }

    if (resposta.status === 403) {
      throw new Error(
        dados.mensagem ||
        dados.message ||
        'Acesso permitido somente para clientes.'
      );
    }

    const mensagem =
      dados.mensagem ||
      dados.message ||
      dados.detail ||
      dados.error ||
      dados.title ||
      texto;

    throw new Error(
      `Erro ${resposta.status}: ${
        mensagem || 'Não foi possível carregar as quadras.'
      }`
    );
  }

  if (!Array.isArray(dados)) {
    throw new Error('O servidor retornou uma resposta inválida.');
  }

  return dados;
}

// Consulta os horários disponíveis de uma quadra para uma data e duração.
export async function consultarHorariosDisponiveis(
  quadraId,
  data,
  duracaoHoras
) {
  if (!quadraId) {
    throw new Error('Não foi possível identificar a quadra selecionada.');
  }

  if (!data || !Number.isInteger(duracaoHoras) || duracaoHoras < 1) {
    throw new Error('Informe uma data e uma duração válidas.');
  }

  const token = await obterToken();

  if (!token) {
    throw new Error('Sua sessão expirou. Faça login novamente.');
  }

  const parametros = new URLSearchParams({
    quadraId: String(quadraId),
    data,
    duracaoHoras: String(duracaoHoras),
  });

  const controle = new AbortController();
  const limite = setTimeout(() => controle.abort(), TEMPO_LIMITE_MS);

  let resposta;

  try {
    resposta = await fetch(
      `${API_URL}/reservas/horarios-disponiveis?${parametros.toString()}`,
      {
        method: 'GET',
        headers: {
          Authorization: `Bearer ${token}`,
          Accept: 'application/json',
        },
        signal: controle.signal,
      }
    );
  } catch (falha) {
    if (falha.name === 'AbortError') {
      throw new Error('A consulta demorou para responder. Tente novamente.');
    }

    throw new Error('Não foi possível conectar ao servidor. Verifique sua internet.');
  } finally {
    clearTimeout(limite);
  }

  const { texto, dados } = await interpretarResposta(resposta, []);

  if (!resposta.ok) {
    console.error('ERRO NA CONSULTA DE HORÁRIOS:', {
      status: resposta.status,
      resposta: texto,
      dados,
    });

    if (resposta.status === 401) {
      throw new Error('Sua sessão expirou. Faça login novamente.');
    }

    throw new Error(
      dados.mensagem ||
      dados.message ||
      dados.detail ||
      dados.error ||
      `Não foi possível consultar os horários. Erro ${resposta.status}.`
    );
  }

  if (!Array.isArray(dados)) {
    throw new Error('O servidor retornou uma lista de horários inválida.');
  }

  return dados;
}

// Recupera o usuário logado, se houver sessão válida.
export async function carregarSessao() {
  try {
    const token = await armazenamento.ler(CHAVE_TOKEN);
    const usuario = JSON.parse(await armazenamento.ler(CHAVE_USUARIO));

    if (!token || !usuario) {
      return null;
    }

    if (usuario.expiraEm && Date.now() >= usuario.expiraEm) {
      await encerrarSessao();
      return null;
    }

    if (usuario.perfil?.toLowerCase() !== 'cliente') {
      await encerrarSessao();
      return null;
    }

    return usuario;
  } catch {
    return null;
  }
}

export async function encerrarSessao() {
  await armazenamento.remover(CHAVE_TOKEN);
  await armazenamento.remover(CHAVE_USUARIO);
}

export function ehAdministrador(usuario) {
  return usuario?.perfil?.toLowerCase() === 'administrador';
}

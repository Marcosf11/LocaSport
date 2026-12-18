
// Autenticação e comunicação com a API do app mobile LocaSport.

import { Platform } from 'react-native';
import * as SecureStore from 'expo-secure-store';

export const API_URL =
  process.env.EXPO_PUBLIC_API_URL ||
  'https://locasport-api-b8c2gagrd8hqhmc9.southafricanorth-01.azurewebsites.net';

const TEMPO_LIMITE_MS = 20000;
const CHAVE_TOKEN = 'locasport_token';
const CHAVE_USUARIO = 'locasport_usuario';

// No navegador, a sessão existe somente enquanto a página estiver aberta.
const sessaoWeb = new Map();
if (Platform.OS === 'web') {
  for (const tipo of ['localStorage', 'sessionStorage']) {
    try {
      globalThis[tipo].removeItem(CHAVE_TOKEN);
      globalThis[tipo].removeItem(CHAVE_USUARIO);
    } catch {
      // O armazenamento pode estar indisponível.
    }
  }
}

const armazenamento = {
  async salvar(chave, valor) {
    if (Platform.OS === 'web') {
      sessaoWeb.set(chave, valor);
      return;
    }
    return SecureStore.setItemAsync(chave, valor);
  },

  async ler(chave) {
    if (Platform.OS === 'web') {
      return sessaoWeb.get(chave);
    }
    return SecureStore.getItemAsync(chave);
  },

  async remover(chave) {
    if (Platform.OS === 'web') {
      sessaoWeb.delete(chave);
      return;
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

// Executa uma requisição autenticada à API.
export async function requisicaoAutenticada(caminho, metodo, corpo) {
  const token = await obterToken();

  if (!token) {
    throw new Error('Sua sessão expirou. Faça login novamente.');
  }

  const controle = new AbortController();
  const limite = setTimeout(() => controle.abort(), TEMPO_LIMITE_MS);

  let resposta;

  try {
    resposta = await fetch(`${API_URL}${caminho}`, {
      method: metodo,
      headers: {
        Authorization: `Bearer ${token}`,
        Accept: 'application/json',
        ...(corpo !== undefined
          ? { 'Content-Type': 'application/json' }
          : {}),
      },
      ...(corpo !== undefined
        ? { body: JSON.stringify(corpo) }
        : {}),
      signal: controle.signal,
    });
  } catch (falha) {
    if (falha.name === 'AbortError') {
      throw new Error('O servidor demorou para responder. Tente novamente.');
    }

    throw new Error(
      'Não foi possível conectar ao servidor. Verifique sua internet.'
    );
  } finally {
    clearTimeout(limite);
  }

  const { texto, dados } = await interpretarResposta(resposta);

  if (!resposta.ok) {
    if (resposta.status === 401) {
      throw new Error('Sua sessão expirou. Faça login novamente.');
    }

    const mensagem =
      dados.mensagem ||
      dados.message ||
      dados.detail ||
      dados.error ||
      dados.title ||
      texto;

    throw new Error(
      mensagem || `Não foi possível concluir a operação. Erro ${resposta.status}.`
    );
  }

  return dados;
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
  const dados = await requisicaoAutenticada(
    '/quadras/disponiveis',
    'GET'
  );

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

  const parametros = new URLSearchParams({
    quadraId: String(quadraId),
    data,
    duracaoHoras: String(duracaoHoras),
  });

  const dados = await requisicaoAutenticada(
    `/reservas/horarios-disponiveis?${parametros.toString()}`,
    'GET'
  );

  if (!Array.isArray(dados)) {
    throw new Error('O servidor retornou uma lista de horários inválida.');
  }

  return dados;
}

// Consulta o orçamento da reserva sem criar reserva ou pagamento.
// O backend calcula o valor da locação e aplica a taxa da quadra
// ou, quando não houver taxa própria, a taxa padrão da arena.
export async function calcularOrcamentoPagamento(dadosReserva) {
  if (!dadosReserva || typeof dadosReserva !== 'object') {
    throw new Error('Os dados da reserva são inválidos.');
  }

  if (
    !dadosReserva.quadra?.id ||
    !dadosReserva.data ||
    !dadosReserva.Hora_Inicio ||
    !dadosReserva.Hora_Fim
  ) {
    throw new Error('Informe a quadra, a data e o horário da reserva.');
  }

  const dados = await requisicaoAutenticada(
    '/api/pagamentos/orcamento',
    'POST',
    dadosReserva
  );

  const camposObrigatorios = [
    'valorTotal',
    'percentualTaxa',
    'valorTaxa',
    'valorRestante',
  ];

  const respostaValida =
    dados &&
    camposObrigatorios.every(
      (campo) =>
        dados[campo] !== undefined &&
        dados[campo] !== null &&
        Number.isFinite(Number(dados[campo]))
    );

  if (!respostaValida) {
    console.error('RESPOSTA INVÁLIDA DO ORÇAMENTO:', dados);
    throw new Error('O servidor retornou valores de orçamento inválidos.');
  }

  return {
    valorTotal: Number(dados.valorTotal),
    percentualTaxa: Number(dados.percentualTaxa),
    valorTaxa: Number(dados.valorTaxa),
    valorRestante: Number(dados.valorRestante),
  };
}

// Cria uma reserva para o cliente autenticado.
// O backend calcula o valor da locação e controla o status e a expiração.
export async function criarReserva(dadosReserva, taxaEsperada) {
  if (!dadosReserva || typeof dadosReserva !== 'object') {
    throw new Error('Os dados da reserva são inválidos.');
  }

  if (
    !dadosReserva.quadra?.id ||
    !dadosReserva.data ||
    !dadosReserva.Hora_Inicio ||
    !dadosReserva.Hora_Fim
  ) {
    throw new Error('Informe a quadra, a data e o horário da reserva.');
  }

  return requisicaoAutenticada(
    taxaEsperada == null ? '/reservas' : '/reservas?taxaEsperada=' + encodeURIComponent(taxaEsperada),
    'POST',
    dadosReserva
  );
}

// Solicita a criação do pagamento para uma reserva.
// O backend é responsável por calcular a taxa e iniciar a cobrança.
export async function criarPagamento(dadosPagamento) {
  if (!dadosPagamento || typeof dadosPagamento !== 'object') {
    throw new Error('Os dados do pagamento são inválidos.');
  }

  if (!dadosPagamento.reserva?.id) {
    throw new Error('Não foi possível identificar a reserva para pagamento.');
  }

  return requisicaoAutenticada(
    '/api/pagamentos',
    'POST',
    dadosPagamento
  );
}

// Recupera o usuário logado, se houver sessão válida.
export async function carregarSessao() {
  try {
    const token = await armazenamento.ler(CHAVE_TOKEN);
    const usuarioSalvo = await armazenamento.ler(CHAVE_USUARIO);

    if (!token || !usuarioSalvo) {
      return null;
    }

    const usuario = JSON.parse(usuarioSalvo);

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

// ---------- Status do pagamento Pix ----------

// Pede ao backend para consultar a Order no Mercado Pago e atualizar o banco.
// Funciona mesmo se o webhook não chegar.
export function verificarPagamentoMercadoPago(orderId) {
  return requisicaoAutenticada(
    `/api/pagamentos/mercado-pago/${encodeURIComponent(orderId)}/processar`,
    'POST'
  );
}

export const verificarPagamentoPix = verificarPagamentoMercadoPago;

export function iniciarCheckoutCartao(reservaId, metodoPagamento) {
  return requisicaoAutenticada('/api/pagamentos/cartao', 'POST', { reservaId, metodoPagamento });
}

export function consultarCheckoutCartao(reservaId) {
  return requisicaoAutenticada(`/api/pagamentos/reservas/${encodeURIComponent(reservaId)}/cartao`, 'GET');
}

// ---------- Configurações da conta ----------

// Mesmas regras de senha do backend (UsuarioService.validarSenha).
export function validarNovaSenha(senha) {
  if (!senha || senha.length < 8) return 'A senha deve ter no mínimo 8 caracteres.';
  if (!/[A-Z]/.test(senha)) return 'A senha deve ter pelo menos uma letra maiúscula.';
  if (!/[a-z]/.test(senha)) return 'A senha deve ter pelo menos uma letra minúscula.';
  if (!/[0-9]/.test(senha)) return 'A senha deve ter pelo menos um número.';
  if (!/[^a-zA-Z0-9]/.test(senha)) return 'A senha deve ter pelo menos um caractere especial.';
  return '';
}

export function emailValido(email) {
  return /^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/.test(email);
}

export function buscarMinhaConta() {
  return requisicaoAutenticada('/api/usuarios/me', 'GET');
}

export function atualizarMinhaConta(dados) {
  return requisicaoAutenticada('/api/usuarios/me', 'PATCH', dados);
}

export function alterarMinhaSenha(dados) {
  return requisicaoAutenticada('/auth/senha', 'PUT', dados);
}

// Atualiza o nome guardado na sessão, sem precisar logar de novo.
export async function atualizarUsuarioSalvo(alteracoes) {
  const usuario = {
    ...JSON.parse((await armazenamento.ler(CHAVE_USUARIO)) || '{}'),
    ...alteracoes,
  };
  await armazenamento.salvar(CHAVE_USUARIO, JSON.stringify(usuario));
  return usuario;
}

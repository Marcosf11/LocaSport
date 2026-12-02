export function formatarTelefone(valor) {
  const digitos = valor.replace(/\D/g, '').slice(0, 11);
  if (!digitos) return '';
  if (digitos.length <= 2) return '(' + digitos;
  const corte = digitos.length === 11 ? 7 : 6;
  const inicio = '(' + digitos.slice(0, 2) + ') ' + digitos.slice(2, corte);
  return digitos.length > corte ? inicio + '-' + digitos.slice(corte) : inicio;
}

export function telefoneValido(valor) {
  return !valor || /^[1-9][0-9](?:[2-5][0-9]{7}|9[0-9]{8})$/.test(valor.replace(/\D/g, '')) && /^[0-9() -]+$/.test(valor);
}

export function dadosPessoais(conta) {
  const telefone = conta.telefone ?? '';
  return {
    nome: conta.nome ?? '',
    email: conta.email ?? '',
    telefone: telefoneValido(telefone) ? formatarTelefone(telefone) : telefone,
  };
}

export function iniciais(nome) {
  const partes = nome?.trim().split(/\s+/).filter(Boolean) ?? [];
  if (partes.length === 0) return '';
  const primeira = Array.from(partes[0])[0];
  const ultima = partes.length > 1 ? Array.from(partes.at(-1))[0] : '';
  return (primeira + ultima).toUpperCase();
}

export function senhaDentroDoLimite(senha) {
  let bytes = 0;
  for (const caractere of senha) {
    const codigo = caractere.codePointAt(0);
    if (codigo <= 0x7f) bytes += 1;
    else if (codigo <= 0x7ff) bytes += 2;
    else if (codigo <= 0xffff) bytes += 3;
    else bytes += 4;
  }
  return bytes <= 72;
}

export function requisitosSenha(senha) {
  return [
    ['Pelo menos 8 caracteres', senha.length >= 8],
    ['Uma letra maiúscula', /[A-Z]/.test(senha)],
    ['Uma letra minúscula', /[a-z]/.test(senha)],
    ['Um número', /[0-9]/.test(senha)],
    ['Um caractere especial', /[^a-zA-Z0-9]/.test(senha)],
  ];
}

export function alteracoesPessoais(dados, original) {
  return Object.fromEntries(Object.entries(dados)
    .filter(([campo, valor]) => valor.trim() !== original[campo].trim())
    .map(([campo, valor]) => [campo, valor.trim()]));
}

export function controleCopia(publicar) {
  let ativo = true;
  let ocupado = false;
  let timer;

  return {
    async copiar(escrever) {
      if (!ativo || ocupado) return;
      ocupado = true;
      clearTimeout(timer);
      publicar('');
      let copiado = false;
      try {
        copiado = await escrever();
      } catch {
        // A área de transferência pode estar indisponível.
      } finally {
        ocupado = false;
      }
      if (!ativo) return;
      publicar(copiado ? 'copiado' : 'erro');
      if (copiado) timer = setTimeout(() => publicar(''), 2000);
    },
    parar() {
      ativo = false;
      clearTimeout(timer);
    },
  };
}

// A próxima consulta só é agendada depois de terminar a anterior.
export function acompanharPix(app, consultar, imediato = false) {
  let ativo = true;
  let visivel = !app.currentState || app.currentState === 'active';
  let ocupado = false;
  let finalizado = false;
  let timer;
  const podeConsultar = () => ativo && visivel && !finalizado;

  async function atualizar() {
    if (!podeConsultar() || ocupado) return;
    clearTimeout(timer);
    ocupado = true;
    try {
      finalizado = await consultar(podeConsultar);
    } finally {
      ocupado = false;
      if (podeConsultar()) timer = setTimeout(atualizar, 5000);
    }
  }

  const assinatura = app.addEventListener('change', estado => {
    visivel = estado === 'active';
    clearTimeout(timer);
    if (visivel) atualizar();
  });
  if (imediato) atualizar();
  else if (visivel) timer = setTimeout(atualizar, 5000);
  return () => {
    ativo = false;
    clearTimeout(timer);
    assinatura.remove();
  };
}

import Ionicons from '@expo/vector-icons/Ionicons';
import { useCallback, useContext, useRef, useState } from 'react';
import { Pressable, RefreshControl, ScrollView, Text, TextInput, View } from 'react-native';
import { router } from 'expo-router';
import { requisicaoAutenticada } from '../auth';
import { dataBrasileira, moeda, normalizar, useConsulta } from '../cliente';
import { dataHoraReserva, NotificacoesContexto } from '../notificacoes';
import { apresentarReserva, horarioReserva, nomePagamento, useAtualizarReservas, useHorarioArena } from '../reservasCliente';
import { cores } from '../tema';
import CancelarReservaModal, { consultarCancelamento } from './CancelarReservaModal';
import CartaoReservaModal from './CartaoReservaModal';
import { Acao, Estado } from './Cliente';
import base from './Cliente.styles';
import PixReservaModal from './PixReservaModal';
import { CampoReserva, SecaoReserva, StatusReserva } from './ReservaVisual';
import styles from './ReservasCliente.styles';

const valor = numero => numero == null ? null : moeda.format(numero);
const dataHora = data => data ? dataHoraReserva(data) : null;
const percentual = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 4 });

function InformacoesReserva({ dados }) {
  return <SecaoReserva titulo="Informações da reserva" icone="calendar-outline">
    <Text style={styles.arena}>{dados.arena || 'Arena indisponível'}</Text>
    <CampoReserva titulo="Quadra">{dados.quadra || 'Quadra indisponível'}</CampoReserva>
    <CampoReserva titulo="Modalidade">{dados.modalidade}</CampoReserva>
    <CampoReserva titulo="Endereço">{dados.enderecoArena}</CampoReserva>
    <View style={styles.grade}>
      <CampoReserva titulo="Data">{dataBrasileira(dados.data) || 'Data indisponível'}</CampoReserva>
      <CampoReserva titulo="Horário">{horarioReserva(dados.inicio, dados.fim)}</CampoReserva>
      <CampoReserva titulo="Duração">{dados.duracao == null ? null : `${dados.duracao} min`}</CampoReserva>
    </View>
    <CampoReserva titulo="Reserva criada em">{dataHora(dados.criadaEm) || dataBrasileira(dados.dataCriacao)}</CampoReserva>
  </SecaoReserva>;
}

function ResumoFinanceiro({ dados, aba }) {
  const temRestante = aba !== 'Histórico' && Number(dados.valorRestante) > 0;
  return <SecaoReserva titulo="Resumo financeiro" icone="receipt-outline">
    <CampoReserva titulo="Valor total da reserva">{valor(dados.valorTotal) || 'Valor indisponível'}</CampoReserva>
    <View style={styles.grade}>
      <CampoReserva titulo="Taxa de reserva">{valor(dados.valorTaxa)}</CampoReserva>
      <CampoReserva titulo="Percentual da taxa">
        {dados.percentualTaxa == null ? null : `${percentual.format(dados.percentualTaxa)}%`}
      </CampoReserva>
    </View>
    {temRestante && <View style={styles.restante}>
      <Text style={styles.rotulo}>Restante a pagar diretamente na arena</Text>
      <Text style={styles.valorDestaque}>{valor(dados.valorRestante)}</Text>
    </View>}
  </SecaoReserva>;
}

function DadosPagamento({ dados }) {
  const metodo = nomePagamento(dados.formaPagamento);
  const icone = metodo === 'Pix' ? 'qr-code-outline' : metodo.startsWith('Cartão') ? 'card-outline' : 'wallet-outline';
  return <SecaoReserva titulo="Pagamento" icone={icone}>
    <CampoReserva titulo="Método">{metodo || 'Método indisponível'}</CampoReserva>
    <StatusReserva>{dados.statusPagamento || 'Status indisponível'}</StatusReserva>
    <View style={styles.grade}>
      <CampoReserva titulo="Valor pago pelo aplicativo">{valor(dados.valorPago)}</CampoReserva>
      <CampoReserva titulo="Pagamento confirmado em">{dataHora(dados.confirmacaoPagamento)}</CampoReserva>
    </View>
    <CampoReserva titulo="Parcelamento">{dados.parcelas ? `${dados.parcelas}x` : null}</CampoReserva>
  </SecaoReserva>;
}

function Cancelamento({ dados, previa, rotulo }) {
  const { direitoEstorno, statusEstorno, valorEstornado, valorEstornoPendente } = dados;
  const encerrado = rotulo === 'Cancelada' || rotulo === 'Expirada';
  const estorno = normalizar(statusEstorno);
  const direito = direitoEstorno == null ? null : Boolean(Number(direitoEstorno));
  let politica;
  if (encerrado) {
    politica = rotulo === 'Expirada' ? 'O prazo de pagamento desta reserva expirou.' : 'Esta reserva foi cancelada.';
  } else if (previa.dados?.permitido) {
    politica = 'O cancelamento pode ser feito antes do início. A taxa pode ser devolvida com antecedência mínima de 24 horas.';
  } else if (previa.dados) {
    politica = 'O cancelamento pelo aplicativo está indisponível para esta reserva.';
  }

  let elegibilidade;
  if (encerrado && direito != null) {
    elegibilidade = Number(dados.valorPago) > 0
      ? (direito ? 'Com direito ao estorno.' : 'Sem direito ao estorno.')
      : 'Nenhum pagamento confirmado para estornar.';
  } else if (!encerrado && previa.dados?.permitido) {
    elegibilidade = Number(previa.dados.valorPago) > 0
      ? (previa.dados.direitoEstorno ? 'Cancelando agora, você tem direito à devolução da taxa paga.'
        : 'Cancelando agora, a taxa paga será retida.')
      : 'Nenhum pagamento confirmado para estornar.';
  }

  return <SecaoReserva titulo="Cancelamento e estorno" icone="shield-checkmark-outline">
    {!!politica && <Text style={base.texto}>{politica}</Text>}
    {!!elegibilidade && <Text style={base.secundario}>{elegibilidade}</Text>}
    <CampoReserva titulo="Motivo">{dados.motivo}</CampoReserva>
    <CampoReserva titulo={rotulo === 'Expirada' ? 'Expirada em' : 'Cancelada em'}>{dataHora(dados.canceladaEm)}</CampoReserva>
    {estorno === 'solicitado' && <>
      <StatusReserva tom="pendente">Estorno pendente</StatusReserva>
      <CampoReserva titulo="Valor do estorno pendente">{valor(valorEstornoPendente)}</CampoReserva>
    </>}
    {estorno === 'confirmado' && <StatusReserva tom="processado">Estorno processado</StatusReserva>}
    {(estorno === 'confirmado' || estorno === 'solicitado') && Number(valorEstornado) > 0 && <>
      <CampoReserva titulo="Valor estornado">{valor(valorEstornado)}</CampoReserva>
      <CampoReserva titulo="Estorno confirmado em">{dataHora(dados.dataEstorno)}</CampoReserva>
    </>}
    {estorno === 'sem estorno' && <StatusReserva>Estorno não aplicável</StatusReserva>}
    <CampoReserva titulo="Taxa retida">{Number(dados.valorRetido) > 0 ? valor(dados.valorRetido) : null}</CampoReserva>
    {!encerrado && (previa.carregando || previa.erro) &&
      <Estado carregando={previa.carregando && !previa.dados} erro={previa.erro} carregar={previa.carregar} />}
  </SecaoReserva>;
}

function Avaliacao({ id, fechar, concluida }) {
  const [nota, setNota] = useState(0);
  const [comentario, setComentario] = useState('');
  const [erro, setErro] = useState('');
  const [enviando, setEnviando] = useState(false);
  const envio = useRef(false);

  async function salvar() {
    if (!nota || envio.current) return;
    envio.current = true;
    setEnviando(true);
    setErro('');
    try {
      await requisicaoAutenticada(`/api/cliente/reservas/${id}/avaliacao`, 'PUT', { nota, comentario: comentario.trim() });
      concluida();
    } catch (falha) {
      setErro(falha.message);
      setEnviando(false);
    } finally {
      envio.current = false;
    }
  }

  return <View style={styles.acaoGrupo}>
    <Text style={base.texto}>Nota da quadra</Text>
    <View style={base.linha}>
      {[1, 2, 3, 4, 5].map(n => <Acao key={n} titulo={String(n)} icone="star-outline"
        ativo={nota === n} disabled={enviando} onPress={() => setNota(n)} />)}
    </View>
    <TextInput accessibilityLabel="Comentário opcional" placeholder="Comentário opcional"
      placeholderTextColor={cores.textoSecundario} multiline maxLength={255} editable={!enviando}
      value={comentario} onChangeText={setComentario} style={[base.campo, base.comentario]} />
    {!!erro && <Text accessibilityLiveRegion="polite" style={base.erro}>{erro}</Text>}
    <Acao titulo={enviando ? 'Salvando…' : 'Salvar avaliação'} destaque disabled={enviando || !nota} onPress={salvar} />
    <Acao titulo="Voltar" disabled={enviando} onPress={fechar} />
  </View>;
}

export default function DetalhesReservaScreen({ id }) {
  const consultar = useCallback(() => requisicaoAutenticada(`/api/cliente/reservas/${id}/detalhes`, 'GET'), [id]);
  const consultarPrevia = useCallback(() => consultarCancelamento(id), [id]);
  const { dados, erro, carregando, carregar } = useConsulta(consultar, null);
  const previa = useConsulta(consultarPrevia, null);
  const carregarPrevia = previa.carregar;
  const notificacoes = useContext(NotificacoesContexto);
  const [modal, setModal] = useState('');
  const [avaliando, setAvaliando] = useState(false);
  const [mensagem, setMensagem] = useState('');
  const agora = useHorarioArena();
  const atualizar = useCallback(() => { carregar(); carregarPrevia(); }, [carregar, carregarPrevia]);
  const pendente = normalizar(dados?.statusReserva) === 'pendente' || normalizar(dados?.statusEstorno) === 'solicitado';
  useAtualizarReservas(atualizar, pendente && !avaliando && !modal ? 30000 : 0);

  const apresentacao = dados && apresentarReserva({ ...dados, status: dados.statusReserva }, agora);
  const rotulo = apresentacao?.rotulo;
  const podeCancelar = !carregando && !previa.carregando && !previa.erro && previa.dados?.permitido;
  const podePagar = apresentacao?.aba === 'Pendentes' && (dados?.pixDisponivel || dados?.cartaoPendente);
  const podeAvaliar = dados?.podeAvaliar;
  const exibirAcoes = podePagar || podeAvaliar || podeCancelar;

  function fecharModal(texto) {
    setModal('');
    if (texto) setMensagem(texto);
    atualizar();
    notificacoes?.carregar();
  }

  return <View style={base.fundo}>
    <View style={styles.cabecalho}>
      <View style={styles.cabecalhoLinha}>
        <Pressable accessibilityRole="button" accessibilityLabel="Voltar" style={styles.voltar}
          onPress={() => router.canGoBack() ? router.back() : router.replace('/reservas')}>
          <Ionicons name="arrow-back" size={22} color={cores.branco} />
        </Pressable>
        <Text accessibilityRole="header" style={styles.cabecalhoTitulo}>Detalhes da reserva</Text>
      </View>
      <View style={styles.hero}>
        <Text style={styles.identificador}>Reserva #{id}</Text>
        {!!rotulo && !erro && <StatusReserva>{rotulo}</StatusReserva>}
      </View>
    </View>
    <ScrollView contentContainerStyle={[styles.conteudo, styles.detalhes]} keyboardShouldPersistTaps="handled"
      refreshControl={<RefreshControl refreshing={carregando && !!dados} onRefresh={atualizar} />}>
      {!!mensagem && <Text accessibilityLiveRegion="polite" style={styles.mensagem}>{mensagem}</Text>}
      {(erro || !dados) && <Estado carregando={carregando} erro={erro} carregar={atualizar} />}
      {!!dados && !erro && <>
        <InformacoesReserva dados={dados} />
        <ResumoFinanceiro dados={dados} aba={apresentacao.aba} />
        <DadosPagamento dados={dados} />
        <Cancelamento dados={dados} previa={previa} rotulo={rotulo} />
        {!!exibirAcoes && <SecaoReserva titulo="Ações" icone="options-outline">
          {podePagar && dados.pixDisponivel && <Acao titulo="Continuar pagamento via Pix" icone="qr-code-outline"
            destaque onPress={() => { setMensagem(''); setModal('pix'); }} />}
          {podePagar && dados.cartaoPendente && <Acao titulo="Continuar pagamento com cartão" icone="card-outline"
            destaque onPress={() => { setMensagem(''); setModal('cartao'); }} />}
          {podeCancelar && <Acao titulo="Cancelar reserva" icone="close-circle-outline" perigo
            onPress={() => { setMensagem(''); setModal('cancelar'); }} />}
          {podeAvaliar && (avaliando ? <Avaliacao id={id} fechar={() => setAvaliando(false)} concluida={() => {
            setAvaliando(false);
            setMensagem('Avaliação salva.');
            atualizar();
          }} /> : <Acao titulo="Avaliar quadra" icone="star-outline"
            onPress={() => { setMensagem(''); setAvaliando(true); }} />)}
        </SecaoReserva>}
      </>}
    </ScrollView>
    {modal === 'cancelar' && <CancelarReservaModal id={id} fechar={() => setModal('')}
      concluido={() => fecharModal('Reserva cancelada.')} />}
    {modal === 'pix' && <PixReservaModal reserva={dados} onFechar={() => fecharModal()} />}
    {modal === 'cartao' && <CartaoReservaModal reserva={dados} onFechar={() => fecharModal()} />}
  </View>;
}

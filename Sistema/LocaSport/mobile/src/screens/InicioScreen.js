import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { ehAdministrador } from '../auth';
import { cores } from '../tema';

// Itens do menu de cada perfil. As telas ainda serão implementadas.
const MENU_ADMIN = [
  { titulo: 'Agenda do dia', descricao: 'Reservas de hoje nas suas quadras' },
  { titulo: 'Quadras', descricao: 'Cadastrar, editar e bloquear quadras' },
  { titulo: 'Preços e horários', descricao: 'Disponibilidade e tarifas' },
  { titulo: 'Reservas', descricao: 'Confirmar e cancelar reservas' },
];

const MENU_CLIENTE = [
  { titulo: 'Reservar quadra', descricao: 'Busque por esporte, data e horário' },
  { titulo: 'Minhas reservas', descricao: 'Histórico e reservas futuras' },
  { titulo: 'Avaliar quadras', descricao: 'Dê sua nota para as quadras que usou' },
];

export default function InicioScreen({ usuario, onSair }) {
  const admin = ehAdministrador(usuario);
  const menu = admin ? MENU_ADMIN : MENU_CLIENTE;
  const primeiroNome = usuario?.nome?.split(' ')[0] || '';

  return (
    <View style={styles.tela}>
      <View style={styles.cabecalho}>
        <View>
          <Text style={styles.saudacao}>Olá, {primeiroNome}!</Text>
          <Text style={styles.perfil}>
            {admin ? 'Administrador da arena' : 'Atleta'}
          </Text>
        </View>
        <Pressable
          style={styles.botaoSair}
          onPress={onSair}
          accessibilityRole="button"
        >
          <Text style={styles.textoSair}>Sair</Text>
        </Pressable>
      </View>

      <ScrollView contentContainerStyle={styles.lista}>
        {menu.map((item) => (
          <View key={item.titulo} style={styles.card}>
            <Text style={styles.tituloCard}>{item.titulo}</Text>
            <Text style={styles.descricaoCard}>{item.descricao}</Text>
            <Text style={styles.emBreve}>Em breve</Text>
          </View>
        ))}
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  tela: {
    flex: 1,
    backgroundColor: cores.fundo,
  },
  cabecalho: {
    backgroundColor: cores.azulEscuro,
    paddingHorizontal: 24,
    paddingTop: 56,
    paddingBottom: 24,
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  saudacao: {
    color: cores.branco,
    fontSize: 22,
    fontWeight: '700',
  },
  perfil: {
    color: cores.placeholder,
    fontSize: 13,
    marginTop: 4,
  },
  botaoSair: {
    borderWidth: 1,
    borderColor: 'rgba(255,255,255,0.3)',
    borderRadius: 8,
    paddingHorizontal: 14,
    paddingVertical: 8,
  },
  textoSair: {
    color: cores.branco,
    fontWeight: '600',
  },
  lista: {
    padding: 24,
    gap: 12,
  },
  card: {
    backgroundColor: cores.branco,
    borderRadius: 12,
    padding: 18,
    borderWidth: 1,
    borderColor: '#e2e8f0',
  },
  tituloCard: {
    fontSize: 16,
    fontWeight: '700',
    color: cores.texto,
    marginBottom: 4,
  },
  descricaoCard: {
    fontSize: 13,
    color: cores.textoSecundario,
  },
  emBreve: {
    marginTop: 10,
    fontSize: 11,
    fontWeight: '600',
    color: cores.verdeEscuro,
    textTransform: 'uppercase',
    letterSpacing: 1,
  },
});

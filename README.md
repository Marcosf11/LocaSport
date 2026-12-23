# 🏟️ LocaSport

### Encontre sua quadra. Reserve seu horário. Entre em jogo.

O **LocaSport** é uma plataforma de reserva de quadras esportivas que conecta jogadores e estabelecimentos esportivos, facilitando o agendamento de horários e a administração de arenas.

A solução conta com um **aplicativo para clientes** e um **painel web para gestores**, proporcionando uma experiência prática tanto para quem deseja jogar quanto para quem administra os espaços.

Projeto acadêmico desenvolvido durante a graduação em **Sistemas de Informação na Universidade de Uberaba (Uniube)**.

---

## 📱 Conheça o LocaSport

### Para quem quer jogar

- 🗺️ Encontre arenas e quadras esportivas pelo mapa.
- 📅 Consulte horários disponíveis e faça reservas.
- 💳 Reserve sem pagamento antecipado quando a taxa for de 0%. Quando houver taxa, pague por Pix ou cartão.
- ❤️ Salve suas arenas favoritas.
- ⭐ Avalie os espaços esportivos.
- 🔔 Acompanhe reservas, cancelamentos e notificações.

### Para quem administra arenas

- 🏟️ Cadastre arenas e quadras.
- 📆 Gerencie horários e reservas em uma agenda.
- 💰 Configure tarifas e acompanhe pagamentos.
- 🚫 Bloqueie horários e períodos indisponíveis.
- 📊 Visualize indicadores e relatórios.
- 🔔 Receba notificações sobre reservas.

---

## 📸 LocaSport em ação

Selecione uma imagem para abrir a captura em tamanho original.

### 📱 Aplicativo do jogador

**Da busca à confirmação** · Encontre uma quadra, escolha o horário e confirme a reserva.

<p align="center">
  <a href="docs/imagens/aplicativo/buscar-quadras.jpeg"><img src="docs/imagens/aplicativo/buscar-quadras.jpeg" width="30%" alt="Busca de quadras por modalidade e proximidade"></a>
  <a href="docs/imagens/aplicativo/escolher-horario.jpeg"><img src="docs/imagens/aplicativo/escolher-horario.jpeg" width="30%" alt="Seleção da data, duração e horário da partida"></a>
  <a href="docs/imagens/aplicativo/reserva-confirmada.jpeg"><img src="docs/imagens/aplicativo/reserva-confirmada.jpeg" width="30%" alt="Confirmação da reserva após o pagamento da taxa por Pix"></a>
</p>

<details>
<summary><strong>Explorar o mapa, consultar preços e salvar favoritos</strong></summary>

<p align="center">
  <a href="docs/imagens/aplicativo/mapa.jpeg"><img src="docs/imagens/aplicativo/mapa.jpeg" width="30%" alt="Mapa com a localização das arenas"></a>
  <a href="docs/imagens/aplicativo/detalhes-quadra.jpeg"><img src="docs/imagens/aplicativo/detalhes-quadra.jpeg" width="30%" alt="Detalhes da quadra de vôlei de praia e preço por hora"></a>
  <a href="docs/imagens/aplicativo/favoritos.jpeg"><img src="docs/imagens/aplicativo/favoritos.jpeg" width="30%" alt="Quadras salvas em Meus favoritos"></a>
</p>

</details>

<details>
<summary><strong>Escolher o pagamento, acompanhar reservas e receber notificações</strong></summary>

<p align="center">
  <a href="docs/imagens/aplicativo/pagamento.jpeg"><img src="docs/imagens/aplicativo/pagamento.jpeg" width="30%" alt="Escolha entre Pix e cartão com o valor da taxa e o saldo a pagar na arena"></a>
  <a href="docs/imagens/aplicativo/minhas-reservas.jpeg"><img src="docs/imagens/aplicativo/minhas-reservas.jpeg" width="30%" alt="Próximas reservas, pendências e histórico do jogador"></a>
  <a href="docs/imagens/aplicativo/notificacoes.jpeg"><img src="docs/imagens/aplicativo/notificacoes.jpeg" width="30%" alt="Notificações de cancelamento e solicitação de estorno"></a>
</p>

</details>

### 💻 Painel do gestor

A visão geral reúne as reservas da semana, a situação das quadras e os atalhos de gestão.

[![Visão geral das reservas da semana, situação das quadras e ações rápidas](docs/imagens/painel/visao-geral.png)](docs/imagens/painel/visao-geral.png)

<details>
<summary><strong>Arenas, quadras e horários</strong></summary>

**Minhas arenas**

[![Lista de arenas com filtros de localização e status](docs/imagens/painel/arenas.png)](docs/imagens/painel/arenas.png)

**Quadras**

[![Quadras por arena, modalidade e situação, com acesso aos horários e bloqueios](docs/imagens/painel/quadras.png)](docs/imagens/painel/quadras.png)

**Horários, preços e bloqueios**

[![Configuração de horários, preços e bloqueios de uma quadra](docs/imagens/painel/horarios.png)](docs/imagens/painel/horarios.png)

</details>

<details>
<summary><strong>Agenda e reservas</strong></summary>

**Agenda por quadra**

[![Agenda diária com os horários disponíveis e ocupados por quadra](docs/imagens/painel/agenda.png)](docs/imagens/painel/agenda.png)

**Consulta de reservas**

[![Busca e filtros de reservas por situação](docs/imagens/painel/reservas.png)](docs/imagens/painel/reservas.png)

</details>

<details>
<summary><strong>Relatórios e indicadores</strong></summary>

[![Indicadores de reservas, tarifas e movimento semanal](docs/imagens/painel/relatorios.png)](docs/imagens/painel/relatorios.png)

</details>

### 🛡️ Administração global

O perfil **SuperAdmin** permite gerenciar contas de administradores e acompanhar reservas e dados financeiros de diferentes arenas pelo painel web.

<details>
<summary><strong>Ver o painel do SuperAdmin</strong></summary>

[![Visão consolidada de administradores, arenas, reservas e taxas da plataforma](docs/imagens/painel/administracao-global.png)](docs/imagens/painel/administracao-global.png)

</details>

---

## 🛠️ Tecnologias utilizadas

| Área                      | Tecnologias                           |
| ------------------------- | ------------------------------------- |
| Backend                   | Java 21, Spring Boot, Spring Security, Maven |
| Frontend                  | React, JavaScript, Vite               |
| Mobile                    | React Native, Expo                    |
| Banco de dados            | MySQL, Flyway                         |
| Pagamentos                | Mercado Pago                          |
| Nuvem                     | Microsoft Azure                       |
| Versionamento e automação | Git, GitHub Actions                   |

---

## 💡 Sobre o desenvolvimento

O LocaSport foi desenvolvido para aplicar conhecimentos de desenvolvimento Full Stack na construção de uma solução que integra diferentes tecnologias.

Durante o projeto, foram trabalhados desafios como:

- Integração entre aplicativo, painel web e API.
- Controle de disponibilidade para evitar reservas duplicadas.
- Autenticação e proteção dos dados dos usuários.
- Integração de pagamentos e acompanhamento de estornos.
- Organização e otimização das consultas ao banco de dados.
- Implantação da aplicação em ambiente de nuvem.

---

## Estrutura do projeto

- [API](Sistema/LocaSport/LocaSport/) — inclui o Maven Wrapper, as migrações e os testes do backend.
- [Painel web](Sistema/LocaSport/LocaSport/frontend/) — interface dos gestores e do SuperAdmin.
- [Aplicativo](Sistema/LocaSport/mobile/) — interface dos clientes.

---

## 📚 Documentação técnica

Para quem deseja conhecer os detalhes da implementação:

- [Fluxos e regras de negócio](docs/fluxos.md)
- [Configuração e execução local](docs/operacao.md)
- [Guia de implantação](.github/locasport-operacao.md)

---

**LocaSport — Tecnologia conectando pessoas ao esporte.**

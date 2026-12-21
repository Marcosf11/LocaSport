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

## Administração global

O perfil **SuperAdmin** permite gerenciar contas de administradores e acompanhar reservas e dados financeiros de diferentes arenas pelo painel web.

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

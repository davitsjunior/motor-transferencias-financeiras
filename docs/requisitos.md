# Requisitos — Motor de Transferências Financeiras

## 1. Objetivo

Desenvolver uma aplicação para processamento de transferências financeiras internas entre contas, utilizando processamento assíncrono, consistência transacional e rastreabilidade das movimentações.

O projeto tem finalidade de POC, permitindo demonstrar conhecimentos em arquitetura de software, Java, Spring Boot, mensageria, persistência e engenharia de sistemas financeiros.

## 2. Escopo

### 2.1 Incluído

- Cadastro e consulta de contas.
- Consulta de saldo.
- Solicitação de transferências entre contas internas.
- Reserva de valores durante o processamento.
- Processamento assíncrono utilizando Kafka.
- Registro de movimentações em Ledger com partidas dobradas.
- Controle de idempotência.
- Publicação confiável de eventos com Outbox Pattern.
- Tratamento de falhas e retentativas.
- Registro e consulta do status das transferências.

### 2.2 Fora do escopo inicial

- Transferências para bancos externos.
- Integração com Pix ou outros sistemas bancários.
- Operações de câmbio.
- Empréstimos, financiamentos e operações de crédito.
- Interface gráfica para usuários finais.

## 3. Requisitos Funcionais

### RF-001 — Cadastro de contas

O sistema deverá permitir cadastrar contas internas, identificadas por um identificador único.

### RF-002 — Consulta de contas

O sistema deverá permitir consultar os dados de uma conta e verificar sua situação.

### RF-003 — Consulta de saldo

O sistema deverá permitir consultar o saldo de uma conta, distinguindo os valores disponíveis dos valores reservados.

### RF-004 — Solicitação de transferência

O sistema deverá permitir solicitar uma transferência entre duas contas internas.

A solicitação deverá informar:

- Conta de origem.
- Conta de destino.
- Valor da transferência.
- Chave de idempotência.

### RF-005 — Validação da transferência

O sistema deverá validar:

- Existência da conta de origem.
- Existência da conta de destino.
- Contas de origem e destino diferentes.
- Contas aptas a realizar movimentações.
- Valor maior que zero.
- Disponibilidade de saldo suficiente.

### RF-006 — Reserva de valores

Ao aceitar uma solicitação válida, o sistema deverá reservar o valor na conta de origem, impedindo que ele seja utilizado em outra operação.

A reserva deverá ser persistida na mesma transação que registra a transferência e o evento no Outbox.

### RF-007 — Processamento assíncrono

O sistema deverá publicar eventos de transferência no Kafka por meio de um componente responsável pela leitura da tabela Outbox.

O processamento deverá ocorrer de forma assíncrona.

### RF-008 — Controle de estados

As transferências deverão possuir os seguintes estados:

- PENDING: transferência registrada e aguardando processamento.
- PROCESSING: transferência em processamento.
- COMPLETED: transferência concluída.
- FAILED: transferência não concluída.

### RF-009 — Liquidação financeira

Quando uma transferência for processada com sucesso, o sistema deverá:

- Confirmar o débito da conta de origem.
- Creditar a conta de destino.
- Registrar os lançamentos contábeis correspondentes.
- Atualizar o estado da transferência para COMPLETED.

Essas alterações deverão ocorrer na mesma transação PostgreSQL.

### RF-010 — Tratamento de falhas

Quando uma transferência não puder ser concluída definitivamente, o sistema deverá:

- Atualizar seu estado para FAILED.
- Liberar a reserva de valores.
- Garantir que a liberação não ocorra mais de uma vez.

Falhas temporárias deverão permitir novas tentativas de processamento.

### RF-011 — Idempotência na API

O sistema deverá impedir a criação de transferências duplicadas quando uma mesma chave de idempotência for utilizada novamente.

Se a chave for reutilizada com os mesmos dados, deverá ser retornado o resultado da solicitação original.

Se for reutilizada com dados diferentes, a solicitação deverá ser rejeitada.

### RF-012 — Idempotência no consumidor Kafka

O consumidor deverá identificar eventos já processados e impedir a aplicação duplicada de efeitos financeiros.

### RF-013 — Consulta de transferência

O sistema deverá permitir consultar uma transferência pelo seu identificador, incluindo seu estado atual e os dados básicos da operação.

### RF-014 — Ledger

Toda transferência concluída deverá gerar lançamentos contábeis de débito e crédito.

Os lançamentos deverão ser vinculados à transferência de origem e preservados para auditoria.

### RF-015 — Outbox

O sistema deverá armazenar os eventos que precisam ser publicados no Kafka na mesma transação PostgreSQL que registra a operação financeira correspondente.

O publicador deverá controlar os eventos pendentes e publicados.

## 4. Requisitos Não Funcionais

### RNF-001 — Consistência financeira

O sistema deverá garantir que as operações financeiras respeitem as propriedades ACID do PostgreSQL.

### RNF-002 — Integridade de saldo

Uma conta não poderá apresentar saldo disponível negativo.

### RNF-003 — Precisão monetária

Os valores monetários deverão utilizar BigDecimal na aplicação Java e NUMERIC no PostgreSQL.

Não deverá ser utilizado ponto flutuante binário para cálculos financeiros.

### RNF-004 — Concorrência

O sistema deverá proteger as operações contra condições de corrida, especialmente em solicitações simultâneas envolvendo o mesmo saldo ou a mesma chave de idempotência.

### RNF-005 — Disponibilidade e resiliência

A indisponibilidade temporária do Kafka não poderá causar perda dos eventos já registrados no Outbox.

### RNF-006 — Observabilidade

O sistema deverá disponibilizar logs estruturados e métricas que permitam acompanhar o processamento das transferências, falhas e retentativas.

### RNF-007 — Testabilidade

O projeto deverá possuir testes unitários e de integração para validar as regras de negócio, persistência, mensageria e concorrência.

### RNF-008 — Segurança

As operações deverão validar as informações recebidas e impedir movimentações financeiras inválidas.

### RNF-009 — Manutenibilidade

A aplicação deverá manter separação de responsabilidades entre os módulos Accounts, Transfers, Ledger e Messaging.

### RNF-010 — Rastreabilidade

As transferências e seus lançamentos deverão possuir identificadores que permitam rastrear a operação durante todo o ciclo de processamento.

## 5. Tecnologias previstas

- Java 21.
- Spring Boot.
- Maven.
- PostgreSQL.
- Flyway.
- Apache Kafka.
- Redis.
- Docker e Docker Compose.
- JUnit e Mockito.
- Testcontainers.
- Micrometer.
- k6.

## 6. Regras de Negócio

- RB-001: somente transferências entre contas internas serão permitidas.
- RB-002: o valor da transferência deverá ser maior que zero.
- RB-003: a conta de origem deverá possuir saldo disponível suficiente.
- RB-004: uma conta não poderá utilizar valores que estejam reservados.
- RB-005: uma transferência concluída não poderá ser liquidada novamente.
- RB-006: uma transferência definitivamente falha deverá ter sua reserva liberada uma única vez.
- RB-007: toda transferência concluída deverá possuir lançamentos contábeis equilibrados.
- RB-008: os lançamentos contábeis confirmados não poderão ser alterados ou excluídos; correções deverão ocorrer por lançamentos compensatórios.
- RB-009: uma mesma chave de idempotência não poderá representar solicitações com dados diferentes.
- RB-010: o saldo disponível não poderá ficar negativo.
- RB-011: a moeda utilizada inicialmente será BRL.

## 7. Observações e decisões pendentes

- O limite máximo de transferência ainda não foi definido.
- A política de retentativas e o critério de falha definitiva serão definidos durante o desenho do processamento.
- A estratégia de particionamento dos tópicos Kafka será definida durante a implementação.
- A política de retenção das chaves de idempotência e dos eventos Outbox será definida posteriormente.


# Visão Geral da Arquitetura

## 1. Objetivo

Desenvolver um motor de transferências financeiras internas com processamento assíncrono, utilizando Java 21 e Spring Boot.

A aplicação deverá garantir consistência financeira, controle de concorrência, idempotência, rastreabilidade e resiliência a falhas.

O projeto será desenvolvido como uma Prova de Conceito (POC), com foco no estudo e aplicação de conceitos utilizados em sistemas financeiros de alta criticidade.

## 2. Escopo

A primeira versão contemplará:

- Transferências entre contas internas da aplicação.
- Operações exclusivamente em reais (BRL).
- Criação e consulta de contas.
- Consulta de saldos.
- Solicitação de transferências.
- Reserva de saldo.
- Processamento assíncrono.
- Registro contábil por partidas dobradas.
- Controle de idempotência.
- Tratamento de falhas e retentativas.

Não fazem parte do escopo inicial:

- Integração com bancos externos.
- Integração real com Pix.
- Transferências entre instituições financeiras.
- Interface gráfica para usuários.

## 3. Arquitetura

A aplicação será inicialmente desenvolvida como um monólito modular.

Os módulos serão organizados por responsabilidade de negócio, mantendo separação entre domínio, aplicação, infraestrutura e interfaces de entrada.

Módulos inicialmente previstos:

- Accounts: gerenciamento de contas e saldos.
- Transfers: gerenciamento das transferências.
- Ledger: registros contábeis.
- Messaging: publicação e consumo de eventos.

## 4. Tecnologias

| Tecnologia | Responsabilidade |
|---|---|
| Java 21 | Linguagem de programação |
| Spring Boot | Framework principal |
| Maven | Gerenciamento de dependências e build |
| Spring Data JPA | Persistência e acesso a dados |
| PostgreSQL | Banco de dados principal |
| Flyway | Versionamento do banco |
| Apache Kafka | Mensageria e processamento assíncrono |
| Redis | Cache e suporte à coordenação |
| Docker Compose | Ambiente local |
| JUnit e Mockito | Testes automatizados |
| Testcontainers | Testes de integração |
| Micrometer | Métricas e observabilidade |
| k6 | Testes de carga |

## 5. Persistência e consistência financeira

O PostgreSQL será a fonte oficial da verdade para os dados financeiros.

As operações críticas deverão utilizar transações de banco de dados e mecanismos de controle de concorrência.

O sistema deverá impedir que uma conta tenha saldo disponível negativo.

Os valores monetários serão representados por BigDecimal na aplicação e por tipos DECIMAL/NUMERIC no banco de dados.

## 6. Processamento assíncrono

O processamento das transferências utilizará Apache Kafka.

Será adotado o padrão Outbox para registrar o evento de publicação na mesma transação que persiste a solicitação e a reserva financeira.

Um componente publicador será responsável por encaminhar os eventos registrados na Outbox ao Kafka.

Os consumidores deverão ser idempotentes, evitando duplicidade de efeitos financeiros.

## 7. Ledger financeiro

O sistema utilizará o modelo de partidas dobradas.

Cada transferência liquidada deverá gerar lançamentos correspondentes de débito e crédito.

Os lançamentos deverão permitir rastreabilidade e auditoria das movimentações financeiras.

## 8. Resiliência

O sistema deverá contemplar:

- Retentativas para falhas temporárias.
- Controle de mensagens duplicadas.
- Dead Letter Queue (DLQ) para mensagens que não puderem ser processadas após as tentativas previstas.
- Liberação da reserva em caso de falha definitiva.
- Monitoramento do processamento.

## 9. Observabilidade

Serão utilizadas métricas e registros estruturados para acompanhar:

- Quantidade de transferências solicitadas.
- Quantidade de transferências concluídas.
- Quantidade de transferências com falha.
- Tempo de processamento.
- Erros de integração com Kafka.
- Retentativas e mensagens encaminhadas à DLQ.

## 10. Princípios arquiteturais

- Separação de responsabilidades.
- Baixo acoplamento entre módulos.
- Alta coesão.
- Consistência financeira.
- Idempotência.
- Rastreabilidade.
- Testabilidade.
- Evolução incremental da arquitetura.

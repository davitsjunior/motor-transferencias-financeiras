
# ADR-003 — Processamento Assíncrono com Kafka e Outbox Pattern

## Status
Aceito

## Contexto

O sistema precisa processar transferências financeiras de forma assíncrona, desacoplando a solicitação da transferência de sua liquidação.

O Kafka será utilizado como plataforma de mensageria para transportar eventos entre os componentes do sistema.

Entretanto, existe um risco de inconsistência quando a persistência no PostgreSQL e a publicação no Kafka são realizadas como operações independentes.

Uma falha entre essas duas operações poderia deixar uma transferência persistida sem o respectivo evento publicado.

## Decisão

Adotar Kafka para processamento assíncrono e Outbox Pattern para garantir a persistência atômica dos eventos que precisam ser publicados.

Na mesma transação PostgreSQL que registra a transferência e sua reserva de valores, será criado um registro correspondente na tabela Outbox.

Um componente publicador será responsável por:

- Buscar eventos pendentes na tabela Outbox.
- Publicar os eventos no Kafka.
- Marcar os eventos como publicados após confirmação do envio.
- Reprocessar eventos em caso de falhas temporárias.

Os consumidores deverão implementar mecanismos de idempotência, pois a publicação poderá ocorrer mais de uma vez.

O processamento da transferência e a atualização do estado financeiro deverão ocorrer em transações PostgreSQL, respeitando as regras de integridade do sistema.

## Alternativas consideradas

### Publicação direta no Kafka após salvar no PostgreSQL

Descartada porque uma falha entre a gravação no banco e a publicação poderia causar perda de eventos.

### Publicação no Kafka antes de salvar no PostgreSQL

Descartada porque o evento poderia ser consumido mesmo que a transação de persistência falhasse.

### Outbox Pattern

Alternativa escolhida porque permite registrar o evento na mesma transação que altera o estado financeiro, reduzindo o risco de inconsistência entre banco e mensageria.

## Consequências

### Positivas

- Persistência atômica da transferência e do evento pendente.
- Maior resiliência diante de indisponibilidade do Kafka.
- Desacoplamento entre solicitação e processamento da transferência.
- Possibilidade de reprocessamento de eventos.
- Rastreabilidade dos eventos publicados e pendentes.

### Negativas

- Necessidade de manter e monitorar uma tabela Outbox.
- Possibilidade de publicação duplicada de eventos.
- Necessidade de implementar consumidores idempotentes.
- A publicação e o processamento assíncrono introduzem eventual consistência entre etapas do fluxo.

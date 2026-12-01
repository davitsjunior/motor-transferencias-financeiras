# Fluxo de Transferência Financeira

## 1. Objetivo

Documentar o ciclo de vida de uma transferência financeira, desde a solicitação realizada pelo cliente até sua liquidação ou falha definitiva.

## 2. Exemplo de operação

Conta de origem: R$ 1.000,00

Conta de destino: R$ 300,00

Valor da transferência: R$ 250,00

Moeda: BRL

## 3. Etapa 1 — Solicitação

O cliente realiza uma requisição HTTP para solicitar uma transferência.

A requisição deverá informar:

- Conta de origem.
- Conta de destino.
- Valor.
- Chave de idempotência.

A API deverá validar os dados recebidos e verificar a existência e situação das contas.

## 4. Etapa 2 — Reserva financeira

O sistema deverá verificar o saldo disponível da conta de origem.

Caso exista saldo suficiente, o valor solicitado será reservado.

A reserva deverá impedir que o mesmo valor seja utilizado em outra transferência simultânea.

A operação deverá utilizar controle transacional e mecanismos de concorrência no PostgreSQL.

A criação da transferência, a reserva financeira e o registro do evento na Outbox deverão ocorrer na mesma transação do banco.

Se qualquer operação crítica falhar, a transação deverá ser revertida.

## 5. Etapa 3 — Registro na Outbox

Após validar e reservar o valor, o sistema deverá registrar um evento na tabela Outbox.

O evento representará a solicitação de processamento da transferência.

O registro da transferência e o evento Outbox deverão ser persistidos atomicamente.

## 6. Etapa 4 — Publicação no Kafka

Um componente publicador consultará os eventos pendentes na Outbox.

Os eventos serão publicados no Kafka.

Após a publicação, o registro da Outbox deverá ser atualizado para indicar que o evento foi encaminhado.

Falhas de publicação deverão permitir novas tentativas.

A publicação poderá ocorrer mais de uma vez, portanto os consumidores deverão implementar idempotência.

## 7. Etapa 5 — Processamento da transferência

O consumidor Kafka receberá o evento e iniciará o processamento.

Deverá verificar se a transferência já foi processada.

Caso já tenha sido concluída, não deverá repetir seus efeitos financeiros.

Caso ainda esteja pendente, deverá executar a liquidação.

## 8. Etapa 6 — Liquidação financeira

A liquidação deverá ocorrer em uma transação PostgreSQL.

As operações previstas são:

1. Confirmar o débito do valor reservado na conta de origem.
2. Creditar o valor na conta de destino.
3. Registrar os lançamentos contábeis de débito e crédito.
4. Atualizar o status da transferência para COMPLETED.

Todas essas operações deverão ser atômicas.

## 9. Etapa 7 — Falhas e compensação

Em caso de falha temporária, o sistema deverá realizar novas tentativas conforme política de retry.

Em caso de falha definitiva, deverá:

1. Identificar a transferência.
2. Liberar o valor reservado.
3. Registrar a movimentação de liberação no controle financeiro.
4. Atualizar o status para FAILED.

A compensação deverá ser idempotente, impedindo a liberação duplicada do mesmo valor.

## 10. Estados da transferência

- PENDING: transferência criada e aguardando processamento.
- PROCESSING: transferência em processamento.
- COMPLETED: transferência liquidada com sucesso.
- FAILED: transferência encerrada com falha definitiva e reserva liberada.

Falhas temporárias não deverão necessariamente alterar a transferência para FAILED.

## 11. Resposta da API

A solicitação aceita deverá retornar HTTP 202 Accepted.

A resposta deverá disponibilizar o identificador da transferência e seu estado inicial.

O cliente poderá consultar posteriormente o resultado do processamento.

## 12. Garantias esperadas

- Não permitir saldo disponível negativo.
- Não duplicar liquidações.
- Não duplicar lançamentos contábeis.
- Não perder eventos registrados na Outbox.
- Garantir atomicidade das operações financeiras.
- Garantir rastreabilidade das transferências.
- Permitir compensação segura em caso de falha definitiva.

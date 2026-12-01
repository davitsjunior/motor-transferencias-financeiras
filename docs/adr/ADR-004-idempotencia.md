
# ADR-004 — Idempotência nas Operações Financeiras

## Status
Aceito

## Contexto

O sistema realizará operações financeiras por meio de APIs e processamento assíncrono com Kafka.

Falhas de rede, timeouts, reentregas de mensagens e novas tentativas de processamento podem fazer com que a mesma solicitação seja recebida mais de uma vez.

Em operações financeiras, a duplicação de uma transferência pode causar inconsistência e prejuízo.

Portanto, é necessário garantir que uma mesma solicitação financeira não produza múltiplas operações.

## Decisão

Implementar mecanismos de idempotência nas operações de criação e processamento de transferências.

Na API, será utilizada uma chave de idempotência fornecida pelo cliente, identificando unicamente uma solicitação dentro do contexto definido pelo sistema.

A chave será persistida no PostgreSQL e protegida por uma restrição de unicidade.

O sistema deverá:

- Identificar solicitações já processadas.
- Retornar o resultado da solicitação original quando a mesma chave for reutilizada com os mesmos dados.
- Rejeitar a reutilização da mesma chave com dados diferentes.
- Evitar a criação de transferências duplicadas em caso de requisições simultâneas.

No processamento Kafka, o consumidor deverá identificar eventos já processados e impedir que seus efeitos financeiros sejam aplicados novamente.

A verificação de idempotência e as alterações financeiras deverão ser realizadas de maneira transacional no PostgreSQL.

## Alternativas consideradas

### Confiar apenas no Kafka

Descartada porque a idempotência do consumidor não resolve, por si só, a duplicidade na criação de solicitações recebidas pela API.

### Confiar apenas no identificador da transferência

Descartada porque a mesma solicitação recebida novamente poderia gerar um novo identificador e, consequentemente, uma nova transferência.

### Chave de idempotência persistida no PostgreSQL

Alternativa escolhida porque permite identificar solicitações repetidas, controlar concorrência e manter a garantia junto ao estado financeiro.

## Consequências

### Positivas

- Prevenção de transferências duplicadas.
- Maior segurança em cenários de timeout e retentativas.
- Proteção contra reentrega de mensagens Kafka.
- Rastreabilidade das solicitações.
- Garantias de unicidade por meio do PostgreSQL.

### Negativas

- Necessidade de armazenar e consultar chaves de idempotência.
- Necessidade de definir regras de retenção dos registros.
- Maior complexidade no tratamento de solicitações simultâneas.

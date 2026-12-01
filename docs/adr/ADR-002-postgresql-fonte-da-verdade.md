
# ADR-002 — PostgreSQL como Fonte da Verdade Financeira

## Status
Aceito

## Contexto

O sistema processará transferências financeiras que exigem consistência, rastreabilidade e integridade dos dados.

Operações como reserva de valores, débito, crédito e registro contábil precisam respeitar as propriedades ACID das transações.

O sistema também utilizará Redis e Kafka, mas essas tecnologias possuem responsabilidades diferentes dentro da arquitetura.

## Decisão

Adotar o PostgreSQL como fonte oficial da verdade financeira.

Todas as informações críticas para a integridade financeira serão persistidas no PostgreSQL, incluindo:

- Contas e seus saldos.
- Transferências e seus estados.
- Reservas de valores.
- Lançamentos contábeis do Ledger.
- Eventos pendentes de publicação no Outbox.
- Registros de idempotência necessários ao processamento.

O Redis poderá ser utilizado como mecanismo auxiliar de cache ou coordenação, sem substituir as garantias transacionais do PostgreSQL.

O Kafka será utilizado para transporte de eventos e comunicação assíncrona entre os componentes.

## Alternativas consideradas

### Redis como fonte principal dos saldos

Descartada porque não será a fonte oficial de persistência e integridade das operações financeiras.

### Kafka como fonte principal do estado financeiro

Descartada porque sua responsabilidade será transportar eventos, não substituir o banco transacional que mantém o estado atual das operações.

## Consequências

### Positivas

- Integridade transacional por meio das propriedades ACID.
- Persistência confiável do estado financeiro.
- Possibilidade de utilizar mecanismos de bloqueio e controle de concorrência.
- Facilidade para relacionar transferências, reservas e lançamentos contábeis.
- Separação clara entre persistência, cache e mensageria.

### Negativas

- O PostgreSQL será um componente crítico para a disponibilidade do sistema.
- Será necessário projetar cuidadosamente transações e consultas para evitar contenção e gargalos.
- O uso de Redis e Kafka exigirá mecanismos de sincronização e recuperação consistentes com o estado persistido.

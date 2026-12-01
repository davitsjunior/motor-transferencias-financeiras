
# ADR-005 — Ledger com Partidas Dobradas

## Status
Aceito

## Contexto

O sistema precisa manter um histórico confiável, rastreável e auditável de todas as movimentações financeiras.

A simples atualização dos saldos das contas não é suficiente para garantir rastreabilidade e permitir a conferência das operações realizadas.

É necessário adotar um modelo contábil que permita identificar a origem e o destino dos valores movimentados.

## Decisão

Adotar um Ledger baseado no princípio das partidas dobradas.

Cada transferência concluída deverá gerar lançamentos contábeis correspondentes:

- Débito na conta de origem.
- Crédito na conta de destino.

Os lançamentos deverão ser persistidos no PostgreSQL, vinculados à transferência que os originou.

O sistema deverá garantir que:

- Toda transferência concluída possua seus lançamentos correspondentes.
- A soma dos lançamentos de cada transferência seja igual a zero, considerando a convenção de sinais adotada.
- Os lançamentos sejam imutáveis após sua confirmação.
- Correções sejam realizadas por meio de lançamentos compensatórios, preservando o histórico original.
- A criação dos lançamentos e a conclusão da transferência ocorram na mesma transação PostgreSQL.

Os valores monetários serão representados utilizando BigDecimal na aplicação Java e NUMERIC no PostgreSQL.

## Alternativas consideradas

### Atualização direta dos saldos sem Ledger

Descartada porque não oferece o mesmo nível de rastreabilidade e auditabilidade das movimentações financeiras.

### Histórico simples de transações

Descartada porque um histórico convencional não garante, por si só, o equilíbrio contábil das operações.

### Ledger com partidas dobradas

Alternativa escolhida porque permite rastrear a origem e o destino dos valores, conferir o equilíbrio dos lançamentos e preservar o histórico financeiro.

## Consequências

### Positivas

- Rastreabilidade das movimentações financeiras.
- Maior facilidade de auditoria.
- Possibilidade de reconciliação dos saldos.
- Detecção de inconsistências contábeis.
- Histórico preservado por meio de lançamentos imutáveis.

### Negativas

- Maior complexidade no modelo de dados.
- Necessidade de validar o equilíbrio dos lançamentos.
- Consultas de saldo e relatórios exigirão considerar os registros contábeis.

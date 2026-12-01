# ADR-001 — Adoção de Monólito Modular

## Status
Aceito

## Contexto

O projeto Motor de Transferências Financeiras tem como objetivo implementar uma solução para processamento de transferências financeiras internas, com consistência transacional, processamento assíncrono e rastreabilidade das operações.

Embora o domínio possua responsabilidades distintas, como contas, transferências, ledger e mensageria, o projeto é uma POC e precisa manter uma complexidade operacional controlada.

A adoção de microserviços neste momento adicionaria desafios de comunicação entre serviços, implantação, observabilidade distribuída e consistência de dados.

## Decisão

Adotar inicialmente uma arquitetura de Monólito Modular.

A aplicação será executada como um único serviço, mas organizada em módulos com responsabilidades bem definidas:

- Accounts: gerenciamento de contas e saldos.
- Transfers: criação e processamento das transferências.
- Ledger: registro contábil das movimentações financeiras.
- Messaging: integração com Kafka e implementação do Outbox Pattern.

Os módulos deverão manter baixo acoplamento e interfaces bem definidas, evitando dependências indevidas entre suas responsabilidades.

## Alternativas consideradas

### Arquitetura de Microserviços

Cada domínio poderia ser implementado e implantado como um serviço independente.

Essa alternativa foi descartada inicialmente devido ao aumento da complexidade operacional e de infraestrutura, desnecessário para o escopo atual da POC.

### Monólito tradicional

Uma aplicação única sem separação explícita de módulos.

Essa alternativa foi descartada porque dificultaria a evolução do sistema e a manutenção dos limites de responsabilidade.

## Consequências

### Positivas

- Menor complexidade de implantação e operação.
- Transações locais simplificadas no PostgreSQL.
- Separação clara das responsabilidades de negócio.
- Facilidade para executar testes de integração.
- Possibilidade de extrair módulos para microserviços futuramente, se houver necessidade.

### Negativas

- Os módulos compartilham o mesmo processo de execução.
- Escalabilidade independente por domínio não estará disponível inicialmente.
- Exige disciplina para preservar os limites entre os módulos.

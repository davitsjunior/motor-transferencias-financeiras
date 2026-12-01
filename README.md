# Motor de Transferências Financeiras

POC de um motor de transferências financeiras internas com processamento assíncrono.

## Objetivo

Desenvolver uma aplicação backend capaz de processar transferências entre contas, garantindo consistência financeira, idempotência, concorrência controlada e resiliência a falhas.

## Tecnologias

- Java 21
- Spring Boot
- Maven
- PostgreSQL
- Flyway
- Apache Kafka
- Redis
- Docker
- JUnit
- Testcontainers
- Micrometer
- k6

## Arquitetura

A aplicação será inicialmente desenvolvida como um monólito modular, utilizando PostgreSQL como fonte da verdade e Kafka para processamento assíncrono.

## Escopo inicial

- Transferências entre contas internas.
- Valores em BRL.
- Reserva de saldo.
- Ledger com partidas dobradas.
- Processamento assíncrono.
- Idempotência.
- Tratamento de falhas e retentativas.

## Status

Em desenvolvimento — planejamento e estruturação inicial.

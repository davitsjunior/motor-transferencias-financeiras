#!/bin/bash

set -e

BOOTSTRAP_SERVER="kafka:29092"
PARTITIONS=3
REPLICATION_FACTOR=1

TOPICS=(
  "transfer.requested"
  "transfer.requested.dlt"
  "transfer.requested.dlt.invalid"
)

echo "Aguardando Kafka ficar disponível..."

until /opt/kafka/bin/kafka-topics.sh \
  --bootstrap-server "$BOOTSTRAP_SERVER" \
  --list >/dev/null 2>&1; do
  sleep 2
done

echo "Kafka disponível. Verificando tópicos..."

for topic in "${TOPICS[@]}"; do

  if /opt/kafka/bin/kafka-topics.sh \
    --bootstrap-server "$BOOTSTRAP_SERVER" \
    --list | grep -Fxq "$topic"; then

    echo "Tópico já existe: $topic"

  else

    echo "Criando tópico: $topic"

    /opt/kafka/bin/kafka-topics.sh \
      --bootstrap-server "$BOOTSTRAP_SERVER" \
      --create \
      --topic "$topic" \
      --partitions "$PARTITIONS" \
      --replication-factor "$REPLICATION_FACTOR"

  fi

done

echo "Provisionamento dos tópicos concluído!"
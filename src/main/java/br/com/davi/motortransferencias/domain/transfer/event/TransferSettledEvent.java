package br.com.davi.motortransferencias.domain.transfer.event;

public record TransferSettledEvent(
        Long transferId
) {
}
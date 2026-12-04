package br.com.davi.motortransferencias.presentation.transfer;

import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import br.com.davi.motortransferencias.domain.transfer.service.TransferService;
import br.com.davi.motortransferencias.presentation.transfer.dto.CreateTransferRequest;
import br.com.davi.motortransferencias.presentation.transfer.dto.TransferResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/transfers")
public class TransferController {

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    @PostMapping
    public ResponseEntity<TransferResponse> initiateTransfer(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreateTransferRequest request
    ) {
        Transfer transfer = transferService.initiateTransfer(
                request.sourceAccountId(),
                request.destinationAccountId(),
                request.amount(),
                idempotencyKey
        );

        TransferResponse response = TransferResponse.from(transfer);

        URI location = URI.create("/api/v1/transfers/" + transfer.getId());

        return ResponseEntity
                .created(location)
                .body(response);
    }
}

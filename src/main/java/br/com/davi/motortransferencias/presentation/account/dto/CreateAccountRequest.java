package br.com.davi.motortransferencias.presentation.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateAccountRequest(

        @NotBlank(message = "Account number is required")
        @Size(max = 30, message = "Account number must have at most 30 characters")
        String accountNumber,

        @NotBlank(message = "Holder name is required")
        @Size(max = 150, message = "Holder name must have at most 150 characters")
        String holderName

) {
}
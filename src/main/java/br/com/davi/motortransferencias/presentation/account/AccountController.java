package br.com.davi.motortransferencias.presentation.account;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.account.entity.AccountBalance;
import br.com.davi.motortransferencias.domain.account.service.AccountBalanceService;
import br.com.davi.motortransferencias.domain.account.service.AccountService;
import br.com.davi.motortransferencias.presentation.account.dto.AccountBalanceResponse;
import br.com.davi.motortransferencias.presentation.account.dto.AccountResponse;
import br.com.davi.motortransferencias.presentation.account.dto.CreateAccountRequest;
import br.com.davi.motortransferencias.presentation.account.dto.DepositRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final AccountService accountService;
    private final AccountBalanceService accountBalanceService;

    public AccountController(AccountService accountService, AccountBalanceService accountBalanceService) {
        this.accountService = accountService;
        this.accountBalanceService = accountBalanceService;
    }

    @PostMapping
    public ResponseEntity<AccountResponse> createAccount(
            @Valid @RequestBody CreateAccountRequest request
    ) {
        Account account = accountService.createAccount(
                request.accountNumber(),
                request.holderName()
        );

        AccountResponse response = AccountResponse.from(account);

        URI location = URI.create("/api/v1/accounts/" + account.getId());

        return ResponseEntity
                .created(location)
                .body(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<AccountResponse> getAccount(
            @PathVariable Long id
    ) {
        Account account = accountService.getAccount(id);

        return ResponseEntity.ok(AccountResponse.from(account));
    }

    @GetMapping("/{id}/balance")
    public ResponseEntity<AccountBalanceResponse> getBalance(
            @PathVariable Long id
    ) {
        AccountBalance balance = accountBalanceService.getBalance(id);

        return ResponseEntity.ok(AccountBalanceResponse.from(balance));
    }

    @PostMapping("/{id}/deposits")
    public ResponseEntity<Void> deposit(
            @PathVariable Long id,
            @Valid @RequestBody DepositRequest request
    ) {
        accountBalanceService.deposit(id, request.amount());

        return ResponseEntity.noContent().build();
    }
}

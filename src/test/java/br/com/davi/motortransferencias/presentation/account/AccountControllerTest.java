
package br.com.davi.motortransferencias.presentation.account;

import br.com.davi.motortransferencias.domain.account.AccountStatus;
import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.account.entity.AccountBalance;
import br.com.davi.motortransferencias.domain.account.exception.AccountAlreadyExistsException;
import br.com.davi.motortransferencias.domain.account.exception.AccountBalanceNotFoundException;
import br.com.davi.motortransferencias.domain.account.exception.AccountNotFoundException;
import br.com.davi.motortransferencias.domain.account.service.AccountBalanceService;
import br.com.davi.motortransferencias.domain.account.service.AccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AccountController.class)
class AccountControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccountService accountService;

    @MockitoBean
    private AccountBalanceService accountBalanceService;

    @Test
    void shouldCreateAccountAndReturn201() throws Exception {

        Account account = org.mockito.Mockito.mock(Account.class);

        when(accountService.createAccount("12345", "Davi Tomas"))
                .thenReturn(account);

        when(account.getId()).thenReturn(1L);
        when(account.getAccountNumber()).thenReturn("12345");
        when(account.getHolderName()).thenReturn("Davi Tomas");
        when(account.getStatus()).thenReturn(AccountStatus.ACTIVE);
        when(account.getCreatedAt())
                .thenReturn(OffsetDateTime.parse("2026-12-04T10:00:00-03:00"));

        mockMvc.perform(post("/api/v1/accounts")
                        .contentType("application/json")
                        .content("""
                                {
                                    "accountNumber": "12345",
                                    "holderName": "Davi Tomas"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string(
                        "Location",
                        "/api/v1/accounts/1"
                ))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.accountNumber").value("12345"))
                .andExpect(jsonPath("$.holderName").value("Davi Tomas"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }


    @Test
    void shouldReturn400WhenAccountNumberIsBlank() throws Exception {

        mockMvc.perform(post("/api/v1/accounts")
                        .contentType("application/json")
                        .content("""
                            {
                                "accountNumber": "",
                                "holderName": "Davi Tomas"
                            }
                            """))
                .andExpect(status().isBadRequest());

        org.mockito.Mockito.verifyNoInteractions(accountService);
    }

    @Test
    void shouldReturn400WhenHolderNameIsBlank() throws Exception {

        mockMvc.perform(post("/api/v1/accounts")
                        .contentType("application/json")
                        .content("""
                            {
                                "accountNumber": "12345",
                                "holderName": ""
                            }
                            """))
                .andExpect(status().isBadRequest());

        org.mockito.Mockito.verifyNoInteractions(accountService);
    }


    @Test
    void shouldReturn409WhenAccountAlreadyExists() throws Exception {

        when(accountService.createAccount("12345", "Davi Tomas"))
                .thenThrow(new AccountAlreadyExistsException("12345"));

        mockMvc.perform(post("/api/v1/accounts")
                        .contentType("application/json")
                        .content("""
                            {
                                "accountNumber": "12345",
                                "holderName": "Davi Tomas"
                            }
                            """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message")
                        .value("Account number already exists: 12345"))
                .andExpect(jsonPath("$.path")
                        .value("/api/v1/accounts"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void shouldReturnAccountWhenIdExists() throws Exception {

        Account account = org.mockito.Mockito.mock(Account.class);

        when(accountService.getAccount(1L)).thenReturn(account);
        when(account.getId()).thenReturn(1L);
        when(account.getAccountNumber()).thenReturn("12345");
        when(account.getHolderName()).thenReturn("Davi Tomas");
        when(account.getStatus()).thenReturn(AccountStatus.ACTIVE);
        when(account.getCreatedAt())
                .thenReturn(OffsetDateTime.parse("2026-12-04T10:00:00-03:00"));

        mockMvc.perform(get("/api/v1/accounts/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.accountNumber").value("12345"))
                .andExpect(jsonPath("$.holderName").value("Davi Tomas"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void shouldReturn404WhenAccountDoesNotExist() throws Exception {

        when(accountService.getAccount(999L))
                .thenThrow(new AccountNotFoundException(999L));

        mockMvc.perform(get("/api/v1/accounts/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message")
                        .value("Account not found with ID: 999"))
                .andExpect(jsonPath("$.path").value("/api/v1/accounts/999"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void shouldReturnBalanceWhenAccountExists() throws Exception {

        AccountBalance balance = org.mockito.Mockito.mock(AccountBalance.class);

        when(accountBalanceService.getBalance(1L))
                .thenReturn(balance);

        when(balance.getAccountId()).thenReturn(1L);
        when(balance.getAvailableBalance())
                .thenReturn(new BigDecimal("500.00"));
        when(balance.getReservedBalance())
                .thenReturn(new BigDecimal("100.00"));
        when(balance.getUpdatedAt())
                .thenReturn(OffsetDateTime.parse("2026-12-04T10:00:00-03:00"));

        mockMvc.perform(get("/api/v1/accounts/1/balance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountId").value(1))
                .andExpect(jsonPath("$.availableBalance").value(500.00))
                .andExpect(jsonPath("$.reservedBalance").value(100.00))
                .andExpect(jsonPath("$.updatedAt").exists());
    }

    @Test
    void shouldReturn404WhenBalanceDoesNotExist() throws Exception {

        when(accountBalanceService.getBalance(999L))
                .thenThrow(new AccountBalanceNotFoundException(999L));

        mockMvc.perform(get("/api/v1/accounts/999/balance"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message")
                        .value("Account balance not found for account ID: 999"))
                .andExpect(jsonPath("$.path")
                        .value("/api/v1/accounts/999/balance"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void shouldReturn400WhenAccountIdIsInvalid() throws Exception {

        when(accountBalanceService.getBalance(0L))
                .thenThrow(new IllegalArgumentException(
                        "Account ID must be positive"
                ));

        mockMvc.perform(get("/api/v1/accounts/0/balance"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message")
                        .value("Account ID must be positive"));
    }
}

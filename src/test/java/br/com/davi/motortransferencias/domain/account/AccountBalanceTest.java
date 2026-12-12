package br.com.davi.motortransferencias.domain.account;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.account.entity.AccountBalance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class AccountBalanceTest {

    private AccountBalance balance;

    @BeforeEach
    void setUp() {
        Account account = new Account("123456", "Davi");
        balance = new AccountBalance(account);
    }

    @Test
    void shouldInitializeBalancesWithZero() {
        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(balance.getAvailableBalance())
        );

        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(balance.getReservedBalance())
        );
    }

    @Test
    void shouldReserveAmountSuccessfully() {
        balance.deposit(new BigDecimal("1000.00"));

        balance.reserve(new BigDecimal("300.00"));

        assertEquals(
                0,
                new BigDecimal("700.00").compareTo(balance.getAvailableBalance())
        );

        assertEquals(
                0,
                new BigDecimal("300.00").compareTo(balance.getReservedBalance())
        );
    }

    @Test
    void shouldRejectReservationWhenBalanceIsInsufficient() {
        balance.deposit(new BigDecimal("100.00"));

        assertThrows(
                IllegalArgumentException.class,
                () -> balance.reserve(new BigDecimal("200.00"))
        );
    }

    @Test
    void shouldRejectZeroOrNegativeReservation() {
        assertThrows(
                IllegalArgumentException.class,
                () -> balance.reserve(BigDecimal.ZERO)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> balance.reserve(new BigDecimal("-10.00"))
        );
    }

    @Test
    void shouldConsumeReservationSuccessfully() {
        balance.deposit(new BigDecimal("1000.00"));
        balance.reserve(new BigDecimal("300.00"));

        balance.consumeReservation(new BigDecimal("300.00"));

        assertEquals(
                0,
                new BigDecimal("700.00").compareTo(balance.getAvailableBalance())
        );

        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(balance.getReservedBalance())
        );
    }

    @Test
    void shouldRejectZeroOrNegativeReservationConsumption() {
        assertThrows(
                IllegalArgumentException.class,
                () -> balance.consumeReservation(BigDecimal.ZERO)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> balance.consumeReservation(new BigDecimal("-10.00"))
        );
    }

    @Test
    void shouldRejectNullReservationConsumption() {
        assertThrows(
                IllegalArgumentException.class,
                () -> balance.consumeReservation(null)
        );
    }

    @Test
    void shouldRejectReservationConsumptionWhenReservedBalanceIsInsufficient() {
        balance.deposit(new BigDecimal("100.00"));
        balance.reserve(new BigDecimal("50.00"));

        assertThrows(
                IllegalArgumentException.class,
                () -> balance.consumeReservation(new BigDecimal("60.00"))
        );

        assertEquals(
                0,
                new BigDecimal("50.00").compareTo(balance.getReservedBalance())
        );
    }

    @Test
    void shouldReleaseReservationSuccessfully() {
        balance.deposit(new BigDecimal("1000.00"));
        balance.reserve(new BigDecimal("300.00"));

        balance.releaseReservation(new BigDecimal("300.00"));

        assertEquals(
                0,
                new BigDecimal("1000.00").compareTo(balance.getAvailableBalance())
        );

        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(balance.getReservedBalance())
        );
    }

    @Test
    void shouldRejectZeroOrNegativeReservationRelease() {
        assertThrows(
                IllegalArgumentException.class,
                () -> balance.releaseReservation(BigDecimal.ZERO)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> balance.releaseReservation(new BigDecimal("-10.00"))
        );
    }

    @Test
    void shouldRejectNullReservationRelease() {
        assertThrows(
                IllegalArgumentException.class,
                () -> balance.releaseReservation(null)
        );
    }

    @Test
    void shouldRejectReservationReleaseWhenReservedBalanceIsInsufficient() {
        balance.deposit(new BigDecimal("100.00"));
        balance.reserve(new BigDecimal("50.00"));

        assertThrows(
                IllegalArgumentException.class,
                () -> balance.releaseReservation(new BigDecimal("60.00"))
        );

        assertEquals(
                0,
                new BigDecimal("50.00").compareTo(balance.getReservedBalance())
        );

        assertEquals(
                0,
                new BigDecimal("50.00").compareTo(balance.getAvailableBalance())
        );
    }
}
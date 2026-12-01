package com.example.accountservice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock private AccountRepository repository;
    @Mock private TransactionClient transactions;
    @Mock private KafkaTemplate<String, NotificationEvent> kafka;

    private AccountService service;

    @BeforeEach
    void setUp() {
        service = new AccountService(repository, transactions, kafka);
    }

    private static Account account(long id, long customerId, double balance, String number) {
        Account a = new Account();
        a.setId(id);
        a.setCustomerId(customerId);
        a.setBalance(balance);
        a.setAccountType("SAVINGS");
        a.setAccountNumber(number);
        return a;
    }

    @Test
    void listsTheOwnersAccounts() {
        when(repository.findByCustomerId(7L)).thenReturn(List.of(account(1, 7, 10, "CB1")));
        assertThat(service.list(7L)).hasSize(1);
        verify(repository, never()).findAll();
    }

    @Test
    void getsOnlyTheOwnersAccount() {
        when(repository.findById(1L)).thenReturn(Optional.of(account(1, 7, 10, "CB1")));
        when(repository.findById(9L)).thenReturn(Optional.empty());
        assertThat(service.get(1L, 7L).getAccountNumber()).isEqualTo("CB1");
        // Someone else's account looks exactly like a missing one.
        assertThatThrownBy(() -> service.get(1L, 8L))
                .isInstanceOf(AccountNotFoundException.class).hasMessage("Account 1 not found");
        assertThatThrownBy(() -> service.get(9L, 7L))
                .isInstanceOf(AccountNotFoundException.class).hasMessage("Account 9 not found");
    }

    @Test
    void openingWithADepositRecordsItAndNotifies() {
        when(repository.existsByAccountNumber(anyString())).thenReturn(true, false);
        when(repository.save(any(Account.class))).thenAnswer(inv -> {
            Account a = inv.getArgument(0);
            a.setId(5L);
            return a;
        });

        Account opened = service.open(7L, new OpenAccountRequest("SAVINGS", 1000.0));

        assertThat(opened.getAccountNumber()).matches("CB\\d{10}");
        assertThat(opened.getBalance()).isEqualTo(1000.0);
        assertThat(opened.getCreatedAt()).isNotNull();
        verify(repository, times(2)).existsByAccountNumber(anyString()); // retried after a clash
        verify(transactions).record(new TransactionRecord(5L, 1000.0, "CREDIT", "Opening deposit"));
        ArgumentCaptor<NotificationEvent> event = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(kafka).send(eq("account.created"), eq("5"), event.capture());
        assertThat(event.getValue().customerId()).isEqualTo(7L);
        assertThat(event.getValue().message()).isEqualTo("Your savings account " + opened.getAccountNumber() + " is open");
    }

    @Test
    void openingWithoutADepositStartsAtZeroAndRecordsNothing() {
        when(repository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));
        Account opened = service.open(7L, new OpenAccountRequest("CURRENT", null));
        assertThat(opened.getBalance()).isZero();
        verifyNoInteractions(transactions);
    }

    @Test
    void transferMovesMoneyRecordsBothSidesAndNotifiesBothCustomers() {
        Account from = account(1, 7, 500, "CB0000000001");
        Account to = account(2, 8, 100, "CB0000000002");
        when(repository.findById(1L)).thenReturn(Optional.of(from));
        when(repository.findByAccountNumber("CB0000000002")).thenReturn(Optional.of(to));

        Account result = service.transfer(7L, new TransferRequest(1L, " CB0000000002 ", 200.0, " Rent "));

        assertThat(result.getBalance()).isEqualTo(300.0);
        assertThat(to.getBalance()).isEqualTo(300.0);
        verify(repository).save(from);
        verify(repository).save(to);
        verify(transactions).record(new TransactionRecord(1L, 200.0, "DEBIT", "Transfer to CB0000000002 - Rent"));
        verify(transactions).record(new TransactionRecord(2L, 200.0, "CREDIT", "Transfer from CB0000000001 - Rent"));
        verify(kafka).send(eq("transaction.created"), eq("1"), eq(new NotificationEvent(7L, "TRANSFER_SENT", "200.00 sent to CB0000000002")));
        verify(kafka).send(eq("transaction.created"), eq("2"), eq(new NotificationEvent(8L, "TRANSFER_RECEIVED", "200.00 received from CB0000000001")));
    }

    @Test
    void transferBetweenOwnAccountsNotifiesOnce() {
        Account from = account(1, 7, 500, "CB1");
        Account to = account(2, 7, 0, "CB2");
        when(repository.findById(1L)).thenReturn(Optional.of(from));
        when(repository.findByAccountNumber("CB2")).thenReturn(Optional.of(to));

        service.transfer(7L, new TransferRequest(1L, "CB2", 50.0, null));

        verify(transactions).record(new TransactionRecord(1L, 50.0, "DEBIT", "Transfer to CB2"));
        verify(kafka, times(1)).send(anyString(), anyString(), any(NotificationEvent.class));
    }

    @Test
    void transferToAnUnknownNumberFails() {
        when(repository.findById(1L)).thenReturn(Optional.of(account(1, 7, 500, "CB1")));
        when(repository.findByAccountNumber("CB9")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.transfer(7L, new TransferRequest(1L, "CB9", 5.0, null)))
                .isInstanceOf(AccountNotFoundException.class).hasMessage("No account with number CB9");
    }

    @Test
    void transferToTheSameAccountFails() {
        Account a = account(1, 7, 500, "CB1");
        when(repository.findById(1L)).thenReturn(Optional.of(a));
        when(repository.findByAccountNumber("CB1")).thenReturn(Optional.of(a));
        assertThatThrownBy(() -> service.transfer(7L, new TransferRequest(1L, "CB1", 5.0, "")))
                .isInstanceOf(TransferException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void transferBeyondTheBalanceFailsWithoutChangingAnything() {
        Account from = account(1, 7, 50, "CB1");
        when(repository.findById(1L)).thenReturn(Optional.of(from));
        when(repository.findByAccountNumber("CB2")).thenReturn(Optional.of(account(2, 8, 0, "CB2")));

        assertThatThrownBy(() -> service.transfer(7L, new TransferRequest(1L, "CB2", 60.0, null)))
                .isInstanceOf(TransferException.class).hasMessage("Insufficient funds: available 50.00");
        assertThat(from.getBalance()).isEqualTo(50.0);
        verifyNoInteractions(transactions, kafka);
    }

    @Test
    void cannotTransferFromSomeoneElsesAccount() {
        Account victim = account(1, 8, 500, "CB1");
        when(repository.findById(1L)).thenReturn(Optional.of(victim));

        assertThatThrownBy(() -> service.transfer(7L, new TransferRequest(1L, "CB2", 100.0, null)))
                .isInstanceOf(AccountNotFoundException.class).hasMessage("Account 1 not found");
        assertThat(victim.getBalance()).isEqualTo(500.0);
        verify(repository, never()).save(any());
        verifyNoInteractions(transactions, kafka);
    }
}

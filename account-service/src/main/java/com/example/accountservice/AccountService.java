package com.example.accountservice;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.List;
import java.util.Locale;

@Service
public class AccountService {
    private static final Logger log = LoggerFactory.getLogger(AccountService.class);
    static final String ACCOUNT_TOPIC = "account.created";
    static final String TRANSACTION_TOPIC = "transaction.created";

    private final AccountRepository repository;
    private final TransactionClient transactions;
    private final KafkaTemplate<String, NotificationEvent> kafka;
    private final SecureRandom random = new SecureRandom();

    public AccountService(AccountRepository repository, TransactionClient transactions,
                          KafkaTemplate<String, NotificationEvent> kafka) {
        this.repository = repository;
        this.transactions = transactions;
        this.kafka = kafka;
    }

    public List<Account> list(Long customerId) {
        return customerId == null ? repository.findAll() : repository.findByCustomerId(customerId);
    }

    public Account get(Long id) {
        return repository.findById(id).orElseThrow(() -> new AccountNotFoundException("Account " + id + " not found"));
    }

    @Transactional
    public Account open(OpenAccountRequest request) {
        Account account = new Account();
        account.setCustomerId(request.customerId());
        account.setAccountType(request.accountType());
        account.setBalance(request.initialDeposit() == null ? 0.0 : request.initialDeposit());
        account.setAccountNumber(newAccountNumber());
        Account saved = repository.save(account);
        log.info("Opened {} account {} for customer {}", saved.getAccountType(), saved.getAccountNumber(), saved.getCustomerId());

        if (saved.getBalance() > 0) {
            transactions.record(new TransactionRecord(saved.getId(), saved.getBalance(), "CREDIT", "Opening deposit"));
        }
        kafka.send(ACCOUNT_TOPIC, String.valueOf(saved.getId()), new NotificationEvent(saved.getCustomerId(), "ACCOUNT_CREATED",
                String.format(Locale.ROOT, "Your %s account %s is open", saved.getAccountType().toLowerCase(Locale.ROOT), saved.getAccountNumber())));
        return saved;
    }

    /**
     * Moves money between two accounts. Both balances change in one database
     * transaction; the history entries are recorded in transaction-service
     * before it commits, so a failure there rolls the balances back.
     */
    @Transactional
    public Account transfer(TransferRequest request) {
        Account from = get(request.fromAccountId());
        Account to = repository.findByAccountNumber(request.toAccountNumber().trim())
                .orElseThrow(() -> new AccountNotFoundException("No account with number " + request.toAccountNumber()));
        if (from.getId().equals(to.getId())) {
            throw new TransferException("Choose a different account to transfer to");
        }
        double amount = request.amount();
        if (from.getBalance() < amount) {
            throw new TransferException(String.format(Locale.ROOT, "Insufficient funds: available %.2f", from.getBalance()));
        }

        from.setBalance(from.getBalance() - amount);
        to.setBalance(to.getBalance() + amount);
        repository.save(from);
        repository.save(to);

        String note = request.description() == null || request.description().isBlank() ? "" : " - " + request.description().trim();
        transactions.record(new TransactionRecord(from.getId(), amount, "DEBIT", "Transfer to " + to.getAccountNumber() + note));
        transactions.record(new TransactionRecord(to.getId(), amount, "CREDIT", "Transfer from " + from.getAccountNumber() + note));

        kafka.send(TRANSACTION_TOPIC, String.valueOf(from.getId()), new NotificationEvent(from.getCustomerId(), "TRANSFER_SENT",
                String.format(Locale.ROOT, "%.2f sent to %s", amount, to.getAccountNumber())));
        if (!to.getCustomerId().equals(from.getCustomerId())) {
            kafka.send(TRANSACTION_TOPIC, String.valueOf(to.getId()), new NotificationEvent(to.getCustomerId(), "TRANSFER_RECEIVED",
                    String.format(Locale.ROOT, "%.2f received from %s", amount, from.getAccountNumber())));
        }
        log.info("Transferred {} from {} to {}", amount, from.getAccountNumber(), to.getAccountNumber());
        return from;
    }

    private String newAccountNumber() {
        String number;
        do {
            number = String.format(Locale.ROOT, "CB%010d", Math.floorMod(random.nextLong(), 10_000_000_000L));
        } while (repository.existsByAccountNumber(number));
        return number;
    }
}

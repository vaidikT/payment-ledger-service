package io.github.vaidikt.ledger.ledger.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.github.vaidikt.ledger.account.domain.Account;
import io.github.vaidikt.ledger.ledger.domain.LedgerEntry;
import io.github.vaidikt.ledger.ledger.domain.LedgerEntryRepository;
import io.github.vaidikt.ledger.shared.money.Money;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The double-entry core: every money movement is one debit and one equal credit.
 * <p>
 * Callers must already hold row locks on both accounts and run inside their own transaction,
 * so the balance updates, the entries and the transfer record commit or roll back together.
 * {@link Propagation#MANDATORY} turns a missing transaction into an immediate error instead
 * of a silent partial write.
 */
@Service
public class LedgerPostingService {

    private final LedgerEntryRepository entries;
    private final Clock clock;

    public LedgerPostingService(LedgerEntryRepository entries, Clock clock) {
        this.entries = entries;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Posting post(UUID transferId, Account source, Account destination, Money amount) {
        if (source.getId().equals(destination.getId())) {
            throw new IllegalArgumentException("Source and destination must be different accounts");
        }
        Instant now = clock.instant();

        // Debit first: if the source cannot cover the amount, nothing has changed yet.
        source.debit(amount);
        destination.credit(amount);

        LedgerEntry debit = LedgerEntry.debit(transferId, source, amount, now);
        LedgerEntry credit = LedgerEntry.credit(transferId, destination, amount, now);
        entries.saveAll(List.of(debit, credit));
        return new Posting(debit, credit);
    }

    /** The two entries written for one money movement. */
    public record Posting(LedgerEntry debit, LedgerEntry credit) {
    }
}

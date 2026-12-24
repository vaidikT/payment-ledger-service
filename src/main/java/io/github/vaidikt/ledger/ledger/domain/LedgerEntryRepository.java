package io.github.vaidikt.ledger.ledger.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {

    Page<LedgerEntry> findByAccountId(UUID accountId, Pageable pageable);

    List<LedgerEntry> findByTransferId(UUID transferId);

    /** Recomputes an account's balance from scratch: credits minus debits. */
    @Query(nativeQuery = true, value = """
            select coalesce(sum(case when direction = 'CREDIT' then amount else -amount end), 0)
            from ledger_entries
            where account_id = :accountId
            """)
    BigDecimal sumSignedAmountsByAccount(@Param("accountId") UUID accountId);

    /** Every transfer posts one debit and one equal credit, so this must always be exactly zero. */
    @Query(nativeQuery = true, value = """
            select coalesce(sum(case when direction = 'CREDIT' then amount else -amount end), 0)
            from ledger_entries
            where currency = :currency
            """)
    BigDecimal sumSignedAmountsByCurrency(@Param("currency") String currency);

    /** Sum of the cached balances on the accounts table; must also be zero per currency. */
    @Query(nativeQuery = true, value = """
            select coalesce(sum(balance), 0)
            from accounts
            where currency = :currency
            """)
    BigDecimal sumAccountBalancesByCurrency(@Param("currency") String currency);
}

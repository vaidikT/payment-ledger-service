package io.github.vaidikt.ledger.account.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    Optional<Account> findByTypeAndCurrency(AccountType type, String currency);

    boolean existsByTypeAndCurrency(AccountType type, String currency);

    /**
     * Only the id, not the entity: money-moving code must load accounts through
     * {@link #findAllByIdForUpdate}, never from an earlier unlocked read that could be stale.
     */
    @Query("select a.id from Account a where a.type = :type and a.currency = :currency")
    Optional<UUID> findIdByTypeAndCurrency(@Param("type") AccountType type, @Param("currency") String currency);

    /**
     * Locks the given accounts with {@code SELECT ... FOR UPDATE}, always in id order.
     * <p>
     * Taking locks in one global order means two transfers between the same pair of accounts
     * (A to B and B to A) can never wait on each other, so they cannot deadlock.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id in :ids order by a.id")
    List<Account> findAllByIdForUpdate(@Param("ids") Collection<UUID> ids);
}

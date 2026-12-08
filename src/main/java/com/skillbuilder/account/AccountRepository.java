package com.skillbuilder.account;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.Repository;

interface AccountRepository extends Repository<Account, UUID> {

    Optional<Account> findByEmail(String email);

    /** The database settles two requests arriving at once: the second one inserts nothing. */
    @Modifying
    @Query("insert into accounts (id, email) values (:id, :email) on conflict (email) do nothing")
    void insertIfMissing(UUID id, String email);
}

package com.skillbuilder.account;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Expects emails already trimmed and lowercased. */
@Service
class AccountService {

    private final AccountRepository accounts;

    AccountService(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Transactional
    void createIfMissing(String email) {
        accounts.insertIfMissing(UUID.randomUUID(), email);
    }

    Account get(String email) {
        return accounts.findByEmail(email).orElseThrow();
    }
}

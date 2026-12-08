package com.skillbuilder.account;

import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("accounts")
record Account(@Id UUID id, String email) {
}

package com.skillbuilder.goal;

import java.time.Instant;

import org.springframework.data.relational.core.mapping.Table;

/** The goal row of one user. Its roles, stacks and skills are in tables of their own. */
@Table("goals")
record Goal(String summary, Instant createdAt, Instant updatedAt) {
}

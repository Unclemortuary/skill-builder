package com.skillbuilder.profile;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param maxLookupsPerTurn how many catalog lookups the agent may make in one turn
 * @param dailyTurnLimit    how many turns all accounts together may use in a day, counted in UTC
 */
@ConfigurationProperties("skillbuilder.profile-agent")
record ProfileAgentProperties(int maxLookupsPerTurn, int dailyTurnLimit) {
}

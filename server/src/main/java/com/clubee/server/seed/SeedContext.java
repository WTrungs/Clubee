package com.clubee.server.seed;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class SeedContext {

	private final Map<String, UUID> accounts = new HashMap<>();

	private final Map<String, UUID> clubs = new HashMap<>();

	private final Map<String, UUID> terms = new HashMap<>();

	private final Map<String, UUID> departments = new HashMap<>();

	private final Map<String, UUID> customRoles = new HashMap<>();

	private final Map<String, UUID> events = new HashMap<>();

	private final Map<String, UUID> subcommittees = new HashMap<>();

	private final Map<String, UUID> sessions = new HashMap<>();

	private final Map<String, UUID> tasks = new HashMap<>();

	private final Map<String, UUID> assets = new HashMap<>();

	private final Map<String, UUID> funds = new HashMap<>();

	private final Map<String, UUID> registrations = new HashMap<>();

	public void putAccount(String email, UUID id) {
		accounts.put(email, id);
	}

	public Optional<UUID> findAccount(String email) {
		return Optional.ofNullable(accounts.get(email));
	}

	public UUID account(String email) {
		return findAccount(email).orElseThrow(() -> new IllegalStateException("Missing seeded account: " + email));
	}

	public void putClub(String key, UUID id) {
		clubs.put(key, id);
	}

	public Optional<UUID> findClub(String key) {
		return Optional.ofNullable(clubs.get(key));
	}

	public UUID club(String key) {
		return findClub(key).orElseThrow(() -> new IllegalStateException("Missing seeded club: " + key));
	}

	public void putTerm(String key, UUID id) {
		terms.put(key, id);
	}

	public Optional<UUID> findTerm(String key) {
		return Optional.ofNullable(terms.get(key));
	}

	public UUID term(String key) {
		return findTerm(key).orElseThrow(() -> new IllegalStateException("Missing seeded term: " + key));
	}

	public void putDepartment(String key, UUID id) {
		departments.put(key, id);
	}

	public Optional<UUID> findDepartment(String key) {
		return Optional.ofNullable(departments.get(key));
	}

	public UUID department(String key) {
		return findDepartment(key).orElseThrow(() -> new IllegalStateException("Missing seeded department: " + key));
	}

	public void putCustomRole(String key, UUID id) {
		customRoles.put(key, id);
	}

	public Optional<UUID> findCustomRole(String key) {
		return Optional.ofNullable(customRoles.get(key));
	}

	public void putEvent(String key, UUID id) {
		events.put(key, id);
	}

	public Optional<UUID> findEvent(String key) {
		return Optional.ofNullable(events.get(key));
	}

	public UUID event(String key) {
		return findEvent(key).orElseThrow(() -> new IllegalStateException("Missing seeded event: " + key));
	}

	public void putSubcommittee(String key, UUID id) {
		subcommittees.put(key, id);
	}

	public Optional<UUID> findSubcommittee(String key) {
		return Optional.ofNullable(subcommittees.get(key));
	}

	public UUID subcommittee(String key) {
		return findSubcommittee(key)
			.orElseThrow(() -> new IllegalStateException("Missing seeded subcommittee: " + key));
	}

	public void putSession(String key, UUID id) {
		sessions.put(key, id);
	}

	public Optional<UUID> findSession(String key) {
		return Optional.ofNullable(sessions.get(key));
	}

	public UUID session(String key) {
		return findSession(key).orElseThrow(() -> new IllegalStateException("Missing seeded session: " + key));
	}

	public void putTask(String key, UUID id) {
		tasks.put(key, id);
	}

	public Optional<UUID> findTask(String key) {
		return Optional.ofNullable(tasks.get(key));
	}

	public void putAsset(String key, UUID id) {
		assets.put(key, id);
	}

	public Optional<UUID> findAsset(String key) {
		return Optional.ofNullable(assets.get(key));
	}

	public void putFund(String key, UUID id) {
		funds.put(key, id);
	}

	public Optional<UUID> findFund(String key) {
		return Optional.ofNullable(funds.get(key));
	}

	public void putRegistration(String key, UUID id) {
		registrations.put(key, id);
	}

	public Optional<UUID> findRegistration(String key) {
		return Optional.ofNullable(registrations.get(key));
	}

}

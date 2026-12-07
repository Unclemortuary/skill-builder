#!/bin/bash
# Tests for the pre-commit hook. Run with: bash .githooks/pre-commit.test.sh
# Each test runs real commits in its own throwaway repository.

hooks_dir=$(cd "$(dirname "$0")" && pwd)

# Keep the developer's own Git settings out of the tests.
export GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_SYSTEM=/dev/null

# Fake secrets are joined at runtime so that this file passes the hook itself.
fake_anthropic_key() {
  local a=Qm7xR2vLp9TzK4wNc8YbH3sDf6GjA1e b=Uo5iXqW0rMtZ7nBkV2yCh9PdS4gFl8J c=aE3uT6oIx1QwR5mNz0LpK7vYb2HcD9s
  printf 'sk-ant-%s-%s%s%sAA' api03 "$a" "$b" "$c"
}

fake_private_key() {
  local label='PRIVATE KEY'
  printf -- '-----BEGIN RSA %s-----\n' "$label"
  printf '%s\n' Qm7xR2vLp9TzK4wNc8YbH3sDf6GjA1eUo5iXqW0rMtZ7nBkV2yCh9PdS4gFl8J \
    aE3uT6oIx1QwR5mNz0LpK7vYb2HcD9sGf4JtU8iOe1AqS6dZr3XwC5nMkP0hVy
  printf -- '-----END RSA %s-----\n' "$label"
}

# stage <path> <content>
stage() {
  mkdir -p "$(dirname "$1")"
  printf '%s\n' "$2" >"$1"
  git add -f -- "$1"
}

# Sets $output and $status.
commit() {
  output=$(git commit -m test 2>&1)
  status=$?
}

fail() {
  printf '%s\n--- commit output ---\n%s\n' "$1" "$output"
  exit 1
}

# assert_blocked <text the message must contain>
assert_blocked() {
  [[ $status -ne 0 ]] || fail "expected the commit to be blocked"
  [[ $output == *"$1"* ]] || fail "expected the message to mention: $1"
}

assert_allowed() {
  [[ $status -eq 0 ]] || fail "expected the commit to be allowed"
}

blocks_file() {
  stage "$1" 'nothing secret here'
  commit
  assert_blocked "$1"
}

test_blocks_env_file() { blocks_file .env; }
test_blocks_env_variant() { blocks_file .env.production; }
test_blocks_nested_env_file() { blocks_file frontend/.env; }
test_blocks_pem_file() { blocks_file server.pem; }
test_blocks_key_file() { blocks_file server.key; }
test_blocks_p12_keystore() { blocks_file src/main/resources/keystore.p12; }
test_blocks_jks_keystore() { blocks_file truststore.jks; }
test_blocks_rsa_ssh_key() { blocks_file id_rsa; }
test_blocks_ed25519_ssh_key() { blocks_file id_ed25519; }

test_allows_env_example() {
  stage .env.example 'ANTHROPIC_API_KEY=your-key-here'
  commit
  assert_allowed
}

test_allows_ordinary_source_file() {
  stage src/App.java 'class App {}'
  commit
  assert_allowed
}

test_blocks_anthropic_key_in_java_file() {
  stage src/App.java "class App { String apiKey = \"$(fake_anthropic_key)\"; }"
  commit
  assert_blocked src/App.java
}

test_blocks_private_key_in_text_file() {
  stage notes.txt "$(fake_private_key)"
  commit
  assert_blocked notes.txt
}

test_allows_key_read_from_environment() {
  stage src/main/resources/application.yaml 'anthropic:
  api-key: ${ANTHROPIC_API_KEY}'
  commit
  assert_allowed
}

test_blocks_secret_that_is_staged_but_removed_from_disk() {
  stage config.txt "ANTHROPIC_API_KEY=$(fake_anthropic_key)"
  echo clean >config.txt
  commit
  assert_blocked config.txt
}

test_allows_deleting_a_committed_env_file() {
  stage .env 'A=1'
  git commit -q --no-verify -m 'add .env'
  git rm -q .env
  commit
  assert_allowed
}

test_blocks_when_scanner_is_missing() {
  stage src/App.java 'class App {}'
  PATH=/usr/bin:/bin commit
  assert_blocked 'brew install betterleaks'
}

test_does_not_print_the_secret() {
  local secret
  secret=$(fake_anthropic_key)
  stage config.txt "ANTHROPIC_API_KEY=$secret"
  commit
  assert_blocked config.txt
  [[ $output != *"$secret"* ]] || fail "the secret was printed"
}

run() (
  repo=$(mktemp -d) || exit 1
  trap 'rm -rf "$repo"' EXIT
  cd "$repo" || exit 1
  git init -q
  git config user.name test
  git config user.email test@example.com
  git config core.hooksPath "$hooks_dir"
  "$1"
)

failed=0
for name in $(compgen -A function test_); do
  if result=$(run "$name"); then
    echo "PASS $name"
  else
    echo "FAIL $name"
    echo "$result" | sed 's/^/     /'
    failed=$((failed + 1))
  fi
done

echo
echo "$failed failed"
[[ $failed -eq 0 ]]

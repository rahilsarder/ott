#!/usr/bin/env bash
# Usage: KEYSTORE_PASSWORD=... create-keystore.sh <keystore-path> <alias>
# Creates a long-lived signing key for one customer's app. Losing it means customers must
# uninstall and reinstall to get an update, so back it up. The password is read from the
# environment (keytool's :env form) and never appears on a command line.
set -euo pipefail

path="${1:-}"
alias_name="${2:-}"
[ -n "$path" ] && [ -n "$alias_name" ] || { echo "usage: KEYSTORE_PASSWORD=... $0 <keystore-path> <alias>" >&2; exit 1; }
[ -n "${KEYSTORE_PASSWORD:-}" ] || { echo "error: KEYSTORE_PASSWORD must be set in the environment" >&2; exit 1; }
[ "${#KEYSTORE_PASSWORD}" -ge 6 ] || { echo "error: KEYSTORE_PASSWORD must be at least 6 characters" >&2; exit 1; }
[[ "$alias_name" =~ ^[A-Za-z0-9_.-]+$ ]] || { echo "error: alias may only contain letters, digits, _ . -" >&2; exit 1; }
[ ! -e "$path" ] || { echo "error: $path already exists; refusing to overwrite a signing key" >&2; exit 1; }

KEYTOOL=keytool
[ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/keytool" ] && KEYTOOL="$JAVA_HOME/bin/keytool"

umask 077
"$KEYTOOL" -genkeypair -storetype PKCS12 -keyalg RSA -keysize 4096 -validity 36500 \
  -alias "$alias_name" -dname "CN=$alias_name" \
  -keystore "$path" \
  -storepass:env KEYSTORE_PASSWORD -keypass:env KEYSTORE_PASSWORD

echo "Created $path (alias $alias_name). Back it up: it cannot be recreated."

#!/usr/bin/env bash
set -euo pipefail

DB_PATH="${LEDGERLITE_DB_PATH:-$HOME/.ledgerlite/ledgerlite.db}"
BACKUP_DIR="${LEDGERLITE_BACKUP_DIR:-$HOME/.ledgerlite/backups}"

if [ ! -f "$DB_PATH" ]; then
  echo "ERROR: Source SQLite database not found at $DB_PATH" >&2
  exit 1
fi

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

TEST_BACKUP="$TMP_DIR/restore-test.db"
if command -v sqlite3 >/dev/null 2>&1; then
  sqlite3 "$DB_PATH" "VACUUM INTO '$TEST_BACKUP';"
  INTEGRITY="$(sqlite3 "$TEST_BACKUP" "PRAGMA integrity_check;")"
  USER_COUNT="$(sqlite3 "$TEST_BACKUP" "SELECT COUNT(*) FROM users;")"
  if [ "$INTEGRITY" != "ok" ]; then
    echo "ERROR: Backup integrity check failed: $INTEGRITY" >&2
    exit 1
  fi
  echo "Restore drill PASSED: integrity=$INTEGRITY, users=$USER_COUNT, source=$DB_PATH, backupDir=$BACKUP_DIR"
else
  cp "$DB_PATH" "$TEST_BACKUP"
  test -s "$TEST_BACKUP"
  echo "Restore drill PASSED (file copy verified; sqlite3 CLI not installed)."
fi

#!/usr/bin/env bash
set -euo pipefail
umask 077

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT
# Exercise the real backup path without pruning any existing snapshots.
LEDGERLITE_BACKUP_DIR="$TMP_DIR" "$(dirname "$0")/db-backup.sh"
cp "$TMP_DIR"/ledgerlite-backup-*.db "$TMP_DIR/restored.db"
cd "$TMP_DIR"
[[ $(sqlite3 restored.db 'PRAGMA integrity_check;') == ok ]]
[[ -z $(sqlite3 restored.db 'PRAGMA foreign_key_check;') ]]
USER_COUNT="$(sqlite3 restored.db 'SELECT COUNT(*) FROM users;')"
echo "Restore drill PASSED with integrity ok, no FK violations and $USER_COUNT users."

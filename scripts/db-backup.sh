#!/usr/bin/env bash
set -euo pipefail

DB_PATH="${LEDGERLITE_DB_PATH:-$HOME/.ledgerlite/ledgerlite.db}"
BACKUP_DIR="${LEDGERLITE_BACKUP_DIR:-$HOME/.ledgerlite/backups}"
MAX_BACKUPS=5

if [ ! -f "$DB_PATH" ]; then
  echo "ERROR: SQLite database not found at $DB_PATH" >&2
  exit 1
fi

mkdir -p "$BACKUP_DIR"
STAMP="$(date +%Y%m%d-%H%M%S)"
TARGET="$BACKUP_DIR/ledgerlite-backup-${STAMP}.db"

if command -v sqlite3 >/dev/null 2>&1; then
  sqlite3 "$DB_PATH" "VACUUM INTO '$TARGET';"
else
  cp "$DB_PATH" "$TARGET"
fi

# Retain only latest 5 backups
ls -1t "$BACKUP_DIR"/ledgerlite-backup-*.db 2>/dev/null | tail -n +$((MAX_BACKUPS + 1)) | xargs -r rm -f

echo "Backup created: $TARGET"

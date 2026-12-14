#!/usr/bin/env bash
set -euo pipefail
umask 077

DB_PATH="${LEDGERLITE_DB_PATH:-$HOME/.ledgerlite/ledgerlite.db}"
BACKUP_DIR="${LEDGERLITE_BACKUP_DIR:-$HOME/.ledgerlite/backups}"
MAX_BACKUPS=5

if [ ! -f "$DB_PATH" ]; then
  echo "ERROR: SQLite database not found at $DB_PATH" >&2
  exit 1
fi

# A plain copy can miss committed writes in the WAL.
command -v sqlite3 >/dev/null || { echo "sqlite3 is required for a consistent backup" >&2; exit 1; }
mkdir -p "$BACKUP_DIR"
TARGET="$BACKUP_DIR/ledgerlite-backup-$(date +%Y%m%d-%H%M%S)-$$.db"
escaped=${TARGET//\'/\'\'}
sqlite3 "$DB_PATH" "VACUUM INTO '$escaped';"
[[ $(sqlite3 -readonly "$TARGET" 'PRAGMA integrity_check;') == ok ]]

# Sort by timestamp in the generated filename, preserving spaces and quotes.
backups=("$BACKUP_DIR"/ledgerlite-backup-????????-??????*.db)
for ((i=0; i<${#backups[@]}-MAX_BACKUPS; i++)); do
  if [[ ${backups[i]##*/} =~ ^ledgerlite-backup-[0-9]{8}-[0-9]{6}(-[0-9]+)?\.db$ ]]; then
    rm -f -- "${backups[i]}"
  fi
done
echo "Backup created: $TARGET"

-- Run in MySQL Workbench before installing the new WorkLogManagement.java.
-- Stop the Java app and other work-log writers while running this migration.
-- Adds one counter per work order; existing records and identifiers are retained.
USE G07_roadhaz;

-- Safe to rerun: do not recreate or reset an existing sequence counter.
SET @counter_exists = (
    SELECT COUNT(*)
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'workorder'
      AND column_name = 'lastlogseq'
);

SET @counter_ddl = IF(
    @counter_exists = 0,
    'ALTER TABLE workorder ADD COLUMN lastlogseq SMALLINT UNSIGNED NOT NULL DEFAULT 0',
    'SELECT ''The work-log sequence counter already exists.'' AS message'
);

PREPARE counter_statement FROM @counter_ddl;
EXECUTE counter_statement;
DEALLOCATE PREPARE counter_statement;

SET @previous_safe_updates = @@SQL_SAFE_UPDATES;
SET SQL_SAFE_UPDATES = 0;

-- Initialize from existing logs without ever lowering a saved counter.
-- This assumes no higher sequences were deleted before the counter existed.
-- If they were, seed lastlogseq from the highest historically allocated number.
START TRANSACTION;

UPDATE workorder w
JOIN (
    SELECT workno, MAX(logseq) AS highest_sequence
    FROM worklog
    GROUP BY workno
) l ON l.workno = w.workno
SET w.lastlogseq = l.highest_sequence
WHERE w.lastlogseq < l.highest_sequence;

COMMIT;

SET SQL_SAFE_UPDATES = @previous_safe_updates;

SELECT workno, status, lastlogseq, revno
FROM workorder
ORDER BY workno;

-- Keep this column in your group's final schema too:
-- lastlogseq SMALLINT UNSIGNED NOT NULL DEFAULT 0
-- All work-log creation/deletion must coordinate on the parent work-order lock.
-- Deleting a log must never decrease lastlogseq.

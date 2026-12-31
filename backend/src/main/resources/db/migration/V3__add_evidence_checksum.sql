-- Null for files uploaded before checksums were recorded.
ALTER TABLE evidence ADD COLUMN sha256 VARCHAR(64);

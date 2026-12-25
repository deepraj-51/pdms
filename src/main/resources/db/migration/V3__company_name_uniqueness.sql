-- Protect against simultaneous creates and renames, including case and padding differences.
CREATE UNIQUE INDEX uq_companies_normalized_name ON companies (lower(btrim(name)));

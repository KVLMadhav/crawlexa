CREATE TABLE capacity_leases (
 name VARCHAR(40) PRIMARY KEY,
 owner_id UUID NOT NULL,
 expires_at TIMESTAMPTZ NOT NULL
);

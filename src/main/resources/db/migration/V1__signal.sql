CREATE TABLE signal_users (
 id UUID PRIMARY KEY, email VARCHAR(254) UNIQUE NOT NULL, password_hash VARCHAR(100) NOT NULL,
 role VARCHAR(10) NOT NULL CHECK (role IN ('ADMIN','MEMBER')), created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE audits (
 id UUID PRIMARY KEY, owner_id UUID NOT NULL REFERENCES signal_users(id), url TEXT NOT NULL,
 exclusions JSONB NOT NULL DEFAULT '[]', idempotency_key VARCHAR(100) NOT NULL, request_hash CHAR(64) NOT NULL,
 status VARCHAR(20) NOT NULL DEFAULT 'QUEUED', stage TEXT NOT NULL DEFAULT 'Waiting for a worker',
 ai_status VARCHAR(24) NOT NULL DEFAULT 'NOT_REQUESTED', checkpoint JSONB NOT NULL DEFAULT '{}', report JSONB,
 advice JSONB, error_code VARCHAR(64), created_at TIMESTAMPTZ NOT NULL DEFAULT now(), updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 UNIQUE(owner_id,idempotency_key)
);
CREATE INDEX audits_owner_recent ON audits(owner_id,created_at DESC);
CREATE TABLE audit_jobs (
 id UUID PRIMARY KEY, audit_id UUID NOT NULL REFERENCES audits(id) ON DELETE CASCADE,
 kind VARCHAR(12) NOT NULL CHECK(kind IN ('MEASURE','RECOMMEND')), state VARCHAR(12) NOT NULL DEFAULT 'QUEUED',
 lease_id UUID, lease_until TIMESTAMPTZ, heartbeat TIMESTAMPTZ, attempts INTEGER NOT NULL DEFAULT 0,
 created_at TIMESTAMPTZ NOT NULL DEFAULT now(), UNIQUE(audit_id,kind)
);
CREATE INDEX jobs_claim ON audit_jobs(state,created_at);
CREATE TABLE origin_budget(origin TEXT PRIMARY KEY, next_request_at TIMESTAMPTZ NOT NULL);
CREATE TABLE ai_reservations (
 id UUID PRIMARY KEY, audit_id UUID REFERENCES audits(id) ON DELETE SET NULL,
 evidence_hash CHAR(64) NOT NULL, model TEXT NOT NULL, state VARCHAR(24) NOT NULL,
 reserved_input INTEGER NOT NULL, reserved_total INTEGER NOT NULL,
 actual_input INTEGER, actual_output INTEGER, actual_total INTEGER, provider_usage JSONB,
 created_at TIMESTAMPTZ NOT NULL DEFAULT now(), updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ai_quota_window ON ai_reservations(created_at);
CREATE TABLE advice_cache (
 cache_key CHAR(64) PRIMARY KEY, advice JSONB NOT NULL, expires_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE login_attempts (identity_hash CHAR(64) PRIMARY KEY, attempts INTEGER NOT NULL, window_start TIMESTAMPTZ NOT NULL);
CREATE TABLE spring_session (
 primary_id CHAR(36) NOT NULL PRIMARY KEY, session_id CHAR(36) NOT NULL UNIQUE,
 creation_time BIGINT NOT NULL, last_access_time BIGINT NOT NULL, max_inactive_interval INTEGER NOT NULL,
 expiry_time BIGINT NOT NULL, principal_name VARCHAR(100)
);
CREATE INDEX spring_session_expiry ON spring_session(expiry_time);
CREATE INDEX spring_session_principal ON spring_session(principal_name);
CREATE TABLE spring_session_attributes (
 session_primary_id CHAR(36) NOT NULL REFERENCES spring_session(primary_id) ON DELETE CASCADE,
 attribute_name VARCHAR(200) NOT NULL, attribute_bytes BYTEA NOT NULL,
 PRIMARY KEY(session_primary_id,attribute_name)
);

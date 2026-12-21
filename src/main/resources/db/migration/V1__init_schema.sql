-- SHA256 of every key
CREATE TABLE api_keys (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    key_hash CHAR(64) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- For each catch URL, we store calls e.g. /hooks/{token #} and forward it to target_url
CREATE TABLE endpoints ( 
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    token VARCHAR(64) NOT NULL UNIQUE,
    target_url TEXT NOT NULL,
    signing_secret TEXT,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE events (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    endpoint_id BIGINT NOT NULL REFERENCES endpoints(id) ON DELETE CASCADE,
    received_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    headers JSONB NOT NULL,
    content_type VARCHAR(255),
    body_raw TEXT NOT NULL,
    body_json JSONB,
    signature_valid BOOLEAN       
);
-- Display the latest calls for this catch URL:
CREATE INDEX idx_events_endpoint_received ON events (endpoint_id, received_at DESC);

-- Work queue for processing events
CREATE TABLE delivery_jobs ( 
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id BIGINT NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    target_url TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status in ('PENDING', 'SUCCEEDED', 'DEAD')),
    attempt_count INT NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Index for delivery jobs by status where whichever PENDING jobs are due right now
CREATE INDEX idx_jobs_due ON delivery_jobs (next_attempt_at) WHERE status = 'PENDING';
CREATE INDEX idx_jobs_event ON delivery_jobs (event_id);

-- 1 row for each delivery try & show full retry history
CREATE TABLE delivery_attempts (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    job_id BIGINT NOT NULL REFERENCES delivery_jobs(id) ON DELETE CASCADE,
    attempted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    response_code INT,
    duration_ms INT NOT NULL,
    error TEXT
);

CREATE INDEX idx_attempts_job ON delivery_attempts (job_id);

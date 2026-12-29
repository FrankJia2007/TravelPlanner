CREATE TABLE places (
    id UUID PRIMARY KEY,
    google_place_id TEXT UNIQUE,
    name VARCHAR(200) NOT NULL,
    category VARCHAR(20) NOT NULL CHECK (category IN ('attraction','restaurant','hotel','other')),
    address TEXT,
    city VARCHAR(100),
    lat DOUBLE PRECISION CHECK (lat BETWEEN -90 AND 90),
    lng DOUBLE PRECISION CHECK (lng BETWEEN -180 AND 180),
    tags TEXT[] NOT NULL DEFAULT '{}',
    resolved BOOLEAN NOT NULL,
    created_by UUID REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK ((resolved AND lat IS NOT NULL AND lng IS NOT NULL)
           OR (NOT resolved AND lat IS NULL AND lng IS NULL)),
    CHECK (google_place_id IS NOT NULL OR created_by IS NOT NULL)
);
CREATE INDEX places_creator_idx ON places (created_by);

ALTER TABLE trip_days ADD CONSTRAINT trip_days_hotel_place_fk
    FOREIGN KEY (hotel_place_id) REFERENCES places(id);

CREATE TABLE itinerary_items (
    id UUID PRIMARY KEY,
    trip_id UUID NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
    day_id UUID REFERENCES trip_days(id) ON DELETE SET NULL,
    place_id UUID REFERENCES places(id),
    type VARCHAR(20) NOT NULL CHECK (type IN ('attraction','restaurant','transport','custom','other')),
    title VARCHAR(200),
    start_time TIME,
    end_time TIME,
    est_cost NUMERIC CHECK (est_cost >= 0),
    transport_mode VARCHAR(20) CHECK (transport_mode IN ('WALK','DRIVE','TRANSIT','BICYCLE')),
    notes VARCHAR(1000),
    sort_order INTEGER NOT NULL CHECK (sort_order > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (start_time IS NULL OR end_time IS NULL OR start_time <> end_time)
);
CREATE INDEX itinerary_items_trip_day_idx ON itinerary_items (trip_id, day_id, sort_order);

CREATE TABLE trip_versions (
    trip_id UUID NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
    version_no INTEGER NOT NULL CHECK (version_no >= 1),
    source VARCHAR(20) NOT NULL CHECK (source IN ('manual_save','edit_basics','ai_generate','restore')),
    snapshot JSONB NOT NULL,
    created_by UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (trip_id, version_no)
);

CREATE TABLE ai_jobs (
    id UUID PRIMARY KEY,
    trip_id UUID NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
    type VARCHAR(10) NOT NULL CHECK (type IN ('generate','chat')),
    status VARCHAR(10) NOT NULL CHECK (status IN ('pending','running','succeeded','failed')),
    result JSONB,
    error_code VARCHAR(20) CHECK (error_code IN ('AI_FAILED','AI_TIMEOUT','AI_INVALID_OUTPUT')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    started_at TIMESTAMPTZ,
    finished_at TIMESTAMPTZ,
    CHECK ((status = 'succeeded') = (result IS NOT NULL)),
    CHECK ((status = 'failed') = (error_code IS NOT NULL))
);
CREATE UNIQUE INDEX ai_jobs_one_active_idx ON ai_jobs (trip_id)
    WHERE status IN ('pending','running');
CREATE INDEX ai_jobs_trip_created_idx ON ai_jobs (trip_id, created_at DESC);

-- Requires the Group 1 migration that creates users(id UUID).
CREATE TABLE trips (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(100) NOT NULL,
    city TEXT NOT NULL,
    city_place_id TEXT NOT NULL,
    city_lat DOUBLE PRECISION NOT NULL CHECK (city_lat BETWEEN -90 AND 90),
    city_lng DOUBLE PRECISION NOT NULL CHECK (city_lng BETWEEN -180 AND 180),
    timezone TEXT NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    traveler_count SMALLINT NOT NULL CHECK (traveler_count BETWEEN 1 AND 20),
    -- The HTTP contract sets a minimum but no maximum amount or decimal scale.
    budget_amount NUMERIC CHECK (budget_amount >= 0),
    currency CHAR(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    preferences JSONB NOT NULL DEFAULT '{}'::jsonb,
    version INTEGER NOT NULL DEFAULT 1 CHECK (version >= 1),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ,
    CHECK (end_date BETWEEN start_date AND start_date + 29)
);

CREATE INDEX trips_owner_updated_idx ON trips (owner_id, updated_at DESC)
    WHERE deleted_at IS NULL;

CREATE TABLE trip_days (
    id UUID PRIMARY KEY,
    trip_id UUID NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
    day_index SMALLINT NOT NULL CHECK (day_index BETWEEN 1 AND 30),
    date DATE NOT NULL,
    theme VARCHAR(100),
    -- TODO(trip): Add the places foreign key in the migration that creates places.
    hotel_place_id UUID,
    hotel_notes VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (trip_id, day_index)
);

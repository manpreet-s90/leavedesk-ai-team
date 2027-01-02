CREATE TABLE holiday (
    id UUID PRIMARY KEY,
    date DATE NOT NULL,
    name VARCHAR NOT NULL,
    CONSTRAINT holiday_date_unique UNIQUE (date)
);

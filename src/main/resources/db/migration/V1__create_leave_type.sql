CREATE TABLE leave_type (
    id UUID PRIMARY KEY,
    code VARCHAR NOT NULL,
    name VARCHAR NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE UNIQUE INDEX leave_type_code_upper_idx ON leave_type (UPPER(code));

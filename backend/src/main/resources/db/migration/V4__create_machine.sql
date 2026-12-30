CREATE TABLE machine (
    id           varchar(31) PRIMARY KEY,
    type         varchar(20) NOT NULL CHECK (type IN ('WASHER', 'STERILIZER')),
    api_key_hash varchar(64) UNIQUE,
    CHECK ((type = 'WASHER') = (api_key_hash IS NOT NULL))
);

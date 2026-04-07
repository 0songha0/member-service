CREATE TABLE member_privacy (
    member_id BIGINT PRIMARY KEY,
    name_encrypted VARCHAR(512) NOT NULL,
    phone_encrypted VARCHAR(512) NOT NULL,
    phone_hash VARCHAR(64) NOT NULL,
    birth_date_encrypted VARCHAR(512) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_privacy_member FOREIGN KEY (member_id) REFERENCES member(id),
    CONSTRAINT uk_member_privacy_phone_hash UNIQUE (phone_hash)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS cas_users (
    username VARCHAR(64) NOT NULL PRIMARY KEY,
    password VARCHAR(100) NOT NULL,
    disabled TINYINT(1) NOT NULL DEFAULT 0
);

INSERT INTO cas_users (username, password, disabled)
VALUES ('casuser', '$2b$10$JT2p/rrCmQCKSDv4Iwc2xutb21r6AkZizr3UlOZcZEnl/dWl6iF9i', 0)
ON DUPLICATE KEY UPDATE password = VALUES(password), disabled = VALUES(disabled);

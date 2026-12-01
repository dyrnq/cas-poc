CREATE TABLE IF NOT EXISTS casbin_rule (
    id INT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    ptype VARCHAR(100) NOT NULL,
    v0 VARCHAR(100),
    v1 VARCHAR(100),
    v2 VARCHAR(100),
    v3 VARCHAR(100),
    v4 VARCHAR(100),
    v5 VARCHAR(100),
    UNIQUE KEY casbin_rule_unique (ptype, v0, v1, v2, v3, v4, v5)
);

INSERT INTO casbin_rule (ptype, v0, v1, v2, v3, v4, v5)
VALUES
    ('p', 'admin', '/admin', 'GET', '', '', ''),
    ('p', 'viewer', '/viewer', 'GET', '', '', ''),
    ('g', 'casuser', 'admin', '', '', '', '')
ON DUPLICATE KEY UPDATE ptype = VALUES(ptype);

CREATE USER IF NOT EXISTS 'peerpay_user'@'localhost' IDENTIFIED BY 'pass';
CREATE USER IF NOT EXISTS 'peerpay_admin'@'localhost' IDENTIFIED BY 'pass';

GRANT SELECT, INSERT, UPDATE ON peerpay.* TO 'peerpay_user'@'localhost';
GRANT ALL PRIVILEGES ON peerpay.* TO 'peerpay_admin'@'localhost';

FLUSH PRIVILEGES;

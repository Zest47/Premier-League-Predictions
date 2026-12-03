CREATE UNIQUE INDEX ux_users_email_ignore_case
ON users (LOWER(TRIM(email)));
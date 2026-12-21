-- Deleting your own account deactivates it and clears its email, so the address
-- no longer identifies the person and can be used to sign up again. The column
-- was NOT NULL, which made every self-service deletion fail. Active accounts
-- still always have an email (registration requires one); the UNIQUE key allows
-- any number of NULLs.
ALTER TABLE user_account
    MODIFY email VARCHAR(150) NULL;

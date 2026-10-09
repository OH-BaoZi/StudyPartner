ALTER TABLE student
    ADD COLUMN role VARCHAR(16) NOT NULL DEFAULT 'STUDENT' AFTER status;

UPDATE student
SET role = 'STUDENT'
WHERE role IS NULL OR role NOT IN ('STUDENT', 'ADMIN');

-- Promote administrators explicitly after reviewing the account:
-- UPDATE student SET role = 'ADMIN' WHERE username = 'your-admin-username';

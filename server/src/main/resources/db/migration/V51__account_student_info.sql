ALTER TABLE account
	ADD COLUMN student_id VARCHAR(20),
	ADD COLUMN faculty_id VARCHAR(20),
	ADD COLUMN class_name VARCHAR(30),
	ADD CONSTRAINT account_student_ck CHECK (
		(student_id IS NULL AND faculty_id IS NULL AND class_name IS NULL)
		OR (student_id IS NOT NULL AND faculty_id IS NOT NULL AND class_name IS NOT NULL));

CREATE UNIQUE INDEX account_student_id_ux ON account (LOWER(student_id)) WHERE student_id IS NOT NULL;

DO $$ BEGIN
 IF EXISTS (SELECT 1 FROM groups) OR EXISTS (SELECT 1 FROM group_members) THEN
 RAISE EXCEPTION 'V14 requires empty legacy group tables'; END IF;
END $$;
ALTER TABLE groups ALTER COLUMN invitation_code SET NOT NULL;
ALTER TABLE group_members ADD COLUMN role VARCHAR(20) NOT NULL DEFAULT 'MEMBER' CHECK (role IN ('OWNER','MODERATOR','MEMBER'));
CREATE UNIQUE INDEX ux_group_moderator ON group_members(group_id) WHERE role='MODERATOR';
CREATE UNIQUE INDEX ux_group_owner_member ON group_members(group_id) WHERE role='OWNER';
CREATE INDEX ix_group_members_user_role ON group_members(user_id,role);

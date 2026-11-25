BEGIN;

CREATE TEMP TABLE e2e_managers ON COMMIT DROP AS
    SELECT id FROM app_managers WHERE email LIKE '%@e2e.test';

CREATE TEMP TABLE e2e_apps ON COMMIT DROP AS
    SELECT DISTINCT app_id AS id FROM app_memberships
    WHERE app_manager_id IN (SELECT id FROM e2e_managers);

DELETE FROM audit_events
    WHERE app_id IN (SELECT id FROM e2e_apps)
       OR actor IN (SELECT 'APP_MANAGER:' || id FROM e2e_managers);
DELETE FROM mail_outbox WHERE recipient LIKE '%@e2e.test';
DELETE FROM refresh_tokens
    WHERE app_id IN (SELECT id FROM e2e_apps)
       OR app_manager_id IN (SELECT id FROM e2e_managers);
DELETE FROM users WHERE app_id IN (SELECT id FROM e2e_apps);
UPDATE tenants SET default_role_id = NULL WHERE app_id IN (SELECT id FROM e2e_apps);
DELETE FROM roles WHERE app_id IN (SELECT id FROM e2e_apps);
DELETE FROM tenants WHERE app_id IN (SELECT id FROM e2e_apps);
DELETE FROM role_templates WHERE app_id IN (SELECT id FROM e2e_apps);
DELETE FROM permissions WHERE app_id IN (SELECT id FROM e2e_apps);
DELETE FROM clients WHERE app_id IN (SELECT id FROM e2e_apps);
DELETE FROM signing_keys WHERE app_id IN (SELECT id FROM e2e_apps);
DELETE FROM app_memberships
    WHERE app_id IN (SELECT id FROM e2e_apps)
       OR app_manager_id IN (SELECT id FROM e2e_managers);
DELETE FROM apps WHERE id IN (SELECT id FROM e2e_apps);
DELETE FROM app_managers WHERE id IN (SELECT id FROM e2e_managers);

COMMIT;

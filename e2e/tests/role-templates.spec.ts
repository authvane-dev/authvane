import { test, expect } from '../support/fixtures';
import {
  createConfidentialClient,
  createOwnerWithApp,
  createPermission,
  createRoleTemplate,
  createTenant,
  waitForAuditEvent,
} from '../support/scenario';
import { chooseRowAction, openWithPlatformSession } from '../support/browser';
import { uniqueSlug } from '../support/ids';

test('TPL-01 creates a role template with permissions', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const perm1 = await createPermission(api, ctx, 'invoice:read', 'Invoices');
  const perm2 = await createPermission(api, ctx, 'invoice:write', 'Invoices');

  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/role-templates`,
  );
  await page.getByRole('button', { name: 'Create role template', exact: true }).click();

  const dialog = page.getByRole('dialog', { name: 'Create role template', exact: true });
  await dialog.getByLabel(/Template name/).fill('EDITOR');

  // Select checkboxes for both permissions
  await dialog.getByRole('checkbox', { name: /^invoice:read/ }).check();
  await dialog.getByRole('checkbox', { name: /^invoice:write/ }).check();

  await dialog.getByRole('button', { name: 'Create template', exact: true }).click();

  await expect(page.getByRole('row', { name: /EDITOR/ })).toBeVisible();

  const listRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/role-templates?size=100`,
    ctx.owner.tokens.accessToken,
  );
  const listBody = (await listRes.json()) as {
    content: Array<{ name: string; permissionIds: string[] }>;
  };
  const tpl = listBody.content.find((t) => t.name === 'EDITOR');
  expect(tpl).toBeTruthy();
  expect(tpl!.permissionIds).toContain(perm1.id);
  expect(tpl!.permissionIds).toContain(perm2.id);

  await waitForAuditEvent(api, ctx.owner.tokens.accessToken, ctx.app.id, 'ROLE_TEMPLATE_CREATED');
});

test('TPL-02 copies role templates into a new tenant', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const client = await createConfidentialClient(api, ctx);
  const manualPerm = await createPermission(api, ctx, 'manual:perm', 'ManualGroup');

  await api.syncPermissions(ctx.app.slug, { clientId: client.clientId, secret: client.secret }, [
    { name: 'code:keep', group: 'CodeGroup' },
    { name: 'code:drop', group: 'CodeGroup' },
  ]);

  const permsRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/permissions?size=100`,
    ctx.owner.tokens.accessToken,
  );
  const permsList = (await permsRes.json()) as {
    content: Array<{ id: string; name: string }>;
  };
  const permKeep = permsList.content.find((p) => p.name === 'code:keep')!;
  const permDrop = permsList.content.find((p) => p.name === 'code:drop')!;

  await createRoleTemplate(api, ctx, 'EDITOR', [manualPerm.id, permKeep.id, permDrop.id]);

  // Deprecate code:drop
  await api.syncPermissions(ctx.app.slug, { clientId: client.clientId, secret: client.secret }, [
    { name: 'code:keep', group: 'CodeGroup' },
  ]);

  // Step 1: Create tenant in UI
  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/tenants`,
  );
  await page.getByRole('button', { name: 'Create tenant', exact: true }).first().click();

  const tenantDialog = page.getByRole('dialog', { name: 'Create tenant', exact: true });
  const tenantSlug = uniqueSlug('t');
  await tenantDialog.getByLabel(/Tenant name/).fill('Tenant TPL');
  await tenantDialog.getByLabel('Slug *', { exact: true }).fill(tenantSlug);
  await tenantDialog.getByRole('button', { name: 'Create tenant', exact: true }).click();

  // Step 2: Click tenant name and open Roles tab
  const tenantRow = page.getByRole('row', { name: new RegExp(tenantSlug) });
  await tenantRow.getByRole('link', { name: 'Tenant TPL' }).click();

  await page.getByLabel('Tenant sections').getByRole('link', { name: 'Roles' }).click();

  const tmRow = page.getByRole('row', { name: /TENANT_MANAGER/ });
  await expect(tmRow.getByText('Built-in', { exact: true })).toBeVisible();
  await expect(page.getByRole('row', { name: /EDITOR/ })).toBeVisible();

  // Verify roles in API
  const tenantsRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/tenants?size=100`,
    ctx.owner.tokens.accessToken,
  );
  const tenantsList = (await tenantsRes.json()) as {
    content: Array<{ id: string; slug: string }>;
  };
  const createdTenant = tenantsList.content.find((t) => t.slug === tenantSlug)!;

  const rolesRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/tenants/${createdTenant.id}/roles?size=100`,
    ctx.owner.tokens.accessToken,
  );
  const rolesList = (await rolesRes.json()) as {
    content: Array<{ id: string; name: string }>;
  };
  const editorRoleHeader = rolesList.content.find((r) => r.name === 'EDITOR');
  expect(editorRoleHeader).toBeTruthy();

  const roleDetailRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/tenants/${createdTenant.id}/roles/${editorRoleHeader!.id}`,
    ctx.owner.tokens.accessToken,
  );
  const editorRole = (await roleDetailRes.json()) as {
    name: string;
    permissions: Array<{ name: string }>;
  };
  const permNames = editorRole.permissions.map((p) => p.name);
  expect(permNames).toContain('manual:perm');
  expect(permNames).toContain('code:keep');
  expect(permNames).not.toContain('code:drop');
});

test('TPL-03 does not change existing tenants when a template changes', async ({ page, api }) => {
  const ctx = await createOwnerWithApp(api);
  const perm1 = await createPermission(api, ctx, 'p1:read', 'Group');
  const perm2 = await createPermission(api, ctx, 'p2:write', 'Group');

  await createRoleTemplate(api, ctx, 'EDITOR', [perm1.id, perm2.id]);
  const tenantA = await createTenant(api, ctx);

  // Step 1: Edit role template in UI
  await openWithPlatformSession(
    page,
    ctx.owner.tokens.refreshToken,
    `/admin/apps/${ctx.app.id}/role-templates`,
  );
  await chooseRowAction(page, 'Actions for EDITOR', 'Edit');

  const editDialog = page.getByRole('dialog', { name: 'Edit role template', exact: true });
  await editDialog.getByLabel(/Template name/).fill('EDITOR_V2');
  // Uncheck second permission
  await editDialog.getByRole('checkbox', { name: /^p2:write/ }).uncheck();
  await editDialog.getByRole('button', { name: 'Save changes', exact: true }).click();

  await expect(page.getByRole('row', { name: /EDITOR_V2/ })).toBeVisible();

  // Step 2: Read roles of existing tenantA
  const rolesARes = await api.get(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenantA.id}/roles?size=100`,
    ctx.owner.tokens.accessToken,
  );
  const rolesABody = (await rolesARes.json()) as {
    content: Array<{ id: string; name: string }>;
  };
  const roleAEditor = rolesABody.content.find((r) => r.name === 'EDITOR');
  expect(roleAEditor).toBeTruthy();
  const roleADetailRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenantA.id}/roles/${roleAEditor!.id}`,
    ctx.owner.tokens.accessToken,
  );
  const roleADetail = (await roleADetailRes.json()) as {
    permissions: Array<{ id: string }>;
  };
  expect(roleADetail.permissions).toHaveLength(2);
  expect(rolesABody.content.some((r) => r.name === 'EDITOR_V2')).toBe(false);

  // Step 3: Create new tenantB and read its roles
  const tenantB = await createTenant(api, ctx);
  const rolesBRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenantB.id}/roles?size=100`,
    ctx.owner.tokens.accessToken,
  );
  const rolesBBody = (await rolesBRes.json()) as {
    content: Array<{ id: string; name: string }>;
  };
  const roleBEditorV2 = rolesBBody.content.find((r) => r.name === 'EDITOR_V2');
  expect(roleBEditorV2).toBeTruthy();
  const roleBDetailRes = await api.get(
    `/api/v1/apps/${ctx.app.id}/tenants/${tenantB.id}/roles/${roleBEditorV2!.id}`,
    ctx.owner.tokens.accessToken,
  );
  const roleBDetail = (await roleBDetailRes.json()) as {
    permissions: Array<{ id: string }>;
  };
  expect(roleBDetail.permissions).toHaveLength(1);
  expect(roleBDetail.permissions[0].id).toBe(perm1.id);
  expect(rolesBBody.content.some((r) => r.name === 'EDITOR')).toBe(false);
});

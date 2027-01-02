import { expect, request, type APIRequestContext, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const PROJECT = resolve(dirname(fileURLToPath(import.meta.url)), '..', '..');
const URL = process.env.HOMEIFICATION_URL ?? 'http://localhost:8080';

type Account = { key: string; personEmail?: string; customerEmail?: string };

function adminsEmail(): string {
  const file = JSON.parse(readFileSync(resolve(PROJECT, 'database', 'seed', 'demo-accounts.json'), 'utf8'));
  const admin = (file.accounts as Account[]).find((account) => account.key === 'admin');
  if (!admin?.personEmail) throw new Error('demo-accounts.json has no admin.');
  return admin.personEmail;
}

/**
 * What signs the admin in: the sign-in page's button, which needs no password. A copy of Homeification
 * that hides the button needs HOMEIFICATION_ADMIN_PASSWORD. The password is never printed.
 */
function adminsSignIn(): { path: string; data: Record<string, string> } {
  const password = process.env.HOMEIFICATION_ADMIN_PASSWORD;
  return password
    ? { path: '/api/session', data: { email: adminsEmail(), password } }
    : { path: '/api/session/demo', data: { key: 'admin' } };
}

/** A fresh connection to the API, with the header every change must carry. */
async function connect(): Promise<{ api: APIRequestContext; headers: Record<string, string> }> {
  const api = await request.newContext({ baseURL: URL });
  // The first answer brings the cookie that every change must send back.
  await api.get('/api/session');
  const token = (await api.storageState()).cookies.find((cookie) => cookie.name === 'XSRF-TOKEN')?.value ?? '';
  return { api, headers: { 'X-XSRF-TOKEN': token } };
}

/** What a browser holds once someone is signed in. A new browser window that starts with it is signed in too. */
export type SignedIn = Awaited<ReturnType<APIRequestContext['storageState']>>;

/** Signs in through the API, with a demo account's key. Faster than the sign-in page. */
export async function signedInAs(key: string): Promise<SignedIn> {
  const { api, headers } = await connect();
  try {
    const { path, data } = key === 'admin' ? adminsSignIn() : { path: '/api/session/demo', data: { key } };
    const signedIn = await api.post(path, { headers, data });
    expect(signedIn.status(), key + ' signs in').toBe(200);
    return await api.storageState();
  } finally {
    await api.dispose();
  }
}

/** Writes the result of a run on Technology's "Test results" page, as the admin. */
export async function recordTestResult(suite: string, version: string, passed: number, failed: number): Promise<void> {
  await asAdmin(async (admin, headers) => {
    const added = await admin.post('/api/technology/test-results', { headers, data: { suite, version, passed, failed } });
    expect(added.status(), 'the result is added').toBe(200);
  });
}

/** Does something as the admin, through the API: signs in, runs `work` with the headers a change needs, signs out. */
async function asAdmin(work: (admin: APIRequestContext, headers: Record<string, string>) => Promise<void>): Promise<void> {
  const admin = await request.newContext({ baseURL: URL });
  try {
    // The first answer brings the cookie that every change must send back.
    await admin.get('/api/session');
    const token = (await admin.storageState()).cookies.find((cookie) => cookie.name === 'XSRF-TOKEN')?.value ?? '';
    const headers = { 'X-XSRF-TOKEN': token };

    const { path, data } = adminsSignIn();
    const signedIn = await admin.post(path, { headers, data });
    expect(signedIn.status(), 'the admin signs in').toBe(200);
    await work(admin, headers);
    await admin.delete('/api/session', { headers });
  } finally {
    await admin.dispose();
  }
}

/**
 * Starts the demo over at one of its states. "new-request" is Wednesday morning with Maya's row on
 * the list, and "waiting-for-photos" is Thursday after her first call.
 */
export async function startTheDemoAt(state: string): Promise<void> {
  await asAdmin(async (admin, headers) => {
    const startedOver = await admin.post('/api/technology/demo/start-over', { headers, data: { state } });
    expect(startedOver.status(), 'the demo starts over').toBe(200);
  });
}

/**
 * Starts the demo over, so every test begins with a brand-new company: nobody has asked for anything,
 * and it is the evening of Tuesday, January 12, 2027. The admin does it through the API, as on the Security portal.
 */
export async function startTheDemoOver(): Promise<void> {
  await startTheDemoAt('brand-new');
}

/**
 * Moves the company to the next working day, at the same time of day, as the admin's demo controls do.
 * The company then does what it does by itself that day, such as the email the day before an installation.
 */
export async function moveToTheNextWorkingDay(): Promise<void> {
  await asAdmin(async (admin, headers) => {
    const moved = await admin.post('/api/technology/clock/next-working-day', { headers });
    expect(moved.status(), 'the company moves to the next working day').toBe(200);
  });
}

/** Signs in with one of the buttons on the sign-in page. `label` is how the button starts: the role. */
export async function tryAs(page: Page, label: RegExp): Promise<void> {
  await page.goto('/sign-in');
  await page.getByRole('button', { name: label }).click();
  await expect(page).toHaveURL(/\/portal\/[a-z]+$/);
}

export async function signOut(page: Page): Promise<void> {
  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page).toHaveURL(/\/sign-in$/);
}

/** Signs in as the admin with the button on the sign-in page. */
export async function signInAsAdmin(page: Page): Promise<void> {
  await tryAs(page, /^Cyber security specialist/);
  await expect(page).toHaveURL(/\/portal\/security$/);
}

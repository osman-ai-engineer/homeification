import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { vi } from 'vitest';
import { App } from '../App';
import type { Session } from './api';
import { SessionProvider } from './session';

// A small pretend backend for the page tests: they check the website, not the real backend.

export const NOBODY: Session = { signedIn: false, kind: null, name: null, email: null, roles: [], portals: [], permissions: [] };

function staff(name: string, title: string, departmentKey: string, department: string, permissions: string[]): Session {
  return {
    signedIn: true,
    kind: 'staff',
    name,
    email: name.toLowerCase().replace(' ', '.') + '@homeification.example',
    roles: [{ key: title.toLowerCase().replaceAll(' ', '-'), title, genericRole: 'Specialist', team: null, department, departmentKey }],
    portals: [{ key: departmentKey, name: department }],
    permissions: ['portal.' + departmentKey, ...permissions],
  };
}

export const PRIYA = staff('Priya Raman', 'Sales specialist', 'sales', 'Sales and Marketing', [
  'sales.requests.work',
  'sales.calls.make',
  'sales.quotes.write',
  'product.outlet-guide.read',
  'product.price-guide.read',
  'customers.record.read',
]);
export const GRACE = staff('Grace Liu', 'Sales manager', 'sales', 'Sales and Marketing', [
  'sales.requests.work',
  'sales.calls.make',
  'sales.requests.oversee',
  'sales.quotes.write',
  'sales.quotes.check',
  'product.outlet-guide.read',
  'product.price-guide.read',
  'customers.record.read',
]);
export const TESS = staff('Tess Proudfoot', 'Tangible products specialist', 'product', 'Product and Services', [
  'product.outlet-guide.read',
  'product.outlet-guide.edit',
  'product.price-guide.read',
  'product.price-guide.edit',
  'product.questions.see',
  'product.questions.answer',
  'product.home-check-guide.read',
]);
export const SERVICES_SPECIALIST = staff('Noor Haddad', 'Services specialist', 'product', 'Product and Services', [
  'product.outlet-guide.read',
  'product.home-check-guide.read',
  'product.home-check-guide.edit',
]);
export const LUIS = staff('Luis Ortega', 'Installation manager', 'operations', 'Operations', [
  'operations.visits.see',
  'operations.visits.plan',
  'operations.visits.do',
  'operations.calendar.see',
  'operations.jobs.see',
  'operations.installations.plan',
  'people.days-away.see',
  'people.days-away.enter',
  'customers.record.read',
]);
export const DANA = staff('Dana Brooks', 'Installation specialist', 'operations', 'Operations', [
  'operations.visits.see',
  'operations.visits.do',
  'operations.calendar.see',
  'operations.jobs.see',
  'operations.jobs.do',
  'customers.record.read',
]);
export const OMAR = staff('Omar Haddad', 'Supply chain specialist', 'operations', 'Operations', [
  'operations.orders.see',
  'operations.orders.work',
  'customers.record.read',
]);
export const A_CHIEF_OF_OPERATIONS = staff('Carmen Diaz', 'Chief operations officer', 'operations', 'Operations', [
  'operations.visits.see',
  'operations.orders.see',
  'operations.calendar.see',
  'customers.record.read',
]);
export const A_PEOPLE_SPECIALIST = staff('Pia Lund', 'Employee services specialist', 'people', 'People', [
  'people.days-away.see',
  'people.days-away.enter',
]);
export const SAM = staff('Sam Carter', 'Customer support specialist', 'service', 'Customer Service', [
  'service.tickets.see',
  'service.tickets.work',
  'service.chats.see',
  'service.customers.see',
  'service.refunds.ask',
  'service.refunds.small',
  'service.answers.see',
  'product.package-guide.read',
  'lessons.read',
  'customers.record.read',
]);
export const KENJI = staff('Kenji Tanaka', 'Customer experience specialist', 'service', 'Customer Service', [
  'service.tickets.see',
  'service.chats.see',
  'service.customers.see',
  'service.articles.edit',
  'service.answers.see',
  'product.package-guide.read',
  'lessons.read',
  'customers.record.read',
]);
export const VICTOR = staff('Victor Adeyemi', 'Chief executive officer', 'executive', 'Executive Leadership', ['executive.answers.read']);
export const INES = staff('Ines Moreau', 'Cyber security specialist', 'security', 'Security', [
  'security.accounts.manage',
  'technology.demo.run',
  'technology.emails.read',
]);
export const A_DEVELOPER = staff('Lee Park', 'Development specialist', 'technology', 'Technology', [
  'technology.demo.run',
  'technology.emails.read',
]);
export const AMARA = staff('Amara Nwosu', 'Accounting associate', 'finance', 'Finance', [
  'customers.record.read',
  'finance.payments.see',
  'finance.payments.collect',
  'finance.refunds.pay',
  'finance.supplier-bills.pay',
]);
export const A_FINANCE_READER = staff('Hugo Brandt', 'Financial planning specialist', 'finance', 'Finance', ['customers.record.read', 'finance.payments.see']);
export const RUTH = staff('Ruth Cohen', 'Customer support manager', 'service', 'Customer Service', [
  'service.tickets.see',
  'service.chats.see',
  'service.customers.see',
  'service.refunds.see',
  'service.refunds.decide',
  'service.tickets.work',
  'service.refunds.ask',
  'service.refunds.small',
  'service.answers.see',
  'product.package-guide.read',
  'lessons.read',
  'customers.record.read',
]);
export const ELENA = staff('Elena Petrova', 'Project specialist', 'projects', 'Project Management', [
  'projects.new.see',
  'projects.see',
  'projects.run',
  'customers.record.read',
]);
export const A_PROJECT_ASSOCIATE = staff('Theo Marsh', 'Project associate', 'projects', 'Project Management', [
  'projects.new.see',
  'projects.see',
  'customers.record.read',
]);
export const A_LEGAL_MANAGER = staff('Nadia Rahman', 'Legal manager', 'legal', 'Legal and Compliance', ['legal.terms.read', 'legal.terms.write']);
export const A_COMPLIANCE_SPECIALIST = staff('Owen Blake', 'Compliance specialist', 'legal', 'Legal and Compliance', ['legal.terms.read']);

// Part 8: everyone who works here may open "Who is who", a person's page and "My page".
const IN_THE_COMPANY = 'people.directory.read';
export const PRIYA_IN_THE_COMPANY: Session = { ...PRIYA, permissions: [...PRIYA.permissions, IN_THE_COMPANY] };
export const THE_CEO = staff('Victor Adeyemi', 'Chief executive officer', 'executive', 'Executive Leadership', [
  'executive.results.read',
  'executive.goals.set',
  'executive.answers.read',
  'people.changes.approve',
  IN_THE_COMPANY,
]);
export const AN_EMPLOYEE_SERVICES_SPECIALIST = staff('Dove Hawkridge', 'Employee services specialist', 'people', 'People', [
  'people.company.read',
  'people.changes.read',
  'people.private.read',
  'people.pay.read',
  'people.roles.change',
  'people.days-away.see',
  'people.days-away.enter',
  IN_THE_COMPANY,
]);
export const A_SECURITY_CHIEF = staff('Garrison Vaultmoor', 'Chief security officer', 'security', 'Security', [
  'security.accounts.manage',
  'security.access.read',
  'security.sessions.manage',
  'security.history.read',
  'security.incidents.manage',
  IN_THE_COMPANY,
]);

export const MAYA_SIGNED_IN: Session = {
  signedIn: true,
  kind: 'customer',
  name: 'Maya Okafor',
  email: 'maya.okafor@example.com',
  roles: [],
  portals: [{ key: 'customer', name: 'Your home' }],
  permissions: ['portal.customer'],
};

export const CHATBOT = {
  greeting: "Hi! I'm Homeification's Customer Support ChatBot. What can we help you with?",
  choices: ['I want to automate my home', 'I want to lower my energy bills', 'I want to explore my options'],
};

export function answer(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

/** What a route answers: a body (sent with 200), a ready Response, or a function of what was sent. */
type Route = unknown | Response | ((sent: unknown) => unknown | Response);

/**
 * Replaces `fetch`. `routes` are keyed by method and address, such as "GET /api/help/articles".
 * Anything not listed is 404. The session is whoever `start` says, and a button of the sign-in page signs in as Priya.
 */
export function backend(start: Session, routes: Record<string, Route> = {}) {
  let session = start;
  const all: Record<string, Route> = {
    'GET /api/chatbot': CHATBOT,
    'GET /api/demo-accounts': [],
    // The second list of a page is empty unless a test says otherwise.
    'GET /api/sales/requests/with-the-customer': [],
    'GET /api/my/emails': [],
    'GET /api/sales/quotes/to-check': [],
    'GET /api/sales/quotes/late': [],
    'GET /api/finance/last-payments': [],
    // A customer whose home isn't finished has no Help part.
    'GET /api/my/help': { homes: [], yourPackage: null, offers: [], tickets: [], safety: '', says: null },
    ...routes,
  };
  const pretend = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const path = String(input);
    const method = init?.method ?? 'GET';
    if (path === '/api/session' && method === 'GET') return answer(200, session);
    // A test can make signing out fail, by giving its own answer.
    if (path === '/api/session' && method === 'DELETE' && !('DELETE /api/session' in routes))
      return answer(200, (session = NOBODY));
    if (path === '/api/session' && method === 'POST')
      return answer(401, { message: "That email address and password don't match." });
    if (path === '/api/session/demo') return answer(200, (session = PRIYA));
    const key = `${method} ${path}`;
    if (!(key in all)) return answer(404, { message: 'Not found.' });
    const route = all[key];
    const sent = typeof init?.body === 'string' ? JSON.parse(init.body) : undefined;
    // A route may answer later, so a test can look at the page while the request is still on its way.
    const result = await (typeof route === 'function' ? (route as (sent: unknown) => unknown)(sent) : route);
    return result instanceof Response ? result.clone() : answer(200, result);
  });
  vi.stubGlobal('fetch', pretend);
  return pretend;
}

/** What the test browser lacks, and the pages use. Call it in `beforeEach`. */
export function pretendBrowser() {
  vi.stubGlobal(
    'IntersectionObserver',
    class {
      observe() {}
      unobserve() {}
      disconnect() {}
    },
  );
  // It asks for less motion, so the home page's story stands still.
  vi.stubGlobal('matchMedia', (query: string) => ({ matches: query.includes('reduced-motion'), addEventListener() {}, removeEventListener() {} }));
  Element.prototype.scrollIntoView = () => {};
}

/** Opens the website at an address. */
export function open(path: string) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <SessionProvider>
        <App />
      </SessionProvider>
    </MemoryRouter>,
  );
}

/** Opens one part of a page that has tabs, as a click on its tab does. */
export async function openTab(name: string | RegExp) {
  const tab = await screen.findByRole('tab', { name });
  await userEvent.click(tab);
  return tab;
}

/** The line that opens on click, found by its title. `inside` narrows the search to one part of the page. */
export function foldOf(title: string | RegExp, inside: HTMLElement = document.body): HTMLDetailsElement {
  return within(inside).getByRole('heading', { name: title }).closest('details') as HTMLDetailsElement;
}

/** Opens a line that is closed, as a click on it does, and gives the opened part back. */
export async function openFold(title: string | RegExp, inside: HTMLElement = document.body) {
  const fold = foldOf(title, inside);
  if (!fold.open) await userEvent.click(fold.querySelector('summary') as HTMLElement);
  return fold;
}

/** The part of a page with tabs that is open now. The parts that were opened before stay on the page, hidden. */
export function panel(): HTMLElement {
  return screen.getByRole('tabpanel');
}

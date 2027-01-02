import { screen, waitFor, within } from '@testing-library/react';
import userEvent, { type UserEvent } from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { ArticleToEdit, DaysAwayPage, InstallationCalendar, OrderRow, Session, VisitRow } from '../shared/api';
import { homeCheck } from '../shared/step-four-fixtures';
import { BIRCH_COMES, CREW, DANA_COMES, job, MAYAS_ORDER, piece, project } from '../shared/step-six-fixtures';
import { LESSON, refund, SAM_WROTE, SAMS, SHE_WROTE, SOLD } from '../shared/step-eight-fixtures';
import { A_LEGAL_MANAGER, A_SECURITY_CHIEF, answer, backend, DANA, ELENA, INES, KENJI, LUIS, OMAR, open, pretendBrowser, PRIYA, RUTH, SAM, SERVICES_SPECIALIST, TESS } from '../shared/test-backend';

// Working through the admin portal without losing the place: the keyboard stays where the work is
// when a form opens and closes, an old note never stands beside a new refusal, and saving one thing
// keeps what is typed in the others.

const PORTALS = Object.fromEntries(
  ['sales', 'product', 'operations', 'projects', 'legal', 'service', 'security'].map((key) => [
    `GET /api/portals/${key}`,
    { key, name: `The ${key} department`, ledBy: null, teams: [] },
  ]),
);
const NO = answer(400, { message: 'The backend says no.' });

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

const OPEN_DAY = { day: '2027-01-19', installations: 2, installationsTaken: 1, visits: 2, morningBooked: 1, afternoonBooked: 0 };
const HUB = { id: 5, key: 'hub', name: 'Hub', unit: 'a home', priceCents: 10000, sold: true };
const OUTLETS = { columns: [{ behaviour: 'Always on', rule: 'We never cut the power', machines: [{ id: 1, name: 'Fridge' }] }] };
const STEPS = { steps: [{ id: 1, position: 1, whatToDo: 'Go from room to room.', whatToPhotograph: null }] };
const ARTICLE: ArticleToEdit = { id: 3, slug: 'add-a-room', title: 'Add a room', category: 'Your app', summary: 'How to add a room.', body: 'Open the app.', keywords: 'room', updatedOn: '2027-02-11' };
const OTHER_ARTICLE: ArticleToEdit = { ...ARTICLE, id: 4, slug: 'the-hub', title: 'The hub' };
const CLOCK = { now: '2027-01-15T14:00:00Z', today: '2027-01-15', workingDay: true, startedAs: 'ordered', nextInstallationDay: null };
const AWAY: DaysAwayPage = { away: [], people: [], youMayEnter: true };
const VISIT: VisitRow = { id: 1, requestId: 2, customerId: 6, customer: 'Sam Rivera', address: '14 Mill Lane', zipCode: '17011', phone: '717-555-0144', day: '2027-01-19', part: 'Morning', state: 'Booked', whoGoes: 'Dana Brooks', whoGoesId: 31, yours: true, canEnter: true, candidates: [] };

type Installation = InstallationCalendar['days'][0]['installations'][0];
const INSTALLATION: Installation = { requestId: 1, customerId: 5, customer: 'Maya Okafor', address: '123 Example Street, 17011', status: 'Ready to install', team: [DANA_COMES, BIRCH_COMES], needsSomeone: false, mayMove: false, moveWhy: null, youMayChoose: true, youMayTellTheCustomer: true, candidates: CREW };
const JO: Installation = { ...INSTALLATION, requestId: 2, customerId: 6, customer: 'Jo Bauer' };
function calendar(...installations: Installation[]): InstallationCalendar {
  return { today: '2027-01-25', days: [{ day: '2027-01-26', installations, visits: [], away: [] }] };
}

function record(actions: string[]) {
  const status = { id: 9, status: 'New', since: '2027-01-15T15:00:00Z', whoHasIt: 'Priya Raman, Sales specialist', waitingFor: 'Sales and Marketing', reason: null, lastedSeconds: 3600 };
  return {
    customer: { id: 5, firstName: 'Maya', lastName: 'Okafor', phone: '717-555-0101', email: 'maya.okafor@example.com' },
    homes: [],
    requests: [
      {
        id: 1, homeId: 1, picked: 'I want to automate my home', arrived: '2027-01-13T00:42:00Z', heardFrom: null, status: 'New', whoHasIt: 'Priya Raman, Sales specialist',
        waitingFor: 'Sales and Marketing', statuses: [status], callAt: null, callWords: null, toDo: null, late: false, answered: null, calls: [], requirements: null, actions,
        seen: { statusId: 9, calls: 2 }, homeCheck: null, visit: null, quotes: [], quoteDraft: null, priceQuestions: [], customerQuestion: null,
      },
    ],
    notes: [], emails: [], timeline: [],
  };
}

// ------------------------------------------------------------------ the keyboard

/** What opens has the focus: its heading, or the whole group when it has none. */
type Opens = { heading: string } | { group: string };

test.each<[string, Session, string, Record<string, unknown>, string, Opens, string]>([
  ['an open day', LUIS, '/portal/operations/open-days', { 'GET /api/operations/open-days': [OPEN_DAY] }, 'Change Tuesday, January 19', { heading: 'Change Tuesday, January 19' }, 'Cancel'],
  ['the price guide', TESS, '/portal/product/price-guide', { 'GET /api/product/price-guide': { pieces: [HUB] } }, 'Change Hub', { heading: 'Change Hub' }, 'Cancel'],
  ['the outlet guide', TESS, '/portal/product/outlet-guide', { 'GET /api/product/outlet-guide': OUTLETS }, 'Change Fridge', { heading: 'Change Fridge' }, 'Cancel'],
  ['the home-check guide', SERVICES_SPECIALIST, '/portal/product/home-check-guide', { 'GET /api/home-check-guide': STEPS }, 'Change step 1', { heading: 'Change step 1' }, 'Cancel'],
  ['a new help article', KENJI, '/portal/service/help-articles', { 'GET /api/service/articles': [ARTICLE] }, 'Add an article', { heading: 'A new article' }, "Don't save"],
  ['a help article', KENJI, '/portal/service/help-articles', { 'GET /api/service/articles': [ARTICLE] }, 'Change "Add a room"', { heading: 'Change "Add a room"' }, "Don't save"],
  ['taking an article out', KENJI, '/portal/service/help-articles', { 'GET /api/service/articles': [ARTICLE] }, 'Take out "Add a room"', { group: 'Take out "Add a room"' }, 'Keep it'],
  ['the agreed time of a call', PRIYA, '/portal/sales/customers/5', { 'GET /api/customers/5/record': record(['agree-time', 'no-answer', 'close']) }, 'Agree a time for the call', { heading: 'Agree a time for the call' }, 'Not now'],
  ['closing a request', PRIYA, '/portal/sales/customers/5', { 'GET /api/customers/5/record': record(['agree-time', 'no-answer', 'close']) }, 'Close this request', { heading: 'Close this request' }, 'Keep it open'],
  ['who goes', LUIS, '/portal/operations/calendar', { 'GET /api/operations/calendar': calendar(INSTALLATION), 'GET /api/people/days-away': AWAY }, 'Change who goes to Maya', { heading: 'Choose the team for Tuesday, January 26' }, 'Not now'],
  ['nobody is free', LUIS, '/portal/operations/calendar', { 'GET /api/operations/calendar': calendar(INSTALLATION), 'GET /api/people/days-away': AWAY }, 'Nobody is free', { group: 'Nobody is free for Maya Okafor' }, 'Not yet'],
  ['a late order', ELENA, '/portal/projects/projects/1', { 'GET /api/projects/1': project({ actions: ['order-late'] }) }, 'The order is late, or a smart device is missing', { heading: 'Tell Maya that the order is late' }, 'Not now'],
  ['starting the demo over', INES, '/portal/security/demo', { 'GET /api/technology/clock': CLOCK }, 'Start the demo over', { heading: 'Start the demo over?' }, 'No, keep everything'],
  ['the counts of a visit', DANA, '/portal/operations/visits', { 'GET /api/operations/visits': [VISIT], 'GET /api/operations/visits/1': { visit: VISIT, homeCheck: homeCheck() } }, 'Enter the counts and photos for Sam Rivera', { group: 'The counts and photos of a visit' }, 'Close this form'],
])('the focus follows the form that opens, and comes back to its button: %s', async (_what, who, path, routes, button, opens, close) => {
  backend(who, { ...PORTALS, ...routes });
  const user = userEvent.setup();
  open(path);
  await user.click(await screen.findByRole('button', { name: button }));
  const place = 'heading' in opens ? screen.getByRole('heading', { name: opens.heading }) : screen.getByRole('group', { name: opens.group });
  expect(place).toHaveFocus();
  await user.click(screen.getByRole('button', { name: close }));
  await waitFor(() => expect(screen.getByRole('button', { name: button })).toHaveFocus());
});

test('the focus follows "Are you sure?" under a new version of the terms, and comes back', async () => {
  const V1 = { id: 1, version: 1, text: 'THE TERMS', validFrom: '2026-01-05', writtenBy: null, writtenAt: '2026-01-05T14:00:00Z', current: true };
  backend(A_LEGAL_MANAGER, { ...PORTALS, 'GET /api/legal/agreement-terms': { versions: [V1], youMayWrite: true, today: '2027-01-15' } });
  const user = userEvent.setup();
  open('/portal/legal/agreement-terms');
  await user.click(await screen.findByRole('button', { name: 'Start from version 1' }));
  await user.type(screen.getByLabelText(/Valid from/), '2027-02-01');
  await user.click(screen.getByRole('button', { name: 'Add version 2' }));
  expect(screen.getByRole('group', { name: 'Are you sure?' })).toHaveFocus();
  await user.click(screen.getByRole('button', { name: 'Go back' }));
  expect(screen.getByRole('button', { name: 'Add version 2' })).toHaveFocus();
});

test('after a save the focus is on the button that opened the form', async () => {
  backend(LUIS, { ...PORTALS, 'GET /api/operations/open-days': [OPEN_DAY], 'POST /api/operations/open-days/2027-01-19': [OPEN_DAY] });
  const user = userEvent.setup();
  open('/portal/operations/open-days');
  await user.click(await screen.findByRole('button', { name: 'Change Tuesday, January 19' }));
  await user.click(screen.getByRole('button', { name: 'Save the day' }));
  expect(await screen.findByText('Saved: Tuesday, January 19.')).toBeInTheDocument();
  await waitFor(() => expect(screen.getByRole('button', { name: 'Change Tuesday, January 19' })).toHaveFocus());
});

test('when the work takes its own button away, the focus is on the note that says it is done', async () => {
  backend(KENJI, { ...PORTALS, 'GET /api/service/articles': [ARTICLE, OTHER_ARTICLE], 'DELETE /api/service/articles/3': [OTHER_ARTICLE] });
  const user = userEvent.setup();
  open('/portal/service/help-articles');
  await user.click(await screen.findByRole('button', { name: 'Take out "Add a room"' }));
  await user.click(screen.getByRole('button', { name: 'Yes, take it out' }));
  expect(await screen.findByText('"Add a room" is out of the help center.')).toHaveFocus();
});

// ------------------------------------------------------------------ an old note beside a new refusal

const ORDER: OrderRow = { requestId: 1, customerId: 5, customer: 'Maya Okafor', day: '2027-01-26', state: 'To place', askedAt: '2027-01-18T13:45:00Z', askedBy: 'Elena Petrova', orderId: null, orderedAt: null, arrivedAt: null, lines: MAYAS_ORDER.map((line) => ({ ...line, id: null })), billCents: null, billPaidAt: null, seen: { statusId: 9, calls: 2 }, youMayWork: true };
const JOS_ORDER = { ...ORDER, requestId: 2, customerId: 6, customer: 'Jo Bauer' };
const ASKED = { id: 1, requestId: 1, customerId: 5, customer: 'Maya Okafor', question: 'Do we sell a plug for a dryer?', askedBy: 'Priya Raman', askedAt: '2027-01-15T16:00:00Z', answer: null, answeredBy: null, answeredAt: null };
const LEFT = { id: 3, whatHappened: 'A made-up laptop was left on a train', happenedAt: '2027-01-13T14:00:00Z', whatWeDid: 'Closed its account', enteredBy: 'Garrison Vaultmoor', enteredAt: '2027-01-13T15:00:00Z', closedBy: null, closedAt: null };
const TO_DECIDE = refund({ id: 1, amountCents: null, state: 'Waiting', decidedAt: null, decidedBy: null, decidedWhy: null, approvedCents: null, withinLimit: false, youMayDecide: true });
const TO_LEARN = { ...LESSON, youMayTakeUp: true };
const scheduled = (installation: Installation) => ({ day: '2027-01-26', askedAt: '2027-01-21T19:00:00Z', askedBy: 'Elena Petrova', late: false, installation: { ...installation, team: [] } });

const press = (user: UserEvent, name: string | RegExp, inside: HTMLElement = document.body) => user.click(within(inside).getByRole('button', { name }));

type Page = { who: Session; path: string; routes: Record<string, unknown>; note: RegExp; work: (user: UserEvent, customer: 'Maya Okafor' | 'Jo Bauer') => Promise<void> };
const PAGES: Record<string, Page> = {
  orders: {
    who: OMAR, path: '/portal/operations/orders', note: /^The order for Maya Okafor is placed\./,
    routes: { 'GET /api/operations/orders': [ORDER, JOS_ORDER], 'POST /api/operations/orders/1/place': [JOS_ORDER], 'POST /api/operations/orders/2/place': NO },
    work: async (user, customer) => {
      const form = screen.getByRole('form', { name: `Place the order for ${customer}` });
      await user.type(within(form).getByRole('textbox'), '1400');
      await press(user, 'Place the order', form);
    },
  },
  'the calendar': {
    who: LUIS, path: '/portal/operations/calendar', note: /^We emailed Maya: /,
    routes: { 'GET /api/operations/calendar': calendar(INSTALLATION, JO), 'GET /api/people/days-away': AWAY, 'POST /api/operations/installations/1/cannot-come': calendar(JO), 'POST /api/operations/installations/2/cannot-come': NO },
    work: async (user, customer) => {
      await user.click(screen.getAllByRole('button', { name: 'Nobody is free' })[0]);
      await press(user, `Yes, tell ${customer.split(' ')[0]}`);
    },
  },
  'installations to schedule': {
    who: LUIS, path: '/portal/operations/to-schedule', note: /^The team for Maya Okafor on Tuesday, January 26 is chosen\./,
    routes: { 'GET /api/operations/installations/to-schedule': [scheduled(INSTALLATION), scheduled(JO)], 'POST /api/operations/installations/1/team': calendar(), 'POST /api/operations/installations/2/team': NO },
    work: async (user, customer) => {
      const form = screen.getByRole('form', { name: `The team for ${customer}` });
      await user.selectOptions(within(form).getByRole('combobox', { name: 'Installation specialist' }), '6');
      await user.selectOptions(within(form).getByRole('combobox', { name: 'One more installer' }), '18');
      await press(user, 'Choose this team', form);
    },
  },
  'what we learned': {
    who: { ...DANA, permissions: [...DANA.permissions, 'lessons.read'] }, path: '/portal/operations/what-we-learned', note: /^Saved: your department took it up\.$/,
    routes: { 'GET /api/lessons': [TO_LEARN, { ...TO_LEARN, id: 2 }], 'POST /api/lessons/1/taken-up': [LESSON, { ...TO_LEARN, id: 2 }], 'POST /api/lessons/2/taken-up': NO },
    work: async (user) => user.click(screen.getAllByRole('button', { name: 'We took this up' })[0]),
  },
  'the packages': {
    who: SAM, path: '/portal/service/packages', note: /^The call is saved on Maya Okafor's record\./,
    routes: { 'GET /api/service/packages': [SOLD, { ...SOLD, id: 2, customer: 'Jo Bauer' }], 'POST /api/service/packages/1/review-call': [SOLD, { ...SOLD, id: 2, customer: 'Jo Bauer' }], 'POST /api/service/packages/2/review-call': NO, 'GET /api/product/package-guide': [] },
    work: async (user, customer) => {
      const form = screen.getByRole('form', { name: `The yearly review call with ${customer}` });
      await user.click(within(form).getByRole('radio', { name: 'No answer' }));
      await press(user, 'Save the call', form);
    },
  },
  'questions from Sales': {
    who: TESS, path: '/portal/product/questions', note: /^Answered\. Priya Raman sees it/,
    routes: { 'GET /api/product/questions': [ASKED, { ...ASKED, id: 2, customer: 'Jo Bauer' }], 'POST /api/product/questions/1/answer': [{ ...ASKED, id: 2, customer: 'Jo Bauer' }], 'POST /api/product/questions/2/answer': NO },
    work: async (user, customer) => {
      const form = screen.getByRole('form', { name: `Answer the question about ${customer}` });
      await user.type(within(form).getByRole('textbox'), 'Not yet.');
      await press(user, 'Send the answer', form);
    },
  },
  'the incidents': {
    who: A_SECURITY_CHIEF, path: '/portal/security/incidents', note: /^The incident is closed\.$/,
    routes: { 'GET /api/security/incidents': [LEFT, { ...LEFT, id: 4 }], 'POST /api/security/incidents/3/close': [{ ...LEFT, id: 4 }], 'POST /api/security/incidents/4/close': NO },
    work: async (user) => user.click(screen.getAllByRole('button', { name: 'Close the incident' })[0]),
  },
  'the refunds to decide': {
    who: RUTH, path: '/portal/service/refunds', note: /^You refused the refund for Maya Okafor\./,
    routes: { 'GET /api/service/refunds': [TO_DECIDE, { ...TO_DECIDE, id: 2, customer: 'Jo Bauer' }], 'POST /api/service/refunds/1/decide': [{ ...TO_DECIDE, id: 2, customer: 'Jo Bauer' }], 'POST /api/service/refunds/2/decide': NO },
    work: async (user, customer) => {
      const form = screen.getByRole('form', { name: `Decide the refund for ${customer}` });
      await user.click(within(form).getByRole('radio', { name: 'Refuse' }));
      await user.type(within(form).getByRole('textbox', { name: /Your reason/ }), 'It was used.');
      await press(user, 'Save my decision', form);
    },
  },
  'the help articles': {
    who: KENJI, path: '/portal/service/help-articles', note: /^"Add a room" is out of the help center\.$/,
    routes: { 'GET /api/service/articles': [ARTICLE, OTHER_ARTICLE], 'DELETE /api/service/articles/3': [OTHER_ARTICLE], 'DELETE /api/service/articles/4': NO },
    work: async (user) => {
      await user.click(screen.getAllByRole('button', { name: /^Take out/ })[0]);
      await press(user, 'Yes, take it out');
    },
  },
};

test.each(Object.keys(PAGES))('the note of what was saved goes away before the next try: %s', async (name) => {
  const { who, path, routes, note, work } = PAGES[name];
  backend(who, { ...PORTALS, ...routes });
  const user = userEvent.setup();
  open(path);
  await screen.findAllByText(/Maya Okafor|made-up laptop|Add a room|What happened:/);
  await work(user, 'Maya Okafor');
  expect(await screen.findByText(note)).toBeInTheDocument();
  await work(user, 'Jo Bauer');
  expect(await screen.findByRole('alert')).toHaveTextContent('The backend says no.');
  expect(screen.queryByText(note)).not.toBeInTheDocument();
});

// ------------------------------------------------------------------ saved, and what is typed elsewhere

test('a team that is saved is not called a failure when only the list after it does not come', async () => {
  let asked = 0;
  backend(LUIS, {
    ...PORTALS,
    'GET /api/operations/installations/to-schedule': () => (++asked === 1 ? [scheduled(INSTALLATION)] : answer(500, {})),
    'POST /api/operations/installations/1/team': calendar(),
  });
  const user = userEvent.setup();
  open('/portal/operations/to-schedule');
  await screen.findByRole('form', { name: 'The team for Maya Okafor' });
  await PAGES['installations to schedule'].work(user, 'Maya Okafor');
  expect(await screen.findByText(/^The team for Maya Okafor on Tuesday, January 26 is chosen\./)).toBeInTheDocument();
  // The list says that it didn't come, and can be asked for again. The form is not there to send the team twice.
  expect(await screen.findByRole('button', { name: 'Try again' })).toBeInTheDocument();
  expect(screen.queryByRole('form', { name: 'The team for Maya Okafor' })).not.toBeInTheDocument();
});

const ROOMS = job().rooms;
const HALL = { ...ROOMS[1], id: 9, name: 'Hallway' };

test('marking a smart device in one room keeps what is typed in the others', async () => {
  const marked = job({ rooms: [ROOMS[0], { ...ROOMS[1], suggested: [], installed: [piece({ id: 2, roomId: 8, room: 'Kitchen' })] }, HALL], seen: { statusId: 12, changes: 2 } });
  backend(DANA, { ...PORTALS, 'GET /api/operations/jobs/1': job({ rooms: [...ROOMS, HALL] }), 'POST /api/operations/jobs/1/pieces': marked });
  const user = userEvent.setup();
  open('/portal/operations/jobs/1');
  const hall = () => within(screen.getByLabelText('Mark smart devices in the Hallway')).getByLabelText('What "Smart bulbs" controls in the Hallway');
  await screen.findByRole('form', { name: 'Mark smart devices in the Kitchen' });
  await user.clear(hall());
  await user.type(hall(), 'The lamp by the door');
  await press(user, 'Mark as installed in the Kitchen');
  expect(await screen.findByText('Marked in the Kitchen.')).toBeInTheDocument();
  expect(hall()).toHaveValue('The lamp by the door');
});

test('a smart device chosen in one room is not sent once the last one went to another room', async () => {
  const sent = vi.fn();
  const start = job({ rooms: [...ROOMS, HALL] });
  const marked = job({ bought: start.bought.map((line) => ({ ...line, installed: line.pieceKey === 'bulb' ? line.howMany : line.installed })), rooms: [ROOMS[0], { ...ROOMS[1], suggested: [], installed: [piece({ id: 2, roomId: 8, room: 'Kitchen' })] }, HALL] });
  backend(DANA, { ...PORTALS, 'GET /api/operations/jobs/1': start, 'POST /api/operations/jobs/1/pieces': (body: unknown) => (sent(body), marked) });
  const user = userEvent.setup();
  open('/portal/operations/jobs/1');
  await screen.findByRole('form', { name: 'Mark smart devices in the Kitchen' });
  const hall = screen.getByLabelText('Mark smart devices in the Hallway');
  await user.selectOptions(within(hall).getByLabelText('Smart device'), 'bulb');
  for (const box of hall.querySelectorAll('input[type="checkbox"]')) await user.click(box);
  await press(user, 'Mark as installed in the Kitchen');
  expect(await screen.findByText('Marked in the Kitchen.')).toBeInTheDocument();
  await user.click(within(hall).getByText('Mark as installed in the Hallway'));
  expect(await within(hall).findByText('Tick at least one smart device.')).toBeInTheDocument();
  expect(sent).toHaveBeenCalledTimes(1);
});

test('giving a ticket to Operations keeps the answer someone is writing, although it writes a message', async () => {
  backend(SAM, { ...PORTALS, 'GET /api/service/tickets/4': SAMS, 'POST /api/service/tickets/4/to-operations': { ...SAMS, messages: [SHE_WROTE, SAM_WROTE], seen: { statusId: 2, changes: 2 } }, 'POST /api/service/tickets/4/answer': { ...SAMS, messages: [SHE_WROTE, SAM_WROTE, { ...SAM_WROTE, id: 9 }] } });
  const user = userEvent.setup();
  open('/portal/service/tickets/4');
  await user.type(await screen.findByRole('textbox', { name: /Your answer/ }), 'Hi Maya.');
  const form = screen.getByRole('form', { name: 'Hand it to Operations' });
  await user.type(within(form).getByRole('textbox'), 'The sensor is loose.');
  await press(user, 'Hand it to Operations', form);
  expect(await screen.findByText(/^Operations has it now\./)).toBeInTheDocument();
  expect(screen.getByRole('textbox', { name: /Your answer/ })).toHaveValue('Hi Maya.');
  // Once the answer itself is sent, its box is empty.
  await press(user, 'Send my answer');
  await waitFor(() => expect(screen.getByRole('textbox', { name: /Your answer/ })).toHaveValue(''));
});

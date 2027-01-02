import { screen, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { MyRequest, MyTesting } from '../shared/api';
import { piece } from '../shared/step-six-fixtures';
import { myTesting, PAID, SIGNED, THURSDAY, TUESDAY } from '../shared/step-seven-fixtures';
import { home, myHelp } from '../shared/step-eight-fixtures';
import { backend, foldOf, MAYA_SIGNED_IN, open, openFold, openTab, panel, pretendBrowser } from '../shared/test-backend';

// The customer's own page is short: one part at a time, what to do now first, and what is done as one line that opens.

const HER_PORTAL = { 'GET /api/portals/customer': { key: 'customer', name: 'Your home', ledBy: null, teams: [] } };
const PIECES = [piece(), piece({ id: 2, roomId: 8, room: 'Kitchen', pieceKey: 'bulb', piece: 'Smart bulbs', howMany: 5, controls: 'The lights' })];

const REQUIREMENTS = {
  ownsOrRents: 'Owns',
  address: '123 Example Street, 17011',
  ownWords: 'Switch everything on and off from a phone app, with smart plugs in the outlets she has',
  whatElse: 'Lights that go off by themselves when nobody is in the room',
  plugsOff: 'The iron, the TV and the lamps',
  neverOff: 'The fridge and the Wi-Fi router',
  kind: 'A single-family home with four bedrooms and two bathrooms',
  roomsInside: ['Bedroom 1', 'Kitchen'],
  outside: ['Front yard', 'Backyard'],
  counts: 'Maya will count them, inside and outside',
  firstCheck: 'Customer',
  heardFrom: 'Billboard',
  wants: [{ what: 'Lights off when nobody is in the room', howToTry: 'Leave each room, and wait ten minutes' }],
  confirmedBy: 'Priya Raman',
  confirmedAt: '2027-01-14T17:30:00Z',
};

function her(status: string, testing: Partial<MyTesting> | null, more: Partial<MyRequest> = {}): MyRequest {
  return {
    id: 1,
    picked: 'I want to automate my home',
    arrived: '2027-01-13T00:42:00Z',
    zipCode: '17011',
    status,
    reason: null,
    forYou: 'Your home is finished. Thank you, Maya.',
    callAt: null,
    callWords: null,
    asksForATime: false,
    yourAnswer: null,
    requirements: REQUIREMENTS,
    homeCheck: null,
    visit: null,
    quote: null,
    yourQuestion: null,
    signed: { day: '2027-01-26', signedAt: '2027-01-16T02:20:00Z', paidCents: 150000, canCancel: false, fullRefund: false, freeUntil: '2027-01-21', refunds: [] },
    installing: {
      day: '2027-01-26', mayMove: false, moveWhy: null, moneyBack: false, days: [], whoComes: [], orderedAt: '2027-01-18T14:00:00Z',
      arrivedAt: '2027-01-21T19:00:00Z', order: [], extras: [], pieces: PIECES, toTry: [], lastPaymentCents: 150000,
    },
    testing: testing === null ? null : myTesting(testing),
    ...more,
  } as MyRequest;
}

const FINISHED = her('Finished', { rounds: [TUESDAY, THURSDAY], canAnswer: false, nextRound: 3, signed: SIGNED, money: PAID });

function email(id: number, kind: string, subject: string, sentAt: string) {
  return { id, requestId: 1, kind, address: 'maya.okafor@example.com', subject, body: `The words of email ${id}.`, link: null, sentAt };
}
// The backend sends her emails in the order they were sent.
// The backend gives her emails the newest first.
const EMAILS = [
  email(3, 'finished', 'Your home is finished', '2027-01-29T02:30:00Z'),
  email(2, 'signed', "Thank you, Maya. We'll see you on Tuesday, January 26.", '2027-01-16T02:20:00Z'),
  email(1, 'missed-call', 'We tried to call you. When is a good time?', '2027-01-13T15:15:00Z'),
];

const ASKED = { asked: true, askedAt: '2027-03-01T14:00:00Z', happy: null, words: null, answeredAt: null };
const SAID_YES = { asked: true, askedAt: '2027-03-01T14:00:00Z', happy: true, words: 'Yes.', answeredAt: '2027-03-02T03:00:00Z' };

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

test('her page has a small top and four parts, and opens on "Your home"', async () => {
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [FINISHED], 'GET /api/my/help': myHelp(), 'GET /api/my/emails': EMAILS });
  open('/portal/customer');
  expect(await screen.findByRole('heading', { level: 1, name: 'Welcome, Maya' })).toBeInTheDocument();
  expect(screen.queryByText(/You're signed in as/)).not.toBeInTheDocument();

  expect(await screen.findByRole('tab', { name: 'Help' })).toBeInTheDocument();
  expect(screen.getByRole('tablist', { name: 'The parts of your page' })).toBeInTheDocument();
  expect(screen.getAllByRole('tab').map((tab) => tab.textContent)).toEqual(['Your home', 'Help', 'Support package', 'Emails']);
  expect(screen.getByRole('tab', { name: 'Your home' })).toHaveAttribute('aria-selected', 'true');
  expect(within(panel()).getByRole('heading', { level: 2, name: 'I want to automate my home' })).toBeInTheDocument();
  // The other parts are one click away, and not on the page before.
  expect(screen.queryByRole('heading', { name: 'Help' })).not.toBeInTheDocument();
  expect(screen.queryByRole('heading', { name: 'Your support package' })).not.toBeInTheDocument();
  expect(screen.queryByRole('heading', { name: 'Emails from us' })).not.toBeInTheDocument();

  await openTab('Help');
  expect(within(panel()).getByRole('form', { name: 'Ask for help' })).toBeInTheDocument();
  await openTab('Support package');
  expect(within(panel()).getByRole('heading', { level: 2, name: 'Your support package' })).toBeInTheDocument();
  await openTab('Emails');
  expect(within(panel()).getByRole('heading', { level: 2, name: 'Emails from us' })).toBeInTheDocument();
});

test('"Are you happy with your home?" is the first thing on her page while it waits for her answer', async () => {
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests': [FINISHED],
    'GET /api/my/help': myHelp({ homes: [home({ freeHelpNow: false, personalHelp: false, happy: ASKED })] }),
  });
  open('/portal/customer');
  const question = await screen.findByRole('region', { name: 'Are you happy with your home?' });
  expect(screen.getByRole('tab', { name: 'Your home' })).toHaveAttribute('aria-selected', 'true');
  expect(panel().firstElementChild).toBe(question);
  expect(within(question).getByRole('button', { name: 'Send my answer' })).toBeVisible();
  // Her request comes after it.
  const request = screen.getByRole('region', { name: 'I want to automate my home' });
  expect(question.compareDocumentPosition(request) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
});

test('once she answered, the question moves under her request', async () => {
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests': [FINISHED],
    'GET /api/my/help': myHelp({ homes: [home({ freeHelpNow: false, personalHelp: false, happy: SAID_YES })] }),
  });
  open('/portal/customer');
  const answered = await screen.findByRole('region', { name: 'Are you happy with your home?' });
  expect(within(answered).getByRole('status')).toHaveTextContent('You answered Yes on Mon, Mar 1, 10:00 pm: "Yes."');
  const request = screen.getByRole('region', { name: 'I want to automate my home' });
  expect(panel().firstElementChild).toBe(request);
  expect(request.compareDocumentPosition(answered) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
});

test('what we wrote down on the call is one closed line once she said yes, and opens on a click', async () => {
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [her('Waiting for photos', null, { signed: null, installing: null })] });
  open('/portal/customer');
  await screen.findByRole('heading', { level: 3, name: 'What we wrote down on our call' });
  const notes = foldOf('What we wrote down on our call');
  expect(notes).not.toHaveAttribute('open');
  expect(notes.querySelector('summary')).toHaveTextContent('What we wrote down on our callYou said yes on Thu, Jan 14, 12:30 pm');
  expect(within(notes).getByText('Lights off when nobody is in the room. To try it: Leave each room, and wait ten minutes')).not.toBeVisible();

  await openFold('What we wrote down on our call');
  expect(within(notes).getByText('Lights off when nobody is in the room. To try it: Leave each room, and wait ten minutes')).toBeVisible();
  expect(within(notes).getByText(/Is something wrong or missing\?/)).toBeVisible();
});

test('in a finished home the steps that are done are closed lines, each with its key fact, and each opens', async () => {
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [FINISHED], 'GET /api/my/help': myHelp() });
  open('/portal/customer');
  await screen.findByRole('heading', { level: 3, name: 'Your installation' });
  const closed: [string, string][] = [
    ['Your installation', 'Tuesday, January 26 · signed on Fri, Jan 15, 9:20 pm · first payment $1,500'],
    ['What is in your home, room by room', '6 smart devices'],
    ['Your answers so far', '2 times sent · the last on Thu, Jan 28, 9:20 pm'],
    ['I want something new', 'A new request, with its own price'],
    ['What we wrote down on our call', 'You said yes on Thu, Jan 14, 12:30 pm'],
  ];
  for (const [title, fact] of closed) {
    expect(foldOf(title)).not.toHaveAttribute('open');
    expect(foldOf(title).querySelector('summary')).toHaveTextContent(fact);
  }
  // Nothing is lost: each line opens on a click.
  await openFold('What is in your home, room by room');
  expect(within(screen.getByRole('table', { name: 'What is in your home, room by room' })).getAllByRole('row')[2]).toHaveTextContent('KitchenSmart bulbs5The lights');
  await openFold('Your answers so far');
  expect(screen.getByRole('table', { name: 'Your answers so far' })).toBeVisible();
  await openFold('Your installation');
  expect(within(foldOf('Your installation')).getByRole('link', { name: /agreement/i })).toBeVisible();
  await openFold('I want something new');
  expect(screen.getByRole('form', { name: 'I want something new' })).toBeVisible();
});

test('her emails are a list, the newest first: the newest is open, and the others open on a click', async () => {
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [FINISHED], 'GET /api/my/help': myHelp(), 'GET /api/my/emails': EMAILS });
  open('/portal/customer');
  await openTab('Emails');
  const emails = within(panel()).getAllByRole('heading', { level: 3 });
  expect(emails.map((heading) => heading.textContent)).toEqual([
    'Your home is finished',
    "Thank you, Maya. We'll see you on Tuesday, January 26.",
    'We tried to call you. When is a good time?',
  ]);
  // Each line says the subject and the date.
  expect(foldOf('Your home is finished').querySelector('summary')).toHaveTextContent('Your home is finishedThu, Jan 28, 9:30 pm');
  expect(foldOf('Your home is finished')).toHaveAttribute('open');
  expect(screen.getByText('The words of email 3.')).toBeVisible();
  expect(within(foldOf('Your home is finished')).getByRole('link', { name: 'Your signed list' })).toHaveAttribute('href', '/portal/customer/list/1');

  const oldest = foldOf('We tried to call you. When is a good time?');
  expect(oldest).not.toHaveAttribute('open');
  expect(screen.getByText('The words of email 1.')).not.toBeVisible();
  await openFold('We tried to call you. When is a good time?');
  expect(screen.getByText('The words of email 1.')).toBeVisible();
  await openFold(/^Thank you, Maya/);
  expect(within(foldOf(/^Thank you, Maya/)).getByRole('link', { name: 'Your signed agreement' })).toBeVisible();
});

test('the address opens a part directly, and a part she does not have opens "Your home"', async () => {
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [FINISHED], 'GET /api/my/help': myHelp(), 'GET /api/my/emails': EMAILS });
  const withHome = open('/portal/customer?tab=package');
  expect(await screen.findByRole('heading', { level: 2, name: 'Your support package' })).toBeInTheDocument();
  expect(screen.getByRole('tab', { name: 'Support package' })).toHaveAttribute('aria-selected', 'true');
  withHome.unmount();

  // Before her home is finished there is no Help and no package.
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [her('Waiting for photos', null, { signed: null, installing: null })] });
  open('/portal/customer?tab=package');
  expect(await screen.findByRole('heading', { level: 2, name: 'I want to automate my home' })).toBeInTheDocument();
  expect(screen.getAllByRole('tab').map((tab) => tab.textContent)).toEqual(['Your home', 'Emails']);
  expect(screen.getByRole('tab', { name: 'Your home' })).toHaveAttribute('aria-selected', 'true');
});

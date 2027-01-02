import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { AnswersOfTheWeek, ArticleToEdit, JobRow, Session, TicketRow } from '../shared/api';
import { BIRCH_COMES, DANA_COMES, job, piece } from '../shared/step-six-fixtures';
import { fix, onRecord, PAID, PLANNED, SIGNED, THURSDAY, TUESDAY } from '../shared/step-seven-fixtures';
import { ANSWERED, IT_WORKS, LESSON, MAYAS_TICKET, NEW, OFFERS, refund, SAM_WROTE, SAMS, SAMS_ANSWER, SHE_WROTE, SOLD, SOLVED, ticket } from '../shared/step-eight-fixtures';
import { answer, backend, DANA, foldOf, KENJI, open, openFold, openTab, pretendBrowser, RUTH, SAM, TESS, VICTOR } from '../shared/test-backend';

// Steps 8 and 9 of the journey in the admin portal: Customer Service's tickets and what it does with
// one, refunds from a ticket, the packages, the help articles, what customers say, and what the
// tickets taught Operations and Product and Services.

function portal(key: string, name: string) {
  return { [`GET /api/portals/${key}`]: { key, name, ledBy: null, teams: [] } };
}
const SERVICE = portal('service', 'Customer Service');
const OPERATIONS = portal('operations', 'Operations');
const PRODUCT = portal('product', 'Product and Services');
const EXECUTIVE = portal('executive', 'Executive Leadership');

function withLessons(session: Session, takeUp: boolean): Session {
  return { ...session, permissions: [...session.permissions, 'lessons.read', ...(takeUp ? ['lessons.take-up'] : [])] };
}

const ROW: TicketRow = {
  ticketId: 4,
  customerId: 5,
  from: 'Maya Okafor',
  fromContactForm: false,
  kind: 'Question',
  firstWords: MAYAS_TICKET,
  opened: '2027-02-10T01:40:00Z',
  status: 'New',
  since: '2027-02-10T01:40:00Z',
  whoHasIt: 'Nobody yet',
  waitingFor: 'Customer Service',
  packageName: null,
  care: false,
  yours: false,
};

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

// ------------------------------------------------------------------ the list

test('"Tickets" opens Customer Service\'s portal: what waits for us first, in the order the backend gives, then the rest', async () => {
  backend(SAM, {
    ...SERVICE,
    'GET /api/service/tickets': [
      { ...ROW, ticketId: 7, from: 'Ana Silva', firstWords: 'A plug clicks.', kind: 'Something we installed', packageName: 'Care', care: true, opened: '2027-02-10T15:00:00Z' },
      ROW,
      { ...ROW, ticketId: 2, customerId: null, from: 'Jordan Lee', fromContactForm: true, kind: 'From the contact form', firstWords: 'Do you install door locks?', whoHasIt: 'Sam Carter', yours: true },
      { ...ROW, ticketId: 5, from: 'Lena Fox', firstWords: 'How do I add a room?', status: 'Answered', whoHasIt: 'Sam Carter', waitingFor: 'Lena', packageName: 'Plus', yours: true },
      { ...ROW, ticketId: 3, from: 'Omar Aziz', firstWords: 'The app is slow.', status: 'Closed', whoHasIt: 'Sam Carter', waitingFor: null },
    ],
  });
  open('/portal/service');
  const forUs = within(await screen.findByRole('table', { name: 'Tickets waiting for us' })).getAllByRole('row').slice(1);
  expect(forUs.map((row) => row.textContent)).toEqual([
    'Ana SilvaCareSomething we installed: A plug clicks.Wed, Feb 10, 10:00 amNewNobody yetCustomer Service',
    `Maya OkaforNo package${MAYAS_TICKET}Tue, Feb 9, 8:40 pmNewNobody yetCustomer Service`,
    'Jordan LeeContact form YoursDo you install door locks?Tue, Feb 9, 8:40 pmNewSam CarterCustomer Service',
  ]);
  expect(within(forUs[1]).getByRole('link', { name: 'Open the ticket of Maya Okafor, number 4' })).toHaveAttribute('href', '/portal/service/tickets/4');
  expect(within(screen.getByRole('table', { name: 'Tickets waiting for someone else' })).getAllByRole('row')[1]).toHaveTextContent('Lena FoxPlus YoursHow do I add a room?');
  expect(within(screen.getByRole('table', { name: 'Tickets that are solved or closed' })).getAllByRole('row')[1]).toHaveTextContent('Omar AzizNo packageThe app is slow.Tue, Feb 9, 8:40 pmClosedSam CarterNobody');
  expect(screen.getByText(/Customers with the Care package are answered first, then the oldest ticket\. A ticket is solved only when the customer says so\./)).toBeInTheDocument();
});

test('"Tickets" says when nothing waits, and when the role may not see it', async () => {
  backend(SAM, { ...SERVICE, 'GET /api/service/tickets': [] });
  const empty = open('/portal/service/tickets');
  expect(await screen.findByText('No ticket waits for us.')).toBeInTheDocument();
  empty.unmount();

  backend(SAM, { ...SERVICE, 'GET /api/service/tickets': answer(403, {}) });
  open('/portal/service/tickets');
  expect(await screen.findByRole('alert')).toHaveTextContent('This belongs to another role. Each role opens only its own pages.');
});

test('"Tickets" shows a long list 20 tickets at a time, and each part has its own pages', async () => {
  const solved = Array.from({ length: 21 }, (_, index): TicketRow => ({ ...ROW, ticketId: 100 + index, from: `Customer ${index + 1}`, status: 'Solved', whoHasIt: 'Sam Carter', waitingFor: 'Nobody' }));
  backend(SAM, { ...SERVICE, 'GET /api/service/tickets': [ROW, ...solved] });
  open('/portal/service/tickets');
  const over = await screen.findByRole('table', { name: 'Tickets that are solved or closed' });
  expect(within(over).getAllByRole('row')).toHaveLength(21); // the column names and 20 tickets
  expect(within(over).queryByText('Customer 21')).not.toBeInTheDocument();
  expect(screen.queryByRole('navigation', { name: 'Pages of tickets waiting for us' })).not.toBeInTheDocument();

  const pages = screen.getByRole('navigation', { name: 'Pages of tickets that are solved or closed' });
  await userEvent.click(within(pages).getByRole('button', { name: 'Next' }));
  expect(within(over).getByText('Customer 21')).toBeInTheDocument();
  expect(within(over).getAllByRole('row')).toHaveLength(2);
  expect(screen.getByRole('table', { name: 'Tickets waiting for us' })).toHaveTextContent('Maya Okafor');
});

test('"Tickets" keeps the kind and the words of a ticket in one piece, so a phone shows both beside the name of the column', async () => {
  backend(SAM, { ...SERVICE, 'GET /api/service/tickets': [{ ...ROW, kind: 'Something we installed' }] });
  open('/portal/service/tickets');
  const [wrote] = within(await screen.findByRole('table', { name: 'Tickets waiting for us' })).getAllByRole('cell');
  expect(wrote).toHaveTextContent(`Something we installed: ${MAYAS_TICKET}`);
  // On a phone the cell is a grid, and each piece directly inside it takes a place of its own.
  expect(wrote.childNodes).toHaveLength(1);
});

// ------------------------------------------------------------------ one ticket

test('a ticket: the specialist takes it, sees the rest of her record beside it, and answers once', async () => {
  const taken = vi.fn(() => SAMS);
  const answered = vi.fn(() => ticket({ ...SAMS, status: 'Answered', waitingFor: 'Maya', statuses: [NEW, ANSWERED], messages: [SHE_WROTE, SAM_WROTE], seen: { statusId: 2, changes: 2 } }));
  backend(SAM, { ...SERVICE, 'GET /api/service/tickets/4': ticket(), 'POST /api/service/tickets/4/take': taken, 'POST /api/service/tickets/4/answer': answered });
  open('/portal/service/tickets/4');
  const user = userEvent.setup();
  expect(await screen.findByRole('heading', { level: 2, name: 'Maya Okafor' })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Back to the tickets' })).toHaveAttribute('href', '/portal/service/tickets');
  expect(within(screen.getByRole('list', { name: 'Messages' })).getAllByRole('listitem')[0]).toHaveTextContent(`Maya Okafor · Tue, Feb 9, 8:40 pm${MAYAS_TICKET}`);
  expect(screen.getByText('Take this ticket to answer it.')).toBeInTheDocument();
  expect(screen.queryByRole('form', { name: 'Answer this ticket' })).not.toBeInTheDocument();

  // Beside it: which sensor is in which room, how it was set up, and what was fixed.
  const beside = screen.getByRole('complementary', { name: "The rest of Maya's record" });
  expect(within(beside).getByRole('link', { name: '717-555-0101' })).toHaveAttribute('href', 'tel:717-555-0101');
  expect(beside).toHaveTextContent('Free help untilFebruary 27, 2027 Free now');
  expect(beside).toHaveTextContent('Warranty untilJanuary 28, 2028 Under warranty');
  expect(beside).toHaveTextContent('PackageNo package');
  expect(within(beside).getByRole('table', { name: 'What is in the home, room by room' })).toHaveTextContent('Sensors that turn off the lights');
  expect(within(beside).getByRole('list', { name: 'How it was set up' })).toHaveTextContent('Lights off when nobody is in the room. To try it: Leave each room, and wait ten minutes');
  expect(within(beside).getByRole('list', { name: 'Fixes' })).toHaveTextContent('Put the sensor on another wall, away from the curtain.');
  expect(within(beside).getByRole('link', { name: "Open Maya's whole record" })).toHaveAttribute('href', '/portal/service/customers/5');

  await user.click(screen.getByRole('button', { name: 'Take this ticket' }));
  expect(taken).toHaveBeenCalledWith({ seen: { statusId: 1, changes: 1 } });
  expect(await screen.findByRole('status')).toHaveTextContent('You have this ticket now.');

  const form = screen.getByRole('form', { name: 'Answer this ticket' });
  await user.click(within(form).getByRole('button', { name: 'Send my answer' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Write your answer.');
  // A ready answer is inserted as it is, and can be replaced.
  await user.click(within(form).getByRole('button', { name: 'Insert: A burning smell, or a hot outlet' }));
  expect(within(form).getByRole('textbox', { name: /Your answer/ })).toHaveValue("Please leave it alone: don't touch the outlet.");
  await user.clear(within(form).getByRole('textbox', { name: /Your answer/ }));
  await user.type(within(form).getByRole('textbox', { name: /Your answer/ }), SAMS_ANSWER);
  await user.dblClick(within(form).getByRole('button', { name: 'Send my answer' }));
  await waitFor(() => expect(answered).toHaveBeenCalledTimes(1));
  expect(answered).toHaveBeenCalledWith({ seen: { statusId: 1, changes: 1 }, text: SAMS_ANSWER });

  expect(await screen.findByText('Maya got an email that we answered. The ticket waits for Maya now.')).toBeInTheDocument();
  expect(screen.getByText(/Only Maya says it is solved\. If Maya never writes back, we ask once more on day 3, and on day 7 the ticket is closed: no answer\./)).toBeInTheDocument();
  expect(within(screen.getByRole('table', { name: 'Every status of this ticket' })).getAllByRole('row').slice(1).map((row) => row.textContent)).toEqual([
    'NewTue, Feb 9, 8:40 pmNobody yetCustomer Service12 hours 25 minutes',
    'AnsweredWed, Feb 10, 9:05 amSam CarterMaya11 hours 55 minutes, so far',
  ]);
});

test('a ticket: "I\'ll call you" is saved, a problem goes to Operations, and what the backend refuses is shown', async () => {
  const called = vi.fn(() => ticket({ ...SAMS, calls: [{ id: 1, requestId: 1, at: '2027-02-10T15:00:00Z', by: 'Sam Carter, Customer support specialist', answered: true, about: 'We went through the app together.' }], seen: { statusId: 1, changes: 2 } }));
  const handed = vi.fn(() =>
    ticket({ ...SAMS, status: 'Answered', waitingFor: 'Operations', actions: ['answer', 'call', 'refund', 'lesson'], visits: [fix({ id: 9, why: 'The sensor in the living room is dead.', ticketId: 4, answerId: null })], seen: { statusId: 2, changes: 3 } }),
  );
  backend(SAM, {
    ...SERVICE,
    'GET /api/service/tickets/4': SAMS,
    'POST /api/service/tickets/4/call': called,
    'POST /api/service/tickets/4/to-operations': handed,
    'GET /api/service/tickets/5': { ...SAMS, ticketId: 5 },
    'POST /api/service/tickets/5/to-operations': answer(400, { message: 'This ticket changed while you were looking at it. Look at it again.' }),
  });
  const page = open('/portal/service/tickets/4');
  const user = userEvent.setup();
  const call = await screen.findByRole('form', { name: 'Save a call' });
  expect(within(call).getByRole('link', { name: '717-555-0101' })).toBeInTheDocument();
  await user.click(within(call).getByRole('button', { name: 'Save the call' }));
  expect(within(call).getByRole('alert')).toHaveTextContent("Choose: Maya answered, or didn't.");
  await user.click(within(call).getByRole('radio', { name: 'Yes' }));
  await user.click(within(call).getByRole('button', { name: 'Save the call' }));
  expect(within(call).getByRole('alert')).toHaveTextContent('Write what you talked about.');
  await user.type(within(call).getByRole('textbox', { name: 'What you talked about' }), 'We went through the app together.');
  await user.click(within(call).getByRole('button', { name: 'Save the call' }));
  await waitFor(() => expect(called).toHaveBeenCalledWith({ seen: { statusId: 1, changes: 1 }, answered: true, about: 'We went through the app together.' }));
  expect(await screen.findByRole('list', { name: 'Calls about this ticket' })).toHaveTextContent('Wed, Feb 10, 10:00 am: We went through the app together. Sam Carter, Customer support specialist');

  const hand = screen.getByRole('form', { name: 'Hand it to Operations' });
  expect(hand).toHaveTextContent('Under the 12-month warranty, Operations goes back and fixes it, or replaces the smart device, for free. After the warranty it is a new quote.');
  await user.click(within(hand).getByRole('button', { name: 'Hand it to Operations' }));
  expect(within(hand).getByRole('alert')).toHaveTextContent("Write what doesn't work. The installation specialist reads it.");
  await user.type(within(hand).getByRole('textbox', { name: /What doesn't work/ }), 'The sensor in the living room is dead.');
  await user.click(within(hand).getByRole('button', { name: 'Hand it to Operations' }));
  await waitFor(() => expect(handed).toHaveBeenCalledWith({ seen: { statusId: 1, changes: 2 }, why: 'The sensor in the living room is dead.' }));
  expect(await screen.findByText('Operations has it now. An installation specialist calls Maya and plans the visit.')).toBeInTheDocument();
  expect(screen.queryByRole('form', { name: 'Hand it to Operations' })).not.toBeInTheDocument();
  expect(screen.getByRole('list', { name: 'What Operations fixes for this ticket' })).toHaveTextContent('To fix: The sensor in the living room is dead. No time planned yet');
  page.unmount();

  open('/portal/service/tickets/5');
  const again = await screen.findByRole('form', { name: 'Hand it to Operations' });
  await user.type(within(again).getByRole('textbox', { name: /What doesn't work/ }), 'A plug is dead.');
  await user.click(within(again).getByRole('button', { name: 'Hand it to Operations' }));
  const refusal = await screen.findByText('This ticket changed while you were looking at it. Look at it again.');
  expect(within(refusal.parentElement as HTMLElement).getByRole('button', { name: 'Look again' })).toBeInTheDocument();
});

test('a ticket: $50 is approved at once, $150 waits for the manager, and never more than she paid', async () => {
  const small = refund();
  const big = refund({ id: 2, amountCents: 15000, state: 'Waiting', decidedAt: null, decidedWhy: null, approvedCents: null, withinLimit: false, why: 'Two evenings without light.' });
  const asked = vi.fn((sent: unknown) =>
    (sent as { amountCents: number }).amountCents === 5000
      ? ticket({ ...SAMS, refunds: [small], refundRoom: { limitCents: 10000, hadCents: 5000, aloneCents: 5000, mostCents: 295000 }, seen: { statusId: 1, changes: 2 } })
      : ticket({ ...SAMS, refunds: [small, big], refundRoom: { limitCents: 10000, hadCents: 5000, aloneCents: 5000, mostCents: 295000 }, seen: { statusId: 1, changes: 3 } }),
  );
  backend(SAM, { ...SERVICE, 'GET /api/service/tickets/4': SAMS, 'POST /api/service/tickets/4/refund': asked });
  open('/portal/service/tickets/4');
  const user = userEvent.setup();
  let form = await screen.findByRole('form', { name: 'Give money back' });
  expect(form).toHaveTextContent('A customer support specialist approves up to $100 for one customer in all. Maya has had $0 so far, so up to $100 is approved at once. Above that, the customer support manager decides, and never the person who asked. Finance pays.');
  expect(form).toHaveTextContent("At most $3,000: what Maya paid and didn't get back.");

  await user.click(within(form).getByRole('button', { name: 'Ask for this refund' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Type the amount to give back, such as 50 or 49.50.');
  await user.type(within(form).getByRole('textbox', { name: /Amount in dollars/ }), '3000.01');
  await user.click(within(form).getByRole('button', { name: 'Ask for this refund' }));
  expect(within(form).getByRole('alert')).toHaveTextContent("Maya paid $3,000 that isn't paid back yet. A refund is never more than that.");
  await user.clear(within(form).getByRole('textbox', { name: /Amount in dollars/ }));
  await user.type(within(form).getByRole('textbox', { name: /Amount in dollars/ }), '50');
  await user.click(within(form).getByRole('button', { name: 'Ask for this refund' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Write why. Maya reads it.');
  expect(asked).not.toHaveBeenCalled();
  await user.type(within(form).getByRole('textbox', { name: /Why/ }), 'The sensor was set up wrong, and she lost an evening.');
  await user.dblClick(within(form).getByRole('button', { name: 'Ask for this refund' }));
  await waitFor(() => expect(asked).toHaveBeenCalledTimes(1));
  expect(asked).toHaveBeenCalledWith({ seen: { statusId: 1, changes: 1 }, amountCents: 5000, why: 'The sensor was set up wrong, and she lost an evening.' });
  expect(await screen.findByText('You approved $50. Finance pays it, and Maya got an email.')).toBeInTheDocument();
  expect(screen.getByRole('list', { name: 'Refunds from this ticket' })).toHaveTextContent('$50 approved by Sam Carter alone, within the $100 for one customer');

  form = screen.getByRole('form', { name: 'Give money back' });
  expect(form).toHaveTextContent('Maya has had $50 so far, so up to $50 is approved at once.');
  expect(within(form).getByRole('textbox', { name: /Amount in dollars/ })).toHaveValue('');
  await user.type(within(form).getByRole('textbox', { name: /Amount in dollars/ }), '150');
  await user.type(within(form).getByRole('textbox', { name: /Why/ }), 'Two evenings without light.');
  await user.click(within(form).getByRole('button', { name: 'Ask for this refund' }));
  expect(await screen.findByText('$150 is more than you may approve alone for Maya, so it waits on "Refunds to decide" for someone else. Maya gets an email when it is decided.')).toBeInTheDocument();
  expect(within(screen.getByRole('list', { name: 'Refunds from this ticket' })).getAllByRole('listitem')[1]).toHaveTextContent('$150 asked by Sam Carter, Wed, Feb 10, 10:00 am: Two evenings without light. Waits for the customer support manager');
});

test('a ticket: "Tell Operations and Product and Services what happened" saves a short lesson, once', async () => {
  const solved = ticket({ ...SAMS, status: 'Solved', waitingFor: null, statuses: [NEW, { ...ANSWERED, lastedSeconds: 42900 }, SOLVED], messages: [SHE_WROTE, SAM_WROTE, IT_WORKS], actions: ['lesson'], seen: { statusId: 3, changes: 3 } });
  const told = vi.fn(() => ({ ...solved, lesson: LESSON, actions: [], seen: { statusId: 3, changes: 4 } }));
  backend(SAM, { ...SERVICE, 'GET /api/service/tickets/4': solved, 'POST /api/service/tickets/4/lesson': told });
  open('/portal/service/tickets/4');
  const user = userEvent.setup();
  const form = await screen.findByRole('form', { name: 'Tell Operations and Product and Services what happened' });
  // The ticket table of the journey: the last status of a ticket that is over has no length.
  expect(within(screen.getByRole('table', { name: 'Every status of this ticket' })).getAllByRole('row').slice(1).map((row) => row.textContent)).toEqual([
    'NewTue, Feb 9, 8:40 pmNobody yetCustomer Service12 hours 25 minutes',
    'AnsweredWed, Feb 10, 9:05 amSam CarterMaya11 hours 55 minutes',
    'SolvedWed, Feb 10, 9:00 pmSam CarterNobody',
  ]);
  expect(screen.queryByRole('form', { name: 'Answer this ticket' })).not.toBeInTheDocument();

  await user.click(within(form).getByRole('button', { name: 'Tell Operations and Product and Services what happened' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Write what happened, in a sentence or two.');
  await user.type(within(form).getByRole('textbox', { name: 'What happened' }), LESSON.whatHappened);
  await user.click(within(form).getByRole('button', { name: 'Tell Operations and Product and Services what happened' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Write what we do from now on.');
  await user.type(within(form).getByRole('textbox', { name: /What we do from now on/ }), LESSON.whatWeDo);
  await user.dblClick(within(form).getByRole('button', { name: 'Tell Operations and Product and Services what happened' }));
  await waitFor(() => expect(told).toHaveBeenCalledTimes(1));
  expect(told).toHaveBeenCalledWith({ seen: { statusId: 3, changes: 3 }, whatHappened: LESSON.whatHappened, whatWeDo: LESSON.whatWeDo });
  expect(await screen.findByText('Operations and Product and Services can read it now, on "What we learned".')).toBeInTheDocument();
  expect(screen.queryByRole('form', { name: 'Tell Operations and Product and Services what happened' })).not.toBeInTheDocument();
  expect(screen.getByText('No department has taken it up yet.', { exact: false })).toHaveTextContent('Told by Sam Carter, Thu, Feb 11, 9:00 am.');
});

test('a question from the contact form shows no customer, links no record, and reminds the specialist of the rule', async () => {
  const RULE = "We don't know who is asking here. If they ask about a customer's home, we tell them nothing: not whether someone is our customer, and nothing about what is in a home. We talk about a home only with its customer, on their own page.";
  backend(SAM, {
    ...SERVICE,
    'GET /api/service/tickets/2': ticket({
      ticketId: 2,
      fromContactForm: true,
      customerId: null,
      requestId: null,
      name: 'Jordan Lee',
      email: 'jordan.lee@example.com',
      kind: 'From the contact form',
      whoHasIt: 'Sam Carter',
      yours: true,
      messages: [{ ...SHE_WROTE, by: 'Jordan Lee', text: 'My neighbor at 123 Example Street has your lights. Which sensors does she have?' }],
      refundRoom: null,
      beside: null,
      rule: RULE,
      actions: ['answer', 'lesson'],
    }),
  });
  open('/portal/service/tickets/2');
  expect(await screen.findByText(RULE)).toBeInTheDocument();
  const beside = screen.getByRole('complementary', { name: 'Who is asking' });
  expect(beside).toHaveTextContent("We don't know who is asking");
  expect(beside).toHaveTextContent('No customer\'s record is beside it, and none is opened from here. We answer by email, to the address they typed: jordan.lee@example.com');
  expect(screen.queryByRole('link', { name: /record/ })).not.toBeInTheDocument();
  expect(screen.queryByRole('table', { name: 'What is in the home, room by room' })).not.toBeInTheDocument();
  expect(screen.queryByRole('form', { name: 'Save a call' })).not.toBeInTheDocument();
  expect(screen.queryByRole('form', { name: 'Give money back' })).not.toBeInTheDocument();
  expect(screen.queryByRole('form', { name: 'Hand it to Operations' })).not.toBeInTheDocument();
  expect(screen.getByRole('form', { name: 'Answer this ticket' })).toHaveTextContent('It goes by email to the address they typed. Say nothing about any customer or any home.');
});

test("a ticket someone else has can be taken over, a reader without the work only reads, and a missing ticket says so", async () => {
  const theirs = ticket({ whoHasIt: 'Sam Carter', actions: ['take-over'] });
  const over = vi.fn(() => ticket({ whoHasIt: 'Ruth Cohen', yours: true, actions: ['answer', 'call', 'refund', 'lesson'] }));
  backend(RUTH, { ...SERVICE, 'GET /api/service/tickets/4': theirs, 'POST /api/service/tickets/4/take-over': over });
  const managers = open('/portal/service/tickets/4');
  const user = userEvent.setup();
  expect(await screen.findByText('Sam Carter has this ticket.')).toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: 'Take it over from Sam Carter' }));
  expect(await screen.findByRole('form', { name: 'Answer this ticket' })).toBeInTheDocument();
  managers.unmount();

  backend(KENJI, { ...SERVICE, 'GET /api/service/tickets/4': ticket({ actions: [] }) });
  const readers = open('/portal/service/tickets/4');
  expect(await screen.findByRole('list', { name: 'Messages' })).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Take this ticket' })).not.toBeInTheDocument();
  expect(screen.queryByRole('form')).not.toBeInTheDocument();
  readers.unmount();

  backend(SAM, { ...SERVICE, 'GET /api/service/tickets/99': answer(404, { message: 'There is no ticket with this number.' }) });
  open('/portal/service/tickets/99');
  expect(await screen.findByRole('alert')).toHaveTextContent('There is no ticket with this number.');
});

// ------------------------------------------------------------------ refunds to decide

test('"Refunds to decide": a ticket\'s refund links its ticket, and nobody decides the one they asked for', async () => {
  const waiting = refund({ id: 2, amountCents: 15000, state: 'Waiting', decidedAt: null, decidedWhy: null, approvedCents: null, withinLimit: false, askedBy: 'Ruth Cohen', youMayDecide: false });
  backend(RUTH, { ...SERVICE, 'GET /api/service/refunds': [waiting, refund()] });
  open('/portal/service/refunds');
  const card = await screen.findByRole('article', { name: 'Refund for Maya Okafor' });
  expect(within(card).getByRole('link', { name: 'Ticket 4' })).toHaveAttribute('href', '/portal/service/tickets/4');
  expect(card).toHaveTextContent('Asked for$150');
  expect(within(card).getByText('You asked for this refund, so someone else decides it.')).toBeInTheDocument();
  expect(within(card).queryByRole('form')).not.toBeInTheDocument();
  expect(within(screen.getByRole('table', { name: 'Refunds that are decided' })).getAllByRole('row')[1]).toHaveTextContent(
    '$50 approved by Sam Carter alone, within the $100 for one customer: The sensor was set up wrong, and she lost an evening.. Finance has not paid it yet.',
  );
  expect(screen.getByText(/From a ticket, a customer support specialist approves up to \$100 for one customer in all/)).toBeInTheDocument();
});

// ------------------------------------------------------------------ packages

test('"Packages": what customers have, and Care\'s yearly review call when it is due, saved once', async () => {
  const called = vi.fn(() => [{ ...SOLD, nextReviewOn: '2029-03-02', reviewDue: false }]);
  backend(SAM, {
    ...SERVICE,
    'GET /api/service/packages': [SOLD, { ...SOLD, id: 2, customerId: 6, customer: 'Ana Silva', name: 'Plus', priceCents: 1200, nextReviewOn: null, reviewDue: false, endedAt: '2027-05-01T15:00:00Z', monthsPaid: 2 }],
    'POST /api/service/packages/1/review-call': called,
    'GET /api/product/package-guide': OFFERS,
  });
  open('/portal/service/packages');
  const user = userEvent.setup();
  const rows = within(await screen.findByRole('table', { name: 'Packages customers have' })).getAllByRole('row');
  expect(rows[1]).toHaveTextContent('Maya OkaforCare, $25 a monthTue, Mar 2, 10:00 amApril 1, 2028 Paid13March 2, 2028 Due');
  expect(rows[2]).toHaveTextContent('Ana SilvaPlus, $12 a monthTue, Mar 2, 10:00 amApril 1, 2028 Stopped2None');
  expect(within(rows[1]).getByRole('link', { name: 'Maya Okafor' })).toHaveAttribute('href', '/portal/service/customers/5');

  const form = screen.getByRole('form', { name: 'The yearly review call with Maya Okafor' });
  await user.click(within(form).getByRole('button', { name: 'Save the call' }));
  expect(within(form).getByRole('alert')).toHaveTextContent("Choose: Maya answered, or didn't.");
  await user.click(within(form).getByRole('radio', { name: 'Yes' }));
  await user.type(within(form).getByRole('textbox', { name: 'What you talked about' }), 'Everything works. She added a reading lamp.');
  await user.dblClick(within(form).getByRole('button', { name: 'Save the call' }));
  await waitFor(() => expect(called).toHaveBeenCalledTimes(1));
  expect(called).toHaveBeenCalledWith({ nextReviewOn: '2028-03-02', answered: true, about: 'Everything works. She added a reading lamp.' });
  expect(await screen.findByText('The review call with Maya Okafor is saved on the record. The next one is in a year.')).toBeInTheDocument();
  expect(screen.queryByRole('form', { name: 'The yearly review call with Maya Okafor' })).not.toBeInTheDocument();

  // Below it, what we offer, exactly as Product and Services keeps it.
  expect(within(screen.getByRole('table', { name: 'The support packages we offer' })).getAllByRole('row').map((row) => row.textContent)).toEqual([
    'PackagePriceWhat is in it',
    'No package$0The help articles, and the warranty.',
    'Plus$12 a monthPersonal help from a team member, by message or by phone.',
    'Care$25 a monthEverything in Plus. You are answered first, and we call once a year to review your home.',
  ]);
});

test('"Packages" says when nobody has one, and Product and Services reads the packages on its own portal', async () => {
  backend(SAM, { ...SERVICE, 'GET /api/service/packages': [], 'GET /api/product/package-guide': OFFERS });
  const service = open('/portal/service/packages');
  expect(await screen.findByText('No customer has taken a package yet.')).toBeInTheDocument();
  service.unmount();

  backend({ ...TESS, permissions: [...TESS.permissions, 'product.package-guide.read'] }, { ...PRODUCT, 'GET /api/product/package-guide': OFFERS });
  open('/portal/product/support-packages');
  expect(await screen.findByRole('heading', { level: 2, name: 'Support packages' })).toBeInTheDocument();
  expect(await screen.findByRole('table', { name: 'The support packages we offer' })).toHaveTextContent('Care$25 a month');
});

// ------------------------------------------------------------------ help articles

const ARTICLE: ArticleToEdit = { id: 3, slug: 'the-light-goes-off-while-i-read', title: 'The light goes off while I read', category: 'Your sensors', summary: 'Why a sensor thinks the room is empty.', body: 'Your sensor looks for movement.\n\nChange 10 minutes to 30.', keywords: 'sensor reading light', updatedOn: '2027-02-11' };

test('"Help articles": the customer experience specialist adds, changes and takes out an article', async () => {
  const added = vi.fn(() => [ARTICLE, { ...ARTICLE, id: 4, slug: 'add-a-room', title: 'Add a room' }]);
  const changed = vi.fn(() => [{ ...ARTICLE, summary: 'Why the light goes off when you sit still.' }]);
  const removed = vi.fn(() => []);
  backend(KENJI, {
    ...SERVICE,
    'GET /api/service/articles': [ARTICLE],
    'POST /api/service/articles': added,
    'POST /api/service/articles/3': changed,
    'DELETE /api/service/articles/3': removed,
  });
  open('/portal/service/help-articles');
  const user = userEvent.setup();
  const line = await screen.findByRole('article', { name: 'The light goes off while I read' });
  expect(line).toHaveTextContent('Your sensors · Updated on February 11, 2027 · Why a sensor thinks the room is empty.');
  expect(within(line).getByRole('link', { name: 'The light goes off while I read' })).toHaveAttribute('href', '/help/the-light-goes-off-while-i-read');

  await user.click(screen.getByRole('button', { name: 'Add an article' }));
  const fresh = screen.getByRole('form', { name: 'A new article' });
  await user.click(within(fresh).getByRole('button', { name: 'Save the article' }));
  expect(within(fresh).getByRole('alert')).toHaveTextContent('Give the article a title.');
  await user.type(within(fresh).getByRole('textbox', { name: 'Title' }), 'Add a room');
  await user.type(within(fresh).getByRole('textbox', { name: 'Category' }), 'Your app');
  await user.type(within(fresh).getByRole('textbox', { name: /Summary/ }), 'How to add a room in the app.');
  await user.click(within(fresh).getByRole('button', { name: 'Save the article' }));
  expect(within(fresh).getByRole('alert')).toHaveTextContent('Write the article.');
  expect(added).not.toHaveBeenCalled();
  await user.type(within(fresh).getByRole('textbox', { name: /The article/ }), 'Open the app.');
  await user.dblClick(within(fresh).getByRole('button', { name: 'Save the article' }));
  await waitFor(() => expect(added).toHaveBeenCalledTimes(1));
  expect(added).toHaveBeenCalledWith({ title: 'Add a room', category: 'Your app', summary: 'How to add a room in the app.', body: 'Open the app.', keywords: '' });
  expect(await screen.findByText('The article is in the help center now.')).toHaveAttribute('role', 'status');
  expect(screen.getByText('2 articles')).toHaveAttribute('role', 'status');
  expect(screen.getByRole('article', { name: 'Add a room' })).toBeInTheDocument();

  await user.click(screen.getByRole('button', { name: 'Change "The light goes off while I read"' }));
  const change = screen.getByRole('form', { name: 'Change "The light goes off while I read"' });
  expect(within(change).getByRole('textbox', { name: /The article/ })).toHaveValue('Your sensor looks for movement.\n\nChange 10 minutes to 30.');
  await user.clear(within(change).getByRole('textbox', { name: /Summary/ }));
  await user.type(within(change).getByRole('textbox', { name: /Summary/ }), 'Why the light goes off when you sit still.');
  await user.click(within(change).getByRole('button', { name: 'Save the article' }));
  await waitFor(() => expect(changed).toHaveBeenCalledWith({ title: ARTICLE.title, category: ARTICLE.category, summary: 'Why the light goes off when you sit still.', body: ARTICLE.body, keywords: ARTICLE.keywords }));
  expect(await screen.findByText('"The light goes off while I read" is changed in the help center.')).toHaveAttribute('role', 'status');

  await user.click(screen.getByRole('button', { name: 'Take out "The light goes off while I read"' }));
  expect(removed).not.toHaveBeenCalled();
  const ask = screen.getByRole('group', { name: 'Take out "The light goes off while I read"' });
  await user.click(within(ask).getByRole('button', { name: 'Yes, take it out' }));
  await waitFor(() => expect(removed).toHaveBeenCalledTimes(1));
  expect(await screen.findByText('The help center has no articles.')).toBeInTheDocument();
});

test('"Help articles" shows what the backend refuses, and a customer support specialist has no such page', async () => {
  backend(KENJI, { ...SERVICE, 'GET /api/service/articles': [ARTICLE], 'POST /api/service/articles': answer(400, { message: 'The help center has an article with this title already.' }) });
  const editors = open('/portal/service/help-articles');
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Add an article' }));
  const form = screen.getByRole('form', { name: 'A new article' });
  await user.type(within(form).getByRole('textbox', { name: 'Title' }), ARTICLE.title);
  await user.type(within(form).getByRole('textbox', { name: 'Category' }), 'Your sensors');
  await user.type(within(form).getByRole('textbox', { name: /Summary/ }), 'Again.');
  await user.type(within(form).getByRole('textbox', { name: /The article/ }), 'Again.');
  await user.click(within(form).getByRole('button', { name: 'Save the article' }));
  expect(await within(form).findByRole('alert')).toHaveTextContent('The help center has an article with this title already.');
  await user.click(within(form).getByRole('button', { name: "Don't save" }));
  expect(screen.queryByRole('form', { name: 'A new article' })).not.toBeInTheDocument();
  editors.unmount();

  backend(SAM, SERVICE);
  open('/portal/service/help-articles');
  expect(await screen.findByRole('heading', { name: "This page doesn't exist" })).toBeInTheDocument();
});

// ------------------------------------------------------------------ what customers say

const WEEK: AnswersOfTheWeek = {
  weekStarts: '2027-03-01',
  weekEnds: '2027-03-07',
  thisWeek: [{ firstName: 'Maya', happy: true, words: "Yes. I don't walk around at night anymore.", answeredAt: '2027-03-02T03:00:00Z', journeyDays: 16, customerId: null }],
  earlier: [{ firstName: 'Ana', happy: false, words: null, answeredAt: '2027-02-20T15:00:00Z', journeyDays: 1, customerId: null }],
  asked: 3,
  notAnswered: 1,
};

test('"What customers say": the founder and the CEO read a first name, her words and how long the journey took, and open no record', async () => {
  backend(VICTOR, { ...EXECUTIVE, 'GET /api/executive/what-customers-say': WEEK });
  open('/portal/executive');
  expect(await screen.findByRole('heading', { level: 2, name: 'What customers say' })).toBeInTheDocument();
  const now = await screen.findByRole('list', { name: "This week's answers" });
  expect(now).toHaveTextContent('Yes Maya: "Yes. I don\'t walk around at night anymore." Mon, Mar 1, 10:00 pm. From the first request to the signed list: 16 days.');
  expect(screen.getByRole('list', { name: 'Earlier answers' })).toHaveTextContent('No Ana, without words. Sat, Feb 20, 10:00 am. From the first request to the signed list: 1 day.');
  expect(screen.getByText('March 1, 2027 to March 7, 2027')).toBeInTheDocument();
  expect(screen.getByText('Customers we asked, in all').parentElement).toHaveTextContent('3');
  expect(screen.getByText("Haven't answered yet").parentElement).toHaveTextContent('1');
  expect(screen.queryByRole('link', { name: 'Maya' })).not.toBeInTheDocument();
});

test('"What customers say" in Customer Service opens the record, and says when nobody answered this week', async () => {
  backend(SAM, { ...SERVICE, 'GET /api/service/happy-answers': { ...WEEK, thisWeek: [], earlier: [{ ...WEEK.thisWeek[0], customerId: 5 }] } });
  open('/portal/service/what-customers-say');
  expect(await screen.findByText('No customer has answered this week.')).toBeInTheDocument();
  expect(within(screen.getByRole('list', { name: 'Earlier answers' })).getByRole('link', { name: 'Maya' })).toHaveAttribute('href', '/portal/service/customers/5');
});

// ------------------------------------------------------------------ what we learned

test('"What we learned" on Operations\' portal: the lesson without the customer, and "We took this up" once', async () => {
  const forOperations = { ...LESSON, ticketId: null, about: null, youMayTakeUp: true };
  const taken = vi.fn(() => [{ ...forOperations, youMayTakeUp: false, takenUp: [{ department: 'Operations', by: 'Dana Brooks, Installation specialist', at: '2027-02-11T15:00:00Z' }] }]);
  backend(withLessons(DANA, true), { ...OPERATIONS, 'GET /api/lessons': [forOperations], 'POST /api/lessons/1/taken-up': taken });
  open('/portal/operations/what-we-learned');
  const user = userEvent.setup();
  const card = await screen.findByRole('article', { name: 'What we learned on Thu, Feb 11, 9:00 am' });
  expect(card).toHaveTextContent('What happened: A customer read in her living room, and the light went off every ten minutes.');
  expect(card).toHaveTextContent('What we do from now on: From now on, Dana asks every customer: "Where do you sit still?" Those rooms get 30 minutes from the first day.');
  expect(card).toHaveTextContent('Not taken up yet');
  expect(card).not.toHaveTextContent(MAYAS_TICKET);
  expect(within(card).queryByRole('link')).not.toBeInTheDocument();

  await user.dblClick(within(card).getByRole('button', { name: 'We took this up' }));
  await waitFor(() => expect(taken).toHaveBeenCalledTimes(1));
  expect(await screen.findByRole('status')).toHaveTextContent('Saved: your department took it up.');
  expect(within(screen.getByRole('list', { name: 'Who took it up' })).getByRole('listitem')).toHaveTextContent('Taken up Operations: Dana Brooks, Installation specialist, Thu, Feb 11, 10:00 am');
  expect(screen.queryByRole('button', { name: 'We took this up' })).not.toBeInTheDocument();
});

test('"What we learned": Product and Services reads it too, Customer Service sees the ticket, and an empty list says so', async () => {
  backend(withLessons(TESS, false), { ...PRODUCT, 'GET /api/lessons': [] });
  const product = open('/portal/product/what-we-learned');
  expect(await screen.findByText('No ticket has taught us anything yet.')).toBeInTheDocument();
  product.unmount();

  backend(SAM, { ...SERVICE, 'GET /api/lessons': [LESSON] });
  open('/portal/service/what-we-learned');
  const card = await screen.findByRole('article', { name: 'What we learned on Thu, Feb 11, 9:00 am' });
  expect(within(card).getByRole('link', { name: 'ticket 4' })).toHaveAttribute('href', '/portal/service/tickets/4');
  expect(card).toHaveTextContent(`From ticket 4: "${MAYAS_TICKET}"`);
  expect(within(card).queryByRole('button', { name: 'We took this up' })).not.toBeInTheDocument();
});

// ------------------------------------------------------------------ Operations: a ticket's fix

test('a finished home is on "My jobs" while a ticket\'s fix is open, and the job offers only "fixed" or "replaced"', async () => {
  const ROW_AT_FINISHED: JobRow = { requestId: 1, customerId: 5, customer: 'Maya Okafor', address: '123 Example Street, 17011', phone: '717-555-0142', day: '2027-01-26', status: 'Finished', yourRole: 'Installation specialist', yours: true, today: false, team: [DANA_COMES, BIRCH_COMES], toDo: 'Call Maya, and plan the fix', late: false };
  const fromTicket = fix({ ...PLANNED, id: 9, answerId: null, ticketId: 4, why: 'The sensor in the living room is dead.', day: '2027-02-18' });
  const start = job({
    status: 'Finished',
    today: false,
    rooms: [{ id: 7, name: 'Living room', outside: false, suggested: [], installed: [piece()] }],
    actions: ['call', 'plan-fix', 'do-fix'],
    whyNotFinish: null,
    seen: { statusId: 16, changes: 5 },
    testing: onRecord({ rounds: [TUESDAY, THURSDAY], fixes: [fromTicket], signed: SIGNED, money: PAID }),
    toDo: 'Fix on Thursday, February 18, at 5:30 pm',
  });
  backend(DANA, { ...OPERATIONS, 'GET /api/operations/jobs': [ROW_AT_FINISHED], 'GET /api/operations/jobs/1': start });
  const list = open('/portal/operations/jobs');
  const toFix = await screen.findByRole('list', { name: 'Something to fix' });
  expect(toFix).toHaveTextContent('Maya Okafor FinishedCall Maya, and plan the fix Installed on Tuesday, January 26');
  expect(screen.getByText(/or Customer Service handed over a problem from a ticket/)).toBeInTheDocument();
  list.unmount();

  open('/portal/operations/jobs/1');
  const user = userEvent.setup();
  expect(await screen.findByRole('heading', { level: 3, name: 'Something to fix, under warranty' })).toBeInTheDocument();
  expect(screen.getByText(/Customer Service handed this over from a ticket\. Call Maya, plan a time, and go back\. A smart device that stopped working within 12 months is replaced for free\./)).toBeInTheDocument();
  const form = screen.getByRole('form', { name: 'What we did' });
  expect(within(form).getAllByRole('radio').map((radio) => radio.closest('label')?.textContent)).toEqual(['We fixed it', 'A smart device was broken: we brought a new one, for free']);
  await user.type(within(form).getByRole('textbox', { name: /What did you do/ }), 'We brought a new sensor.');
  await user.click(within(form).getByRole('button', { name: 'Save what we did' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Choose what you did: fixed it, or replaced a smart device.');
});

// ------------------------------------------------------------------ the record

test("the customer's record shows her tickets as the journey's table, the messages, the refund, her package and her answer", async () => {
  const solved = ticket({
    status: 'Solved',
    whoHasIt: 'Sam Carter',
    waitingFor: null,
    statuses: [NEW, { ...ANSWERED, lastedSeconds: 42900 }, SOLVED],
    messages: [SHE_WROTE, SAM_WROTE, IT_WORKS],
    refunds: [refund({ paidAt: '2027-02-11T15:00:00Z', paidBy: 'Amara Nwosu, Accounting associate' })],
    lesson: LESSON,
    actions: [],
  });
  const record = {
    customer: { id: 5, firstName: 'Maya', lastName: 'Okafor', phone: '717-555-0101', email: 'maya.okafor@example.com' },
    homes: [],
    requests: [],
    notes: [],
    emails: [],
    timeline: [],
    help: {
      tickets: [solved],
      packages: [{ ...SOLD, name: 'Plus', priceCents: 1200, monthsPaid: 1, paidUntil: '2027-04-01' }],
      answers: [{ requestId: 1, happy: { asked: true, askedAt: '2027-03-01T14:00:00Z', happy: true, words: "Yes. I don't walk around at night anymore.", answeredAt: '2027-03-02T03:00:00Z' } }],
    },
  };
  backend(SAM, { ...SERVICE, 'GET /api/customers/5/record': record });
  const service = open('/portal/service/customers/5');
  await openTab('Help');
  expect(await screen.findByRole('heading', { level: 3, name: 'After the home was finished' })).toBeInTheDocument();
  // A ticket that is solved is one closed line, with its kind, its status and the day it was opened.
  expect(foldOf(/^Ticket 4:/)).not.toHaveAttribute('open');
  expect(foldOf(/^Ticket 4:/).querySelector('summary')).toHaveTextContent('Solved opened on Tue, Feb 9, 8:40 pm');
  await openFold(/^Ticket 4:/);
  const card = screen.getByRole('article', { name: 'Ticket 4' });
  expect(within(card).getAllByRole('row').slice(1).map((row) => row.textContent)).toEqual([
    'NewTue, Feb 9, 8:40 pmNobody yetCustomer Service12 hours 25 minutes',
    'AnsweredWed, Feb 10, 9:05 amSam CarterMaya11 hours 55 minutes',
    'SolvedWed, Feb 10, 9:00 pmSam CarterNobody',
  ]);
  expect(within(card).getByRole('link', { name: 'Open ticket 4' })).toHaveAttribute('href', '/portal/service/tickets/4');
  expect(within(within(card).getByRole('list', { name: 'Messages' })).getAllByRole('listitem')[2]).toHaveTextContent('Maya Okafor · Wed, Feb 10, 9:00 pmIt works. Thank you.');
  expect(within(card).getByRole('list', { name: 'Refunds from this ticket' })).toHaveTextContent('$50 approved by Sam Carter alone, within the $100 for one customer');
  expect(within(card).getByRole('list', { name: 'Refunds from this ticket' })).toHaveTextContent('Amara Nwosu, Accounting associate paid it on Thu, Feb 11, 10:00 am.');
  expect(card).toHaveTextContent('What we do from now on: From now on, Dana asks every customer: "Where do you sit still?"');
  expect(screen.getByRole('list', { name: 'Are you happy with your home?' })).toHaveTextContent('Request 1: Yes "Yes. I don\'t walk around at night anymore." Mon, Mar 1, 10:00 pm');
  await openTab('Money');
  expect(screen.getByRole('list', { name: 'Support packages' })).toHaveTextContent('Plus, $12 a month, since Tue, Mar 2, 10:00 am. Paid until April 1, 2027 Paid 1 month paid.');
  service.unmount();

  // Another department reads the same, and has no ticket page to open.
  backend(DANA, { ...OPERATIONS, 'GET /api/customers/5/record': { ...record, help: { tickets: [solved], packages: [], answers: [{ requestId: 1, happy: { asked: true, askedAt: '2027-03-01T14:00:00Z', happy: null, words: null, answeredAt: null } }] } } });
  open('/portal/operations/customers/5');
  await openTab('Help');
  await openFold(/^Ticket 4:/);
  const theirs = await screen.findByRole('article', { name: 'Ticket 4' });
  expect(within(theirs).queryByRole('link')).not.toBeInTheDocument();
  expect(screen.getByRole('list', { name: 'Are you happy with your home?' })).toHaveTextContent("We asked on Mon, Mar 1, 9:00 am. Maya hasn't answered yet.");
  await openTab('Money');
  expect(screen.getByText('No package. Maya has the help articles and the warranty.')).toBeInTheDocument();
});

test('"Help articles" come 20 to a page as short lines, and a search starts again at the first page', async () => {
  const many: ArticleToEdit[] = Array.from({ length: 45 }, (_, index) => ({
    ...ARTICLE,
    id: index + 1,
    slug: `article-${index + 1}`,
    title: `Article ${index + 1}`,
    category: index % 2 === 0 ? 'Your sensors' : 'Your app',
    keywords: '',
  }));
  backend(KENJI, { ...SERVICE, 'GET /api/service/articles': many });
  open('/portal/service/help-articles');
  const user = userEvent.setup();
  await screen.findByRole('article', { name: 'Article 1' });
  expect(screen.getByText('45 articles')).toHaveAttribute('role', 'status');
  expect(screen.getAllByRole('article')).toHaveLength(20);
  // The search is above the list, and "Add an article" stays on top too.
  const search = screen.getByRole('searchbox', { name: 'Search' });
  expect(search.compareDocumentPosition(screen.getByRole('article', { name: 'Article 1' })) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  expect(screen.getByRole('button', { name: 'Add an article' })).toBeInTheDocument();

  const pages = screen.getByRole('navigation', { name: 'Pages of the help articles' });
  await user.click(within(pages).getByRole('button', { name: 'Next' }));
  expect(within(pages).getByRole('status')).toHaveTextContent('Showing 21 to 40 of 45');
  expect(screen.getByRole('article', { name: 'Article 21' })).toBeInTheDocument();
  expect(screen.queryByRole('article', { name: 'Article 1' })).not.toBeInTheDocument();
  // Every line still has its two buttons.
  expect(screen.getByRole('button', { name: 'Change "Article 21"' })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Take out "Article 21"' })).toBeInTheDocument();

  // 23 articles are about sensors: two pages, and the first one shows.
  await user.type(search, 'sensors');
  expect(screen.getByText('23 of 45 articles')).toBeInTheDocument();
  expect(within(screen.getByRole('navigation', { name: 'Pages of the help articles' })).getByRole('status')).toHaveTextContent('Showing 1 to 20 of 23');
  expect(screen.getAllByRole('article')[0]).toHaveAccessibleName('Article 1');

  await user.clear(search);
  await user.type(search, 'zzz');
  expect(screen.getByText('No article fits "zzz".')).toBeInTheDocument();
  expect(screen.queryByRole('navigation', { name: 'Pages of the help articles' })).not.toBeInTheDocument();
});

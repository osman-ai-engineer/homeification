import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { AMARA, answer, backend, foldOf, GRACE, open, openFold, openTab, pretendBrowser, PRIYA } from '../../shared/test-backend';

// Step 3 of the journey on the Sales pages: the lists, and Sales and Marketing's part of a record.

const PORTALS = {
  'GET /api/portals/sales': { key: 'sales', name: 'Sales and Marketing', ledBy: 'A chief', teams: [] },
  'GET /api/portals/finance': { key: 'finance', name: 'Finance', ledBy: 'A chief', teams: [] },
};

const GUIDE = {
  columns: [
    { behaviour: 'Always on', rule: 'We never cut the power', machines: [{ id: 1, name: 'Fridge and freezer' }] },
    { behaviour: 'Switches itself off', rule: 'The machine does it, so we leave the power on', machines: [{ id: 4, name: 'Washer' }] },
    { behaviour: 'Can go off by itself', rule: 'We set it up with the customer', machines: [{ id: 7, name: 'Iron' }] },
  ],
};

const ROW = {
  requestId: 1,
  customerId: 5,
  customer: 'Maya Okafor',
  status: 'New',
  picked: 'I want to automate my home',
  zipCode: '17011',
  phone: '717-555-0101',
  email: 'maya.okafor@example.com',
  arrived: '2027-01-13T00:42:00Z',
  waitingFor: 'Sales and Marketing',
  waitingSince: '2027-01-13T00:42:00Z',
  whoHasIt: 'Nobody yet',
  toDo: 'First call',
  late: false,
};

const NEW = { id: 1, status: 'New', since: '2027-01-13T00:42:00Z', whoHasIt: 'Nobody yet', waitingFor: 'Sales and Marketing', reason: null, lastedSeconds: 52380 };

function record(request: Record<string, unknown> = {}, more: Record<string, unknown> = {}) {
  return {
    customer: { id: 5, firstName: 'Maya', lastName: 'Okafor', phone: '717-555-0101', email: 'maya.okafor@example.com' },
    homes: [{ id: 1, address: null, zipCode: '17011', ownsOrRents: null, kind: null }],
    requests: [
      {
        id: 1,
        homeId: 1,
        picked: 'I want to automate my home',
        arrived: '2027-01-13T00:42:00Z',
        heardFrom: null,
        status: 'New',
        whoHasIt: 'Nobody yet',
        waitingFor: 'Sales and Marketing',
        statuses: [NEW],
        callAt: null,
        callWords: null,
        toDo: 'First call',
        late: false,
        answered: null,
        calls: [],
        requirements: null,
        actions: [],
        seen: { statusId: 1, calls: 0 },
        ...request,
      },
    ],
    notes: [],
    emails: [],
    timeline: [],
    ...more,
  };
}

const MINE = { whoHasIt: 'Priya Raman, Sales specialist', actions: ['no-answer', 'agree-time', 'requirements', 'close'] };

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
  wants: [{ what: 'Switch things on and off from her phone', howToTry: 'Turn each plug and light on and off in the app' }],
  confirmedBy: 'Priya Raman',
  confirmedAt: '2027-01-14T17:30:00Z',
};

function part() {
  return screen.getByRole('group', { name: "Sales and Marketing's part of request 1" });
}

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

// ------------------------------------------------------------------ the lists

test('the list says who has each row and what is due today, and marks what is late', async () => {
  backend(PRIYA, {
    ...PORTALS,
    'GET /api/sales/requests': [
      { ...ROW, toDo: 'First call. It is late: the sales manager is told', late: true },
      { ...ROW, requestId: 2, customerId: 6, customer: 'Jordan Lee', status: 'Call agreed', whoHasIt: 'Priya Raman, Sales specialist', waitingFor: 'Thursday, lunchtime', toDo: 'Call: Thu, Jan 14, 12:30 pm' },
    ],
    'GET /api/sales/requests/with-the-customer': [
      { ...ROW, requestId: 3, customerId: 7, customer: 'Sam Rivera', status: 'Called, no answer', whoHasIt: 'Priya Raman, Sales specialist', waitingFor: 'Sam', toDo: 'Wait for an answer to our email' },
    ],
  });
  open('/portal/sales');

  const today = await screen.findByRole('table', { name: 'Customers waiting for Sales and Marketing' });
  const maya = within(today).getByRole('row', { name: /Maya Okafor/ });
  expect(maya).toHaveTextContent('Nobody yet');
  expect(maya).toHaveTextContent('First call. It is late: the sales manager is told');
  expect(within(maya).getByText('Late')).toBeInTheDocument();
  const jordan = within(today).getByRole('row', { name: /Jordan Lee/ });
  expect(jordan).toHaveTextContent('Priya Raman, Sales specialist');
  expect(jordan).toHaveTextContent('Thursday, lunchtime');
  expect(jordan).toHaveTextContent('Call: Thu, Jan 14, 12:30 pm');
  expect(within(jordan).queryByText('Late')).not.toBeInTheDocument();

  expect(screen.getByRole('heading', { level: 2, name: 'Waiting for the customer' })).toBeInTheDocument();
  const theirs = await screen.findByRole('table', { name: 'Requests waiting for the customer' });
  expect(within(theirs).getByRole('row', { name: /Sam Rivera/ })).toHaveTextContent('Wait for an answer to our email');
  expect(within(theirs).getByRole('link', { name: 'Sam Rivera' })).toHaveAttribute('href', '/portal/sales/customers/7');
});

test('the second list says when no request waits for a customer', async () => {
  backend(PRIYA, { ...PORTALS, 'GET /api/sales/requests': [ROW] });
  open('/portal/sales');
  expect(await screen.findByText('No request is waiting for a customer right now.')).toBeInTheDocument();
});

test('the sales manager sees the requests that have waited too long', async () => {
  backend(GRACE, {
    ...PORTALS,
    'GET /api/sales/requests': [],
    'GET /api/sales/requests/late': [{ ...ROW, toDo: 'First call. It is late: the sales manager is told', late: true }],
  });
  const user = userEvent.setup();
  open('/portal/sales');
  const menu = await screen.findByRole('navigation', { name: 'Sales and Marketing: pages' });
  expect(within(menu).getAllByRole('link').map((a) => a.textContent)).toEqual([
    'Quotes to check',
    'Customers waiting',
    'Waiting too long',
    'Outlet guide',
    'Price guide',
  ]);
  await user.click(within(menu).getByRole('link', { name: 'Waiting too long' }));

  expect(await screen.findByRole('heading', { level: 2, name: 'Waiting too long' })).toBeInTheDocument();
  const late = await screen.findByRole('table', { name: 'Requests that have waited too long' });
  expect(within(late).getByRole('row', { name: /Maya Okafor/ })).toHaveTextContent('It is late: the sales manager is told');
});

test('the page for the sales manager says when nothing is late, and a sales specialist has no such page', async () => {
  backend(GRACE, { ...PORTALS, 'GET /api/sales/requests/late': [] });
  const managers = open('/portal/sales/waiting-too-long');
  expect(await screen.findByText('Nothing has waited too long.')).toBeInTheDocument();
  managers.unmount();

  backend(PRIYA, { ...PORTALS });
  open('/portal/sales/waiting-too-long');
  expect(await screen.findByRole('heading', { name: "This page doesn't exist" })).toBeInTheDocument();
});

// ------------------------------------------------------------------ taking a request

test('a sales specialist takes a request, and the page sends what it showed', async () => {
  let sent: unknown;
  backend(PRIYA, {
    ...PORTALS,
    'GET /api/customers/5/record': record({ actions: ['take'] }),
    'POST /api/sales/requests/1/take': (body: unknown) => {
      sent = body;
      return record(MINE);
    },
  });
  const user = userEvent.setup();
  open('/portal/sales/customers/5');
  expect(await screen.findByText(/Nobody has this customer yet/)).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Called, no answer' })).not.toBeInTheDocument();

  await user.click(screen.getByRole('button', { name: 'Take this customer' }));
  expect(await within(part()).findByRole('status')).toHaveTextContent("You have Maya's request now.");
  expect(sent).toEqual({ seen: { statusId: 1, calls: 0 } });
  // The answer we hope for comes first, and is the only highlighted button.
  const buttons = within(part()).getAllByRole('button');
  expect(buttons.map((button) => button.textContent)).toEqual([
    'Maya answered: write down what they want',
    'Called, no answer',
    'Agree a time for the call',
    'Close this request',
  ]);
  expect(buttons.map((button) => button.className)).toEqual(['button', 'button button-light', 'button button-light', 'button button-light']);
  expect(screen.queryByRole('button', { name: 'Email the private link' })).not.toBeInTheDocument();
});

test('when a colleague has the customer, the page offers only to take over', async () => {
  let taken = 0;
  backend(GRACE, {
    ...PORTALS,
    'GET /api/customers/5/record': record({ whoHasIt: 'Priya Raman, Sales specialist', actions: ['take-over'], callAt: '2027-01-14T17:30:00Z', callWords: 'Thursday, lunchtime', status: 'Call agreed' }),
    'POST /api/sales/requests/1/take-over': () => {
      taken++;
      return record({ ...MINE, whoHasIt: 'Grace Liu, Sales manager' });
    },
  });
  const user = userEvent.setup();
  open('/portal/sales/customers/5');
  expect(await screen.findByText(/has this customer\. Take over only when they can't do it/)).toBeInTheDocument();
  // The agreed time is on the record for whoever makes the call.
  expect(screen.getByText('Agreed time for the call').nextElementSibling).toHaveTextContent('Thu, Jan 14, 12:30 pm ("Thursday, lunchtime")');
  expect(screen.queryByRole('button', { name: 'Called, no answer' })).not.toBeInTheDocument();

  await user.click(screen.getByRole('button', { name: 'Take over' }));
  expect(await screen.findByRole('button', { name: 'Called, no answer' })).toBeInTheDocument();
  expect(screen.getAllByText('Grace Liu, Sales manager').length).toBeGreaterThan(0);
  expect(taken).toBe(1);
});

test('another department reads the record, and gets nothing to press', async () => {
  backend(AMARA, {
    ...PORTALS,
    'GET /api/customers/5/record': record({
      status: 'Waiting for photos',
      waitingFor: 'Maya',
      whoHasIt: 'Priya Raman, Sales specialist',
      toDo: 'Wait for the list and photos',
      requirements: REQUIREMENTS,
      calls: [
        { id: 1, requestId: 1, at: '2027-01-13T15:15:00Z', by: 'Priya Raman', answered: false, about: 'First call' },
        { id: 2, requestId: 1, at: '2027-01-14T17:30:00Z', by: 'Priya Raman', answered: true, about: 'The agreed call: the requirements' },
      ],
    }, {
      emails: [{ id: 2, requestId: 1, kind: 'check-guide', address: 'maya.okafor@example.com', subject: 'Check your home yourself', body: 'Here is your private link.', link: null, sentAt: '2027-01-14T17:45:00Z' }],
      timeline: [{ at: '2027-01-13T00:42:00Z', what: 'Status: New. Waiting for Sales and Marketing', who: 'Nobody yet', lastedSeconds: 52380 }],
    }),
  });
  open('/portal/finance/customers/5');
  expect(await screen.findByRole('heading', { level: 2, name: 'Maya Okafor' })).toBeInTheDocument();
  expect(screen.queryByRole('group', { name: /Sales and Marketing's part/ })).not.toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /Close|Called|Take/ })).not.toBeInTheDocument();

  // The same words for everyone: the calls, the requirements, the emails, and how long each status lasted.
  await openTab('History');
  expect(foldOf('Calls')).toHaveTextContent('2 · the last on Thu, Jan 14, 12:30 pm');
  const calls = await openFold('Calls');
  expect(within(calls).getAllByRole('row').map((tr) => tr.textContent)).toEqual([
    'WhenWho calledAnsweredAbout',
    'Wed, Jan 13, 10:15 amPriya RamanNo answerFirst call',
    'Thu, Jan 14, 12:30 pmPriya RamanYesThe agreed call: the requirements',
  ]);
  const timeline = screen.getByRole('heading', { name: 'In the order it happened' }).parentElement!;
  expect(within(timeline).getByRole('listitem')).toHaveTextContent('14 hours 33 minutes');
  // The request is at its requirements, so they are open under "Request".
  await openTab('Request');
  expect(foldOf("Maya's requirements")).toHaveAttribute('open');
  expect(screen.getByText(/Maya said yes to this on Thu, Jan 14, 12:30 pm\. Priya Raman wrote it\s+down\./)).toBeInTheDocument();
  expect(screen.getByText('Switch everything on and off from a phone app, with smart plugs in the outlets she has')).toBeInTheDocument();
  expect(screen.getByText('Bedroom 1, Kitchen')).toBeInTheDocument();
  expect(screen.getByText('Switch things on and off from her phone. To try it: Turn each plug and light on and off in the app')).toBeInTheDocument();
  expect(screen.getByText('Billboard')).toBeInTheDocument();
  await openTab('Emails');
  expect(screen.getByRole('heading', { name: 'Check your home yourself' })).toBeInTheDocument();
  expect(screen.queryByRole('link', { name: /password|your page/ })).not.toBeInTheDocument();
});

// ------------------------------------------------------------------ the calls

test('"Called, no answer" saves the call and says which email went out', async () => {
  let sent: unknown;
  backend(PRIYA, {
    ...PORTALS,
    'GET /api/customers/5/record': record(MINE),
    'POST /api/sales/requests/1/no-answer': (body: unknown) => {
      sent = body;
      return record({ ...MINE, status: 'Called, no answer', waitingFor: 'Maya', toDo: 'Wait for an answer to our email', seen: { statusId: 2, calls: 1 } });
    },
  });
  const user = userEvent.setup();
  open('/portal/sales/customers/5');
  await user.click(await screen.findByRole('button', { name: 'Called, no answer' }));
  expect(await within(part()).findByRole('status')).toHaveTextContent(
    'Saved the call. We emailed Maya: "We tried to call you. When is a good time?"',
  );
  expect(sent).toEqual({ seen: { statusId: 1, calls: 0 } });
  expect(screen.getByText('What happens next').nextElementSibling).toHaveTextContent('Wait for an answer to our email');
});

test('a double click on a button sends one request', async () => {
  let calls = 0;
  let finish: (value: Response) => void = () => {};
  backend(PRIYA, {
    ...PORTALS,
    'GET /api/customers/5/record': record(MINE),
    'POST /api/sales/requests/1/no-answer': () => {
      calls++;
      return new Promise<Response>((resolve) => (finish = resolve));
    },
  });
  const user = userEvent.setup();
  open('/portal/sales/customers/5');
  const button = await screen.findByRole('button', { name: 'Called, no answer' });
  await user.dblClick(button);
  await waitFor(() => expect(button).toBeDisabled());
  expect(calls).toBe(1);
  finish(answer(200, record(MINE)));
});

test('when the request changed under them, the page says so and looks again', async () => {
  let loads = 0;
  backend(PRIYA, {
    ...PORTALS,
    'GET /api/customers/5/record': () => {
      loads++;
      return loads === 1 ? record(MINE) : record({ whoHasIt: 'Marcus Bell, Sales specialist', actions: ['take-over'] });
    },
    'POST /api/sales/requests/1/no-answer': answer(400, { message: 'This request changed while you were looking at it. Look at it again, then decide.' }),
  });
  const user = userEvent.setup();
  open('/portal/sales/customers/5');
  await user.click(await screen.findByRole('button', { name: 'Called, no answer' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('This request changed while you were looking at it.');
  await user.click(screen.getByRole('button', { name: 'Look at it again' }));
  expect(await screen.findByRole('button', { name: 'Take over' })).toBeInTheDocument();
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
});

test("a time is agreed in the customer's words and on the office clock", async () => {
  let sent: unknown;
  backend(PRIYA, {
    ...PORTALS,
    'GET /api/customers/5/record': record({ ...MINE, status: 'Called, no answer', answered: 'Tomorrow, at lunchtime', seen: { statusId: 2, calls: 1 } }),
    'POST /api/sales/requests/1/call-time': (body: unknown) => {
      sent = body;
      return record({ ...MINE, status: 'Call agreed', waitingFor: 'Thursday, lunchtime', callAt: '2027-01-14T17:30:00Z', callWords: 'Thursday, lunchtime', seen: { statusId: 3, calls: 1 } });
    },
  });
  const user = userEvent.setup();
  open('/portal/sales/customers/5');
  expect(await screen.findByText('Maya answered our email')).toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: 'Agree a time for the call' }));

  const form = screen.getByRole('form', { name: 'Agree a time for the call' });
  expect(form).toHaveTextContent('Maya wrote: "Tomorrow, at lunchtime"');
  await user.type(within(form).getByLabelText(/The time, in Maya's words/), 'Thursday, lunchtime');
  await user.type(within(form).getByLabelText(/Day and time/), '2027-01-14T12:30');
  await user.click(within(form).getByRole('button', { name: 'Save the agreed time' }));

  expect(await within(part()).findByRole('status')).toHaveTextContent('Saved. Maya waits for our call: Thursday, lunchtime.');
  expect(sent).toEqual({ seen: { statusId: 2, calls: 1 }, words: 'Thursday, lunchtime', at: '2027-01-14T12:30' });
  expect(screen.queryByRole('form', { name: 'Agree a time for the call' })).not.toBeInTheDocument();
  expect(screen.getByText('Agreed time for the call').nextElementSibling).toHaveTextContent('Thu, Jan 14, 12:30 pm');
});

test('a time that is refused keeps the form open with what was typed', async () => {
  backend(PRIYA, {
    ...PORTALS,
    'GET /api/customers/5/record': record(MINE),
    'POST /api/sales/requests/1/call-time': answer(400, { message: 'Choose a day and a time for the call.' }),
  });
  const user = userEvent.setup();
  open('/portal/sales/customers/5');
  await user.click(await screen.findByRole('button', { name: 'Agree a time for the call' }));
  await user.type(screen.getByLabelText(/The time, in Maya's words/), 'Friday morning');
  await user.click(screen.getByRole('button', { name: 'Save the agreed time' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Choose a day and a time for the call.');
  expect(screen.getByLabelText(/The time, in Maya's words/)).toHaveValue('Friday morning');

  await user.click(screen.getByRole('button', { name: 'Not now' }));
  expect(screen.queryByRole('form', { name: 'Agree a time for the call' })).not.toBeInTheDocument();
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
});

// ------------------------------------------------------------------ the requirements

async function openTheRequirements(user: ReturnType<typeof userEvent.setup>) {
  open('/portal/sales/customers/5');
  await user.click(await screen.findByRole('button', { name: 'Maya answered: write down what they want' }));
  return screen.getByRole('form', { name: "Maya's requirements" });
}

test("the call page asks the journey's questions, with the outlet guide and the wiring rule beside them", async () => {
  backend(PRIYA, { ...PORTALS, 'GET /api/customers/5/record': record(MINE), 'GET /api/product/outlet-guide': GUIDE });
  const user = userEvent.setup();
  const form = await openTheRequirements(user);

  for (const question of [
    'Do you own or rent your home?',
    'What is your street address?',
    'What do you want?',
    'What else?',
    'Which plugs go off by themselves?',
    'What kind of home is it?',
    'Which rooms are inside?',
    'What is outside?',
    'How many outlets and lights?',
    'Who does the first check?',
    'How did you hear about us?',
  ]) {
    expect(within(form).getByText(question)).toBeInTheDocument();
  }
  expect(form).toHaveTextContent("We never explain wiring, because it's dangerous.");
  expect(within(form).getByRole('note')).toHaveTextContent('This is a demo');

  const guide = await screen.findByRole('complementary', { name: 'The outlet guide' });
  expect(await within(guide).findByText('Fridge and freezer')).toBeInTheDocument();
  expect(within(guide).getByText('We never cut the power')).toBeInTheDocument();
  expect(within(guide).getByText('The machine does it, so we leave the power on')).toBeInTheDocument();
});

test('an empty form is not read back: it says what is missing', async () => {
  backend(PRIYA, { ...PORTALS, 'GET /api/customers/5/record': record(MINE), 'GET /api/product/outlet-guide': GUIDE });
  const user = userEvent.setup();
  const form = await openTheRequirements(user);
  await user.click(within(form).getByRole('button', { name: 'Read it back to Maya' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Do they own or rent their home?');

  await user.click(within(form).getByRole('radio', { name: 'Rents' }));
  expect(form).toHaveTextContent('We do the work for renters too. Ask for a valid document, like the lease.');
  await user.click(within(form).getByRole('button', { name: 'Read it back to Maya' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('What do they want? Write it in their own words.');
});

test('the requirements are read back, and saved only when the customer said yes', async () => {
  const sent: Record<string, unknown>[] = [];
  backend(PRIYA, {
    ...PORTALS,
    'GET /api/customers/5/record': record(MINE),
    'GET /api/product/outlet-guide': GUIDE,
    'POST /api/sales/requests/1/requirements': (body: unknown) => {
      const said = body as Record<string, unknown>;
      sent.push(said);
      return said.saidYes
        ? record({ whoHasIt: MINE.whoHasIt, status: 'Requirements confirmed', toDo: 'Email the private link', requirements: REQUIREMENTS, actions: ['send-link', 'close'], seen: { statusId: 4, calls: 2 } })
        : answer(400, { message: 'Read everything back first. We save it only when the customer says yes.' });
    },
  });
  const user = userEvent.setup();
  const form = await openTheRequirements(user);
  await user.click(within(form).getByRole('button', { name: 'Load sample data' }));
  expect(within(form).getByRole('radio', { name: 'Owns' })).toBeChecked();
  expect(within(form).getByLabelText(/What is your street address/)).toHaveValue('123 Example Street, 17011');
  expect(within(form).getByLabelText('Thing 4')).toHaveValue('The fridge and the Wi-Fi router never go off');

  // One more thing is added and taken out again.
  await user.click(within(form).getByRole('button', { name: 'Add another thing' }));
  expect(within(form).getByLabelText('Thing 5')).toHaveValue('');
  await user.click(within(form).getByRole('button', { name: 'Take out thing 5' }));
  expect(within(form).queryByLabelText('Thing 5')).not.toBeInTheDocument();

  await user.click(within(form).getByRole('button', { name: 'Read it back to Maya' }));
  const heading = await screen.findByRole('heading', { name: 'Read it back to Maya' });
  expect(heading).toHaveFocus();
  const readBack = heading.parentElement!;
  expect(readBack).toHaveTextContent('123 Example Street, 17011');
  expect(readBack).toHaveTextContent('Never: The fridge and the Wi-Fi router');
  expect(readBack).toHaveTextContent('Bedroom 1, Bedroom 2, Bedroom 3, Bedroom 4, Bathroom 1, Bathroom 2, Living room, Kitchen, Pantry, Finished basement, Storage room, Attached garage');
  expect(readBack).toHaveTextContent('Maya, with our guide');
  expect(within(readBack).getByText('Did we get it right?')).toBeInTheDocument();

  // Without her yes, nothing is saved.
  await user.click(within(readBack).getByRole('button', { name: 'Confirm the requirements' }));
  expect(await within(readBack).findByRole('alert')).toHaveTextContent('We save it only when the customer says yes.');
  expect(sent[0].saidYes).toBe(false);

  // The answers can still be changed, and nothing typed is lost.
  await user.click(within(readBack).getByRole('button', { name: 'Change the answers' }));
  expect(screen.getByLabelText(/How did you hear about us/)).toHaveValue('Billboard');
  await user.click(screen.getByRole('button', { name: 'Read it back to Maya' }));

  await user.click(await screen.findByRole('checkbox', { name: 'Maya said: "Yes."' }));
  await user.click(screen.getByRole('button', { name: 'Confirm the requirements' }));
  expect(await within(part()).findByRole('status')).toHaveTextContent("Maya's requirements are confirmed. Next: email the private link.");
  expect(sent[1]).toMatchObject({
    seen: { statusId: 1, calls: 0 },
    ownsOrRents: 'Owns',
    address: '123 Example Street, 17011',
    kind: 'A single-family home with four bedrooms and two bathrooms',
    outside: ['Front yard', 'Backyard'],
    firstCheck: 'Customer',
    heardFrom: 'Billboard',
    saidYes: true,
  });
  expect(sent[1].roomsInside).toHaveLength(12);
  expect(sent[1].wants).toHaveLength(4);
  expect(screen.getByRole('button', { name: 'Email the private link' })).toBeInTheDocument();
  await openTab('Request');
  expect(screen.getByRole('heading', { name: "Maya's requirements" })).toBeInTheDocument();
});

test('the private link is emailed, and the request then waits for the customer', async () => {
  let sent: unknown;
  backend(PRIYA, {
    ...PORTALS,
    'GET /api/customers/5/record': record({ whoHasIt: MINE.whoHasIt, status: 'Requirements confirmed', requirements: REQUIREMENTS, actions: ['send-link', 'close'], seen: { statusId: 4, calls: 2 } }),
    'POST /api/sales/requests/1/link': (body: unknown) => {
      sent = body;
      return record({ whoHasIt: MINE.whoHasIt, status: 'Waiting for photos', waitingFor: 'Maya', toDo: 'Wait for the list and photos', requirements: REQUIREMENTS, actions: ['close'], seen: { statusId: 5, calls: 2 } });
    },
  });
  const user = userEvent.setup();
  open('/portal/sales/customers/5');
  await user.click(await screen.findByRole('button', { name: 'Email the private link' }));
  expect(await within(part()).findByRole('status')).toHaveTextContent('Emailed. The request now waits for Maya.');
  expect(sent).toEqual({ seen: { statusId: 4, calls: 2 } });
  expect(screen.queryByRole('button', { name: 'Email the private link' })).not.toBeInTheDocument();
  expect(screen.getByText('Waiting for photos')).toBeInTheDocument();
});

// ------------------------------------------------------------------ closing

test('closing a request sends the reason and what the customer said', async () => {
  const sent: unknown[] = [];
  backend(PRIYA, {
    ...PORTALS,
    'GET /api/customers/5/record': record(MINE),
    'POST /api/sales/requests/1/close': (body: unknown) => {
      sent.push(body);
      const said = body as { reason: string; said: string };
      if (!said.reason) return answer(400, { message: 'Closed always comes with a reason.' });
      return record({ status: 'Closed', toDo: null, waitingFor: null, actions: [], statuses: [NEW, { id: 2, status: 'Closed', since: '2027-01-13T15:15:00Z', whoHasIt: 'Priya Raman, Sales specialist', waitingFor: null, reason: 'changed their mind', lastedSeconds: null }] });
    },
  });
  const user = userEvent.setup();
  open('/portal/sales/customers/5');
  await user.click(await screen.findByRole('button', { name: 'Close this request' }));
  const form = screen.getByRole('form', { name: 'Close this request' });
  expect(form).toHaveTextContent('"Closed" always comes with a reason, so later we can count why people leave.');

  await user.click(within(form).getByRole('button', { name: 'Close the request' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Closed always comes with a reason.');

  await user.selectOptions(within(form).getByLabelText('The reason'), 'changed their mind');
  expect(form).toHaveTextContent('We always save it when someone changes their mind.');
  await user.type(within(form).getByLabelText(/What did Maya say/), 'We are moving next year');
  await user.click(within(form).getByRole('button', { name: 'Close the request' }));

  // A closed request keeps its statuses under "History", as one line that opens.
  await waitFor(() => expect(screen.queryByRole('form', { name: 'Close this request' })).not.toBeInTheDocument());
  await openTab('History');
  await openFold('Every status');
  expect(await screen.findByRole('row', { name: /Closed: changed their mind/ })).toBeInTheDocument();
  expect(sent[1]).toEqual({ seen: { statusId: 1, calls: 0 }, reason: 'changed their mind', said: 'We are moving next year' });
  // A closed request has nothing left to press.
  expect(screen.queryByRole('group', { name: /Sales and Marketing's part/ })).not.toBeInTheDocument();
});

test('another reason is typed in a few words, and the request can be kept open', async () => {
  let sent: unknown;
  backend(PRIYA, {
    ...PORTALS,
    'GET /api/customers/5/record': record(MINE),
    'POST /api/sales/requests/1/close': (body: unknown) => {
      sent = body;
      return record({ status: 'Closed', actions: [] });
    },
  });
  const user = userEvent.setup();
  open('/portal/sales/customers/5');
  await user.click(await screen.findByRole('button', { name: 'Close this request' }));
  await user.click(screen.getByRole('button', { name: 'Keep it open' }));
  expect(screen.queryByRole('form', { name: 'Close this request' })).not.toBeInTheDocument();

  await user.click(screen.getByRole('button', { name: 'Close this request' }));
  await user.selectOptions(screen.getByLabelText('The reason'), 'another reason');
  await user.type(screen.getByLabelText('The reason, in a few words'), 'moved away');
  await user.click(screen.getByRole('button', { name: 'Close the request' }));
  await waitFor(() => expect(sent).toEqual({ seen: { statusId: 1, calls: 0 }, reason: 'moved away', said: '' }));
});

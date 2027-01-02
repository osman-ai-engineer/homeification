import { cleanup, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { Quote } from '../../shared/api';
import { MAYAS_CHECK, MAYAS_LINES, MAYAS_SUGGESTED, photo, PIECES } from '../../shared/step-four-fixtures';
import { answer, backend, foldOf, GRACE, open, openTab, pretendBrowser, PRIYA, SAM } from '../../shared/test-backend';

// Step 4 of the journey on the customer's record: the list and photos, Sales and Marketing's
// part with the quote, and the sales manager's check above $5,000.

const PORTALS = {
  'GET /api/portals/sales': { key: 'sales', name: 'Sales and Marketing', ledBy: 'A chief', teams: [] },
  'GET /api/portals/service': { key: 'service', name: 'Customer Service', ledBy: 'A chief', teams: [] },
};

const RECEIVED = { id: 9, status: 'Photos received', since: '2027-01-15T15:00:00Z', whoHasIt: 'Priya Raman, Sales specialist', waitingFor: 'Sales and Marketing', reason: null, lastedSeconds: 3600 };

const DRAFT = { pieces: PIECES, suggested: MAYAS_SUGGESTED, electrician: '', visitCreditCents: 0, checkAboveCents: 500000 };

function record(request: Record<string, unknown> = {}) {
  return {
    customer: { id: 5, firstName: 'Maya', lastName: 'Okafor', phone: '717-555-0101', email: 'maya.okafor@example.com' },
    homes: [{ id: 1, address: '12 Orchard Road', zipCode: '17011', ownsOrRents: 'Owns', kind: 'House' }],
    requests: [
      {
        id: 1,
        homeId: 1,
        picked: 'I want to automate my home',
        arrived: '2027-01-13T00:42:00Z',
        heardFrom: null,
        status: 'Photos received',
        whoHasIt: 'Priya Raman, Sales specialist',
        waitingFor: 'Sales and Marketing',
        statuses: [RECEIVED],
        callAt: null,
        callWords: null,
        toDo: 'Go through the list and photos, then send the quote',
        late: false,
        answered: null,
        calls: [],
        requirements: null,
        actions: [],
        seen: { statusId: 9, calls: 2 },
        homeCheck: MAYAS_CHECK,
        visit: null,
        quotes: [],
        quoteDraft: null,
        priceQuestions: [],
        customerQuestion: null,
        ...request,
      },
    ],
    notes: [],
    emails: [],
    timeline: [],
  };
}

function quote(more: Partial<Quote> = {}): Quote {
  return {
    id: 1,
    state: 'Sent',
    current: true,
    lines: MAYAS_LINES,
    totalCents: 300000,
    visitCreditCents: 0,
    electrician: null,
    writtenBy: 'Priya Raman, Sales specialist',
    writtenAt: '2027-01-18T15:00:00Z',
    checkedBy: null,
    checkedAt: null,
    sentAt: '2027-01-18T15:00:00Z',
    validUntil: '2027-02-17',
    sentBackWhy: null,
    youMayCheck: false,
    ...more,
  };
}

const BIG = quote({
  id: 4,
  state: 'Waiting for the check',
  current: false,
  totalCents: 620000,
  lines: MAYAS_LINES.map((line) => (line.piece === 'Smart bulbs' ? { ...line, howMany: 200, totalCents: 400000 } : line)),
  sentAt: null,
  validUntil: null,
});

const part = () => screen.getByRole('group', { name: "Sales and Marketing's part of request 1" });

function priya(request: Record<string, unknown>, routes: Record<string, unknown> = {}) {
  const pretend = backend(PRIYA, { ...PORTALS, 'GET /api/customers/5/record': record(request), ...routes });
  open('/portal/sales/customers/5');
  return pretend;
}

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

// ------------------------------------------------------------------ what everyone reads

test("everyone who reads the record sees Maya's list, with its totals, and her photos", async () => {
  backend(SAM, { ...PORTALS, 'GET /api/customers/5/record': record({ homeCheck: { ...MAYAS_CHECK, listCheckedBy: 'Priya Raman, Sales specialist', listCheckedAt: '2027-01-15T17:30:00Z' } }) });
  const user = userEvent.setup();
  open('/portal/service/customers/5');
  // The list and the photos are under "Request", open while the request is at this step.
  await openTab('Request');
  expect(await screen.findByRole('heading', { name: "Maya's list" })).toBeInTheDocument();
  expect(foldOf("Maya's list")).toHaveAttribute('open');
  expect(foldOf("Maya's photos")).toHaveAttribute('open');
  expect(screen.getByText('50 outlets: 45 inside and 5 outside. 40 lights. 22 things to control.')).toBeInTheDocument();
  expect(screen.getByText(/Priya Raman, Sales specialist went through the list and photos/)).toHaveTextContent('they are complete');
  const list = screen.getByRole('table', { name: "Maya's list" });
  expect(within(list).getAllByRole('row')).toHaveLength(15);
  expect(within(list).getByRole('row', { name: /Kitchen/ })).toHaveTextContent('Kitchen65Fridge, coffee machine, radioCoffee machine, radioNone');
  expect(within(list).getByRole('row', { name: /Backyard/ })).toHaveTextContent('Backyard (outside)31');
  expect(within(list).getByRole('row', { name: /Pantry/ })).toHaveTextContent('Pantry11NothingNothingNone');

  // A photo opens larger, and closes with Escape or its button.
  const photos = screen.getByRole('list', { name: "Maya's photos" });
  expect(within(photos).getAllByRole('listitem')).toHaveLength(2);
  const small = within(photos).getByRole('button', { name: 'Enlarge: Outlet, Kitchen: kitchen-outlet.png' });
  await user.click(small);
  const dialog = screen.getByRole('dialog', { name: 'Outlet, Kitchen: kitchen-outlet.png' });
  expect(within(dialog).getByRole('img', { name: 'Outlet, Kitchen: kitchen-outlet.png' })).toHaveAttribute('src', '/api/photos/1');
  expect(within(dialog).getByRole('button', { name: 'Close' })).toHaveFocus();
  await user.keyboard('{Escape}');
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  expect(small).toHaveFocus();
  await user.click(within(photos).getByRole('button', { name: 'Enlarge: Light socket, Living room: living-room-light.png' }));
  await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Close' }));
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

  // Customer Service reads, and has no part to do here.
  expect(screen.queryByRole('group', { name: /Sales and Marketing's part/ })).not.toBeInTheDocument();
});

test('the record says when nothing is counted and no photo has arrived, and shows the visit and a document', async () => {
  const empty = { ...MAYAS_CHECK, rooms: MAYAS_CHECK.rooms.map((room) => ({ ...room, outlets: null, lights: null })), photos: [] };
  backend(SAM, {
    ...PORTALS,
    'GET /api/customers/5/record': record({
      status: 'Visit booked',
      homeCheck: empty,
      visit: { id: 1, day: '2027-01-19', part: 'Morning', state: 'Booked', whoGoes: null, bookedAt: '2027-01-15T15:05:00Z', doneAt: null },
    }),
  });
  const first = open('/portal/service/customers/5');
  await openTab('Request');
  expect(await screen.findByText('Nobody has counted the outlets and lights yet.')).toBeInTheDocument();
  expect(screen.getByText('No photo has arrived yet.')).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'The visit' })).toBeInTheDocument();
  expect(screen.getByText('Day').nextElementSibling).toHaveTextContent('Tuesday, January 19, morning');
  expect(screen.getByText('Who goes').nextElementSibling).toHaveTextContent('Operations has not chosen yet');
  first.unmount();

  const rooms = MAYAS_CHECK.rooms.map((room) => (room.name === 'Attached garage' ? { ...room, forElectrician: 2, forElectricianWhy: 'only two holes' } : room));
  backend(SAM, {
    ...PORTALS,
    'GET /api/customers/5/record': record({
      homeCheck: {
        ...MAYAS_CHECK,
        rents: true,
        rooms,
        photos: [
          photo({ unsafe: true }),
          photo({ id: 3, kind: 'Document', roomId: null, room: null, fileName: 'lease.pdf', contentType: 'application/pdf', address: '/api/photos/3' }),
        ],
      },
    }),
  });
  open('/portal/service/customers/5');
  await openTab('Request');
  expect(await screen.findByRole('link', { name: 'Open the document: lease.pdf' })).toHaveAttribute('href', '/api/photos/3');
  expect(screen.getByText('Burnt or broken outlet')).toBeInTheDocument();
  expect(screen.getByRole('row', { name: /Attached garage/ })).toHaveTextContent('2 outlets: only two holes');
});

// ------------------------------------------------------------------ going through the list and photos

test("the page shows only the buttons the backend allows, and none of step 4's by default", async () => {
  priya({ actions: ['call', 'list-complete'] });
  expect(await screen.findByRole('button', { name: 'The list and photos are complete' })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Save a phone call' })).toBeInTheDocument();
  for (const name of ['Ask for one thing again', 'Mark outlets for an electrician', 'A photo shows a burnt or broken outlet', 'Ask Product and Services', 'Write the quote', 'Take the quote back', "Answer Maya's question", 'Close this request']) {
    expect(screen.queryByRole('button', { name })).not.toBeInTheDocument();
  }
});

test('a sent quote has a button that is off, and a change brings back "Write a new quote"', async () => {
  priya({ status: 'Quote sent', actions: ['quote-done', 'call', 'close'] });
  expect(await screen.findByRole('button', { name: 'Write the quote' })).toBeDisabled();
  cleanup();
  priya({ status: 'Quote sent', actions: ['quote', 'call', 'close'], quoteDraft: DRAFT });
  expect(await screen.findByRole('button', { name: 'Write a new quote' })).toBeEnabled();
  expect(screen.queryByRole('button', { name: 'Write the quote' })).not.toBeInTheDocument();
});

test('a sales specialist says the list and photos are complete, once', async () => {
  const sent: unknown[] = [];
  let finish: (value: Response) => void = () => {};
  priya({ actions: ['list-complete', 'ask-again'] }, {
    'POST /api/sales/requests/1/list-complete': (body: unknown) => {
      sent.push(body);
      return new Promise<Response>((resolve) => (finish = resolve));
    },
  });
  const user = userEvent.setup();
  const button = await screen.findByRole('button', { name: 'The list and photos are complete' });
  await user.dblClick(button);
  await waitFor(() => expect(button).toBeDisabled());
  expect(sent).toEqual([{ seen: { statusId: 9, calls: 2 } }]);
  finish(answer(200, record({ actions: ['quote'], quoteDraft: DRAFT })));
  expect(await within(part()).findByRole('status')).toHaveTextContent("Saved: Maya's list and photos are complete. Next: the quote.");
  expect(screen.getByRole('button', { name: 'Write the quote' })).toBeInTheDocument();
});

test('a blurry photo: the specialist asks for only that one again', async () => {
  const sent: unknown[] = [];
  priya({ actions: ['ask-again', 'list-complete'] }, {
    'POST /api/sales/requests/1/ask-again': (body: unknown) => {
      sent.push(body);
      return record({ status: 'Waiting for photos', waitingFor: 'Maya Okafor', actions: [] });
    },
  });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Ask for one thing again' }));
  const form = screen.getByRole('form', { name: 'Ask for one thing again' });
  expect(form).toHaveTextContent('Everything else stays saved.');
  await user.selectOptions(within(form).getByLabelText('What do we need again?'), 'Photo: Outlet, Kitchen: kitchen-outlet.png');
  await user.type(within(form).getByLabelText(/What should Maya do/), 'The photo is blurry. Please take it again.');
  await user.click(within(form).getByRole('button', { name: 'Ask Maya for only this again' }));
  expect(await screen.findByText('Waiting for photos')).toBeInTheDocument();
  expect(sent).toEqual([{ seen: { statusId: 9, calls: 2 }, photoId: 1, what: 'The photo is blurry. Please take it again.' }]);
});

test('a room that is wrong or missing is asked for again, and a refusal is shown', async () => {
  const sent: unknown[] = [];
  let refuse = true;
  priya({ actions: ['ask-again'] }, {
    'POST /api/sales/requests/1/ask-again': (body: unknown) => {
      sent.push(body);
      if (refuse) return answer(400, { message: 'Write what the customer should do.' });
      return record({ actions: ['ask-again'] });
    },
  });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Ask for one thing again' }));
  let form = screen.getByRole('form', { name: 'Ask for one thing again' });
  await user.click(within(form).getByRole('button', { name: 'Ask Maya for only this again' }));
  expect(await within(part()).findByRole('alert')).toHaveTextContent('Write what the customer should do.');
  expect(sent[0]).toEqual({ seen: { statusId: 9, calls: 2 }, what: '' });

  refuse = false;
  await user.selectOptions(within(form).getByLabelText('What do we need again?'), 'Room: Pantry');
  await user.type(within(form).getByLabelText(/What should Maya do/), 'Please count the outlets again.');
  await user.click(within(form).getByRole('button', { name: 'Ask Maya for only this again' }));
  await waitFor(() => expect(sent[1]).toEqual({ seen: { statusId: 9, calls: 2 }, roomId: 9, what: 'Please count the outlets again.' }));

  await user.click(await screen.findByRole('button', { name: 'Ask for one thing again' }));
  form = screen.getByRole('form', { name: 'Ask for one thing again' });
  await user.type(within(form).getByLabelText(/What should Maya do/), 'Please add the laundry room.');
  await user.click(within(form).getByRole('button', { name: 'Ask Maya for only this again' }));
  await waitFor(() => expect(sent[2]).toEqual({ seen: { statusId: 9, calls: 2 }, what: 'Please add the laundry room.' }));
});

test('a burnt or broken outlet: the page says what to tell the customer, and saves the call', async () => {
  const sent: unknown[] = [];
  priya({ actions: ['unsafe-outlet'] }, {
    'POST /api/sales/requests/1/unsafe-outlet': (body: unknown) => {
      sent.push(body);
      return record({ actions: ['unsafe-outlet'], homeCheck: { ...MAYAS_CHECK, photos: [photo({ unsafe: true })] } });
    },
  });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'A photo shows a burnt or broken outlet' }));
  const form = screen.getByRole('form', { name: 'A photo shows a burnt or broken outlet' });
  expect(within(form).getByText('Call Maya at once: stop using it, and have a licensed electrician look at it.')).toBeInTheDocument();
  expect(form).toHaveTextContent("We don't work on wiring, and we never explain it.");
  await user.selectOptions(within(form).getByLabelText('Which photo shows it?'), 'Outlet, Kitchen: kitchen-outlet.png');
  await user.type(within(form).getByLabelText(/Which outlet is it/), 'Kitchen, beside the window');
  await user.click(within(form).getByRole('button', { name: 'I called Maya: save the call' }));
  expect(await within(part()).findByRole('status')).toHaveTextContent('Saved the call and the note about the outlet.');
  expect(sent).toEqual([{ seen: { statusId: 9, calls: 2 }, photoId: 1, where: 'Kitchen, beside the window' }]);
  await openTab('Request');
  expect(screen.getByText('Burnt or broken outlet')).toBeVisible();
});

test('outlets with only two holes are marked for an electrician, room by room', async () => {
  let sent: { rooms: { roomId: number; outlets: number; why: string }[] } | undefined;
  priya({ actions: ['electrician'] }, {
    'POST /api/sales/requests/1/electrician': (body: unknown) => {
      sent = body as typeof sent;
      return record({ actions: ['electrician'] });
    },
  });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Mark outlets for an electrician' }));
  const form = screen.getByRole('form', { name: 'Outlets for an electrician first' });
  expect(form).toHaveTextContent('Our plugs need three holes.');
  await user.type(within(form).getByLabelText('Attached garage: outlets for an electrician'), '2');
  await user.type(within(form).getByLabelText('Kitchen: outlets for an electrician'), '1');
  await user.selectOptions(within(form).getByLabelText('Kitchen: why'), 'another reason');
  await user.type(within(form).getByLabelText('Kitchen: the reason, in a few words'), 'loose in the wall');
  await user.click(within(form).getByRole('button', { name: 'Save the outlets for an electrician' }));
  expect(await within(part()).findByRole('status')).toHaveTextContent('Saved the outlets for an electrician.');
  expect(sent!.rooms).toHaveLength(14);
  expect(sent!.rooms.filter((room) => room.outlets > 0)).toEqual([
    { roomId: 8, outlets: 1, why: 'loose in the wall' },
    { roomId: 12, outlets: 2, why: 'only two holes' },
  ]);
  expect(sent!.rooms[0]).toEqual({ roomId: 1, outlets: 0, why: '' });
});

test('a later phone call is saved, with whether the customer answered', async () => {
  const sent: unknown[] = [];
  priya({ actions: ['call'] }, {
    'POST /api/sales/requests/1/call': (body: unknown) => {
      sent.push(body);
      return record({ actions: ['call'] });
    },
  });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Save a phone call' }));
  const form = screen.getByRole('form', { name: 'Save a phone call' });
  await user.selectOptions(within(form).getByLabelText('Did Maya answer?'), 'No answer');
  await user.type(within(form).getByLabelText('What was the call about?'), 'The email with the link');
  await user.click(within(form).getByRole('button', { name: 'Save the call' }));
  expect(await within(part()).findByRole('status')).toHaveTextContent('Saved the call.');
  expect(sent).toEqual([{ seen: { statusId: 9, calls: 2 }, answered: false, about: 'The email with the link' }]);
  await user.click(screen.getByRole('button', { name: 'Save a phone call' }));
  await user.click(screen.getByRole('button', { name: 'Not now' }));
  expect(screen.queryByRole('form', { name: 'Save a phone call' })).not.toBeInTheDocument();
});

test('something is not in the price guide: the specialist asks Product and Services, and the record keeps the question', async () => {
  const sent: unknown[] = [];
  const question = {
    id: 1,
    requestId: 1,
    customerId: 5,
    customer: 'Maya Okafor',
    question: 'Do we sell a smart plug for a 240-volt dryer outlet?',
    askedBy: 'Priya Raman, Sales specialist',
    askedAt: '2027-01-15T16:00:00Z',
    answer: null,
    answeredBy: null,
    answeredAt: null,
  };
  priya({ actions: ['product-question'] }, {
    'POST /api/sales/requests/1/product-question': (body: unknown) => {
      sent.push(body);
      return record({ actions: ['product-question'], priceQuestions: [question] });
    },
  });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Ask Product and Services' }));
  const form = screen.getByRole('form', { name: 'Ask Product and Services' });
  expect(form).toHaveTextContent("Something isn't in the price guide? Ask Product and Services, and never guess.");
  await user.type(within(form).getByLabelText(/Your question/), 'Do we sell a smart plug for a 240-volt dryer outlet?');
  await user.click(within(form).getByRole('button', { name: 'Send the question' }));
  expect(await within(part()).findByRole('status')).toHaveTextContent('Your question is with Product and Services. The quote waits for their answer.');
  expect(sent).toEqual([{ seen: { statusId: 9, calls: 2 }, question: 'Do we sell a smart plug for a 240-volt dryer outlet?' }]);
  await openTab('Request');
  expect(foldOf('Questions to Product and Services')).toHaveAttribute('open');
  expect(screen.getByRole('article', { name: 'Question about Maya Okafor' })).toHaveTextContent("Product and Services hasn't answered yet.");
});

// ------------------------------------------------------------------ the quote

test("Priya writes Maya's quote from the list: six smart devices, $3,000, and she sends it alone", async () => {
  let sent: Record<string, unknown> | undefined;
  priya({ actions: ['quote'], quoteDraft: DRAFT }, {
    'POST /api/sales/requests/1/quote': (body: unknown) => {
      sent = body as typeof sent;
      return record({ status: 'Quote sent', waitingFor: 'Maya Okafor', actions: [], quotes: [quote()] });
    },
  });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Write the quote' }));
  const form = screen.getByRole('form', { name: 'The quote for Maya' });
  const table = within(form).getByRole('table', { name: 'How many of each smart device' });
  expect(within(table).getByLabelText('Smart plugs, inside: how many')).toHaveValue('20');
  expect(within(table).getByLabelText('Sensors that turn off the lights: how many')).toHaveValue('12');
  expect(within(table).getByRole('row', { name: /Smart bulbs/ })).toHaveTextContent('Smart bulbseach$20$800');
  expect(within(table).getByRole('row', { name: /^Total/ })).toHaveTextContent('$3,000');
  expect(within(form).queryByText(/the sales manager checks it before it is sent/)).not.toBeInTheDocument();
  expect(within(form).queryByText('Already paid for our visit')).not.toBeInTheDocument();

  await user.click(within(form).getByRole('checkbox', { name: 'Is everything Maya asked for in it?' }));
  await user.click(within(form).getByRole('checkbox', { name: "Do the numbers match Maya's list?" }));
  await user.click(within(form).getByRole('checkbox', { name: "Does each plug and bulb fit what is in Maya's photos?" }));
  await user.click(within(form).getByRole('button', { name: 'Send this price: $3,000' }));

  // The quote is kept under "Request", open while the customer has not signed.
  await waitFor(() => expect(sent).toBeDefined());
  await openTab('Request');
  expect(await screen.findByRole('heading', { name: 'Quotes' })).toBeInTheDocument();
  expect(foldOf('Quotes')).toHaveAttribute('open');
  expect(sent).toEqual({
    seen: { statusId: 9, calls: 2 },
    lines: [
      { pieceId: 1, howMany: 20 },
      { pieceId: 2, howMany: 2 },
      { pieceId: 3, howMany: 40 },
      { pieceId: 4, howMany: 12 },
      { pieceId: 5, howMany: 1 },
      { pieceId: 6, howMany: 1 },
    ],
    electrician: '',
    askedFor: true,
    numbersMatch: true,
    fitsPhotos: true,
  });

  // The record keeps the quote, with its six lines.
  const card = screen.getByRole('article', { name: 'Quote 1: $3,000' });
  expect(card).toHaveTextContent('Sent: this is the price now');
  const lines = within(card).getByRole('table', { name: 'Quote 1, for each smart device' });
  expect(within(lines).getAllByRole('row').map((row) => Array.from(row.querySelectorAll('th, td')).map((cell) => cell.textContent))).toEqual([
    ['What they get', 'How many', 'Price for each', 'Total'],
    ['Smart plugs, inside', '20', '$25', '$500'],
    ['Smart plugs, outside (weatherproof)', '2', '$50', '$100'],
    ['Smart bulbs', '40', '$20', '$800'],
    ['Sensors that turn off the lights', '12 rooms', '$50', '$600'],
    ['Hub', '1', '$200', '$200'],
    ['Installation, app, set-up and switch covers', '1', '$800', '$800'],
    ['Total', '$3,000'],
  ]);
  expect(within(card).getByText('Checked').nextElementSibling).toHaveTextContent('Not needed: $5,000 or less');
  expect(within(card).getByText('Valid until').nextElementSibling).toHaveTextContent('February 17, 2027, at these prices');
  expect(within(card).queryByRole('button', { name: 'Checked: send it' })).not.toBeInTheDocument();
});

test('a quote above $5,000 goes to the sales manager, with the visit taken off and the outlets for an electrician', async () => {
  let sent: { lines: unknown[]; electrician: string } | undefined;
  priya(
    {
      actions: ['quote'],
      quoteDraft: { ...DRAFT, visitCreditCents: 19900, electrician: 'Two outlets in the attached garage have only two holes. A licensed electrician has to change them first.' },
    },
    {
      'POST /api/sales/requests/1/quote': (body: unknown) => {
        sent = body as typeof sent;
        return record({ actions: ['quote-take-back'], quotes: [BIG] });
      },
    },
  );
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Write the quote' }));
  const form = screen.getByRole('form', { name: 'The quote for Maya' });
  expect(within(form).getByRole('row', { name: /Already paid for our visit/ })).toHaveTextContent('−$199');
  expect(within(form).getByLabelText(/What an electrician must do first/)).toHaveValue(
    'Two outlets in the attached garage have only two holes. A licensed electrician has to change them first.',
  );

  const bulbs = within(form).getByLabelText('Smart bulbs: how many');
  await user.clear(bulbs);
  await user.type(bulbs, '200');
  const hub = within(form).getByLabelText('Hub: how many');
  await user.clear(hub);
  await user.type(hub, '1');
  expect(within(form).getByRole('row', { name: /^Total/ })).toHaveTextContent('$6,200');
  expect(within(form).getByRole('note')).toHaveTextContent('Above $5,000: the sales manager checks it before it is sent.');

  await user.click(within(form).getByRole('button', { name: 'Give it to the sales manager to check: $6,200' }));
  expect(await within(part()).findByRole('status')).toHaveTextContent('The quote of $6,200 is with the sales manager, who checks it before it is sent.');
  expect(sent!.lines).toContainEqual({ pieceId: 3, howMany: 200 });
  expect(sent!.electrician).toMatch(/only two holes/);

  await openTab('Request');
  const card = screen.getByRole('article', { name: 'Quote 4: $6,200' });
  expect(card).toHaveTextContent('Waiting for the sales manager’s check');
  expect(within(card).getByText('Checked').nextElementSibling).toHaveTextContent('Not yet: it is above $5,000');
  // Nobody checks their own quote.
  expect(within(card).queryByRole('button', { name: 'Checked: send it' })).not.toBeInTheDocument();
  await openTab('Overview');
  expect(screen.getByRole('button', { name: 'Take the quote back' })).toBeInTheDocument();
});

test('a smart device with nothing typed is left out, and a refusal keeps the quote open', async () => {
  let sent: { lines: unknown[]; askedFor: boolean } | undefined;
  priya({ actions: ['quote'], quoteDraft: { ...DRAFT, suggested: [] } }, {
    'POST /api/sales/requests/1/quote': (body: unknown) => {
      sent = body as typeof sent;
      return answer(400, { message: 'Answer the three questions of the check before you send the quote.' });
    },
  });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Write the quote' }));
  const form = screen.getByRole('form', { name: 'The quote for Maya' });
  expect(within(form).getByRole('button', { name: 'Send this price: $0' })).toBeInTheDocument();
  const hub = within(form).getByLabelText('Hub: how many');
  await user.clear(hub);
  await user.type(hub, '2');
  await user.click(within(form).getByRole('button', { name: 'Send this price: $400' }));
  expect(await within(part()).findByRole('alert')).toHaveTextContent('Answer the three questions of the check before you send the quote.');
  expect(sent!.lines).toEqual([{ pieceId: 5, howMany: 2 }]);
  expect(sent!.askedFor).toBe(false);
  expect(within(form).getByLabelText('Hub: how many')).toHaveValue('2');
});

test('a double click on "Send this price" sends one quote', async () => {
  let calls = 0;
  let finish: (value: Response) => void = () => {};
  priya({ actions: ['quote'], quoteDraft: DRAFT }, {
    'POST /api/sales/requests/1/quote': () => {
      calls++;
      return new Promise<Response>((resolve) => (finish = resolve));
    },
  });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Write the quote' }));
  const button = screen.getByRole('button', { name: 'Send this price: $3,000' });
  await user.dblClick(button);
  await waitFor(() => expect(screen.getByRole('button', { name: 'Sending…' })).toBeDisabled());
  expect(calls).toBe(1);
  finish(answer(200, record({ quotes: [quote()] })));
  await openTab('Request');
  expect(await screen.findByRole('article', { name: 'Quote 1: $3,000' })).toBeInTheDocument();
});

test('the writer takes back a quote that waits for the check', async () => {
  const sent: unknown[] = [];
  priya({ actions: ['quote-take-back'], quotes: [BIG] }, {
    'POST /api/sales/requests/1/quote-take-back': (body: unknown) => {
      sent.push(body);
      return record({ actions: ['quote'], quoteDraft: DRAFT, quotes: [{ ...BIG, state: 'Taken back' }] });
    },
  });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Take the quote back' }));
  expect(await within(part()).findByRole('status')).toHaveTextContent('You took the quote back. You can change it and send it again.');
  expect(sent).toEqual([{ seen: { statusId: 9, calls: 2 } }]);
  expect(screen.getByRole('button', { name: 'Write the quote' })).toBeInTheDocument();
  await openTab('Request');
  expect(screen.getByRole('article', { name: 'Quote 4: $6,200' })).toHaveTextContent('Taken back');
});

test("the customer's question about the price is shown, and the specialist answers it", async () => {
  const sent: unknown[] = [];
  priya({ status: 'Quote sent', actions: ['answer-question', 'call'], quotes: [quote()], customerQuestion: 'Do the bulbs fit my ceiling fan?' }, {
    'POST /api/sales/requests/1/answer-question': (body: unknown) => {
      sent.push(body);
      return record({ status: 'Quote sent', actions: ['call'], quotes: [quote()] });
    },
  });
  const user = userEvent.setup();
  expect(await screen.findByText(/Maya asked about the price/)).toHaveTextContent('"Do the bulbs fit my ceiling fan?"');
  await user.click(screen.getByRole('button', { name: "Answer Maya's question" }));
  const form = screen.getByRole('form', { name: "Answer Maya's question" });
  expect(form).toHaveTextContent('Maya asked: "Do the bulbs fit my ceiling fan?"');
  await user.type(within(form).getByLabelText(/Your answer/), 'Yes, they fit a standard light socket.');
  await user.click(within(form).getByRole('button', { name: 'Send the answer' }));
  expect(await within(part()).findByRole('status')).toHaveTextContent('Your answer is emailed to Maya.');
  expect(sent).toEqual([{ seen: { statusId: 9, calls: 2 }, text: 'Yes, they fit a standard light socket.' }]);
  expect(screen.queryByRole('button', { name: "Answer Maya's question" })).not.toBeInTheDocument();
});

// ------------------------------------------------------------------ the sales manager's check

function grace(routes: Record<string, unknown> = {}) {
  backend(GRACE, { ...PORTALS, 'GET /api/customers/5/record': record({ quotes: [{ ...BIG, youMayCheck: true }] }), ...routes });
  open('/portal/sales/customers/5');
}

test('the sales manager checks a quote above $5,000, and that sends it', async () => {
  let calls = 0;
  let finish: (value: Response) => void = () => {};
  grace({
    'POST /api/sales/quotes/4/check': () => {
      calls++;
      return new Promise<Response>((resolve) => (finish = resolve));
    },
  });
  const user = userEvent.setup();
  // The overview says a quote waits for the check, and its link opens the quote.
  expect(await screen.findByText('Quote 4, $6,200, waits for your check.')).toBeInTheDocument();
  await user.click(screen.getByRole('link', { name: 'Open the quote' }));
  expect(screen.getByRole('tab', { name: 'Request' })).toHaveAttribute('aria-selected', 'true');
  const check = await screen.findByRole('group', { name: 'The check of quote 4' });
  expect(check).toHaveTextContent("it can't be sent until someone other than its writer has checked it");
  const button = within(check).getByRole('button', { name: 'Checked: send it' });
  await user.dblClick(button);
  await waitFor(() => expect(button).toBeDisabled());
  expect(calls).toBe(1);
  finish(
    answer(200, record({ status: 'Quote sent', quotes: [{ ...BIG, state: 'Sent', current: true, checkedBy: 'Grace Liu, Sales manager', checkedAt: '2027-01-18T16:00:00Z', sentAt: '2027-01-18T16:00:00Z', validUntil: '2027-02-17' }] })),
  );
  const card = await screen.findByRole('article', { name: 'Quote 4: $6,200' });
  await waitFor(() => expect(card).toHaveTextContent('Sent: this is the price now'));
  expect(within(card).getByText('Checked').nextElementSibling).toHaveTextContent('Grace Liu, Sales manager');
  expect(screen.queryByRole('group', { name: 'The check of quote 4' })).not.toBeInTheDocument();
});

test('the sales manager sends a quote back with what has to change, and a refusal is shown', async () => {
  const sent: unknown[] = [];
  grace({
    'POST /api/sales/quotes/4/send-back': (body: unknown) => {
      sent.push(body);
      if (sent.length === 1) return answer(400, { message: 'Write what has to change.' });
      return record({ actions: [], quotes: [{ ...BIG, state: 'Sent back', sentBackWhy: 'Maya has 40 lights, not 200.' }] });
    },
  });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('link', { name: 'Open the quote' }));
  const check = await screen.findByRole('group', { name: 'The check of quote 4' });
  await user.click(within(check).getByRole('button', { name: 'Send it back' }));
  const form = within(check).getByRole('form', { name: 'Send quote 4 back' });
  await user.click(within(form).getByRole('button', { name: 'Send it back to its writer' }));
  expect(await within(check).findByRole('alert')).toHaveTextContent('Write what has to change.');
  await user.type(within(form).getByLabelText(/What has to change/), 'Maya has 40 lights, not 200.');
  await user.click(within(form).getByRole('button', { name: 'Send it back to its writer' }));
  const card = await screen.findByRole('article', { name: 'Quote 4: $6,200' });
  await waitFor(() => expect(within(card).getByText('Sent back', { selector: 'dt' }).nextElementSibling).toHaveTextContent('Maya has 40 lights, not 200.'));
  expect(sent).toEqual([{ why: '' }, { why: 'Maya has 40 lights, not 200.' }]);
  expect(screen.queryByRole('group', { name: 'The check of quote 4' })).not.toBeInTheDocument();
});

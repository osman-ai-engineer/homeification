import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { VisitRow } from '../shared/api';
import { homeCheck, photo, PIECES } from '../shared/step-four-fixtures';
import {
  AMARA,
  answer,
  backend,
  DANA,
  GRACE,
  LUIS,
  NOBODY,
  open,
  pretendBrowser,
  PRIYA,
  SERVICES_SPECIALIST,
  TESS,
} from '../shared/test-backend';

// Step 4 of the journey outside the customer's record: the guide anyone reads, and the working
// pages of Product and Services, Operations, Finance and the sales manager.

function portal(key: string, name: string) {
  return { [`GET /api/portals/${key}`]: { key, name, ledBy: 'A chief', teams: [] } };
}
const PRODUCT = portal('product', 'Product and Services');
const OPERATIONS = portal('operations', 'Operations');
const FINANCE = { ...portal('finance', 'Finance'), 'GET /api/finance/refunds': [] as unknown };
const SALES = portal('sales', 'Sales and Marketing');

const STEPS = {
  steps: [
    { id: 1, position: 1, whatToDo: 'Go from room to room, with the list from your own page.', whatToPhotograph: null },
    { id: 2, position: 2, whatToDo: 'Count the outlets and the lights in each room.', whatToPhotograph: null },
    { id: 3, position: 3, whatToDo: 'Take one photo of each kind of wall outlet.', whatToPhotograph: 'One of each kind of wall outlet' },
  ],
};

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

// ------------------------------------------------------------------ the guide anyone reads

test('anyone reads "Check your home yourself", with the steps word for word', async () => {
  backend(NOBODY, { 'GET /api/home-check-guide': STEPS });
  open('/check-your-home');
  expect(await screen.findByRole('heading', { level: 1, name: 'Check your home yourself' })).toBeInTheDocument();
  const steps = await screen.findByRole('list', { name: 'The steps of the check' });
  expect(within(steps).getAllByRole('listitem').map((step) => step.textContent)).toEqual(STEPS.steps.map((step) => step.whatToDo));
  expect(screen.getByText(/They can't show the wiring behind them/)).toBeInTheDocument();
  expect(screen.getByText(/The visit costs \$199, and we take it off the price if you go ahead/)).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Open your own page' })).toHaveAttribute('href', '/portal');
  expect(screen.getByText(/Homeification is a fictional company/)).toBeInTheDocument();
});

test('the guide says when it is loading, when it is empty, and when it cannot be loaded', async () => {
  let finish: (value: Response) => void = () => {};
  backend(NOBODY, { 'GET /api/home-check-guide': () => new Promise<Response>((resolve) => (finish = resolve)) });
  const waiting = open('/check-your-home');
  expect(await screen.findByText('Loading the guide…')).toBeInTheDocument();
  finish(answer(200, { steps: [] }));
  expect(await screen.findByText('The guide is being written. Please ask a member of our team.')).toBeInTheDocument();
  waiting.unmount();

  backend(NOBODY, { 'GET /api/home-check-guide': answer(500, {}) });
  open('/check-your-home');
  expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong. Please try again.');
  expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
});

// ------------------------------------------------------------------ Product and Services: the home-check guide

test('a services specialist changes a step, moves it, adds one and takes one out', async () => {
  const sent: unknown[] = [];
  const keep = (body: unknown) => {
    sent.push(body);
    return STEPS;
  };
  backend(SERVICES_SPECIALIST, {
    ...PRODUCT,
    'GET /api/home-check-guide': STEPS,
    'POST /api/product/home-check-guide/2': keep,
    'POST /api/product/home-check-guide': keep,
    'DELETE /api/product/home-check-guide/3': () => {
      sent.push('removed 3');
      return { steps: STEPS.steps.slice(0, 2) };
    },
  });
  const user = userEvent.setup();
  open('/portal/product/home-check-guide');
  expect(await screen.findByRole('heading', { level: 2, name: 'Check your home yourself' })).toBeInTheDocument();
  expect(within(await screen.findByRole('list', { name: 'The steps of the check' })).getAllByRole('listitem')).toHaveLength(3);

  await user.click(screen.getByRole('button', { name: 'Change step 2' }));
  const change = screen.getByRole('form', { name: 'Change step 2' });
  const what = within(change).getByLabelText('What the customer does');
  expect(what).toHaveValue('Count the outlets and the lights in each room.');
  await user.clear(what);
  await user.type(what, 'Count every outlet and every light.');
  await user.selectOptions(within(change).getByLabelText('Its place in the order'), 'Step 1');
  await user.click(within(change).getByRole('button', { name: 'Save the step' }));
  expect(await screen.findByText('Saved step 1.')).toBeInTheDocument();
  expect(sent[0]).toEqual({ whatToDo: 'Count every outlet and every light.', whatToPhotograph: '', position: 1 });

  const add = screen.getByRole('form', { name: 'Add a step' });
  await user.type(within(add).getByLabelText('What the customer does'), 'Send us your list and photos.');
  await user.type(within(add).getByLabelText(/What to photograph/), 'Nothing');
  await user.click(within(add).getByRole('button', { name: 'Add to the guide' }));
  expect(await screen.findByText('Added to the guide, as the last step.')).toBeInTheDocument();
  expect(sent[1]).toEqual({ whatToDo: 'Send us your list and photos.', whatToPhotograph: 'Nothing' });

  await user.click(screen.getByRole('button', { name: 'Take step 3 out' }));
  expect(await screen.findByText('Taken out of the guide: step 3.')).toBeInTheDocument();
  expect(sent[2]).toBe('removed 3');
  expect(within(screen.getByRole('list', { name: 'The steps of the check' })).getAllByRole('listitem')).toHaveLength(2);
});

test('the guide shows what the backend refuses, and a double click adds one step', async () => {
  let calls = 0;
  let finish: (value: Response) => void = () => {};
  backend(SERVICES_SPECIALIST, {
    ...PRODUCT,
    'GET /api/home-check-guide': { steps: [] },
    'POST /api/product/home-check-guide': () => {
      calls++;
      return new Promise<Response>((resolve) => (finish = resolve));
    },
  });
  const user = userEvent.setup();
  open('/portal/product/home-check-guide');
  expect(await screen.findByText('The guide has no steps yet.')).toBeInTheDocument();
  const button = screen.getByRole('button', { name: 'Add to the guide' });
  await user.dblClick(button);
  await waitFor(() => expect(button).toBeDisabled());
  expect(calls).toBe(1);
  finish(answer(400, { message: 'Write what the customer does in this step.' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Write what the customer does in this step.');
});

test('a tangible products specialist reads the home-check guide and cannot change it', async () => {
  backend(TESS, { ...PRODUCT, 'GET /api/home-check-guide': STEPS });
  open('/portal/product/home-check-guide');
  expect(await screen.findByRole('list', { name: 'The steps of the check' })).toBeInTheDocument();
  expect(screen.getByText('Only the services manager and specialists, and the chief product officer, change the guide.')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Change step 1' })).not.toBeInTheDocument();
  expect(screen.queryByRole('form', { name: 'Add a step' })).not.toBeInTheDocument();
});

// ------------------------------------------------------------------ Product and Services: the price guide

test('a tangible products specialist changes a price, adds a smart device and stops selling one', async () => {
  const sent: unknown[] = [];
  const keep = (body: unknown) => {
    sent.push(body);
    return { pieces: PIECES };
  };
  backend(TESS, {
    ...PRODUCT,
    'GET /api/product/price-guide': { pieces: PIECES },
    'POST /api/product/price-guide/3': keep,
    'POST /api/product/price-guide': keep,
    'POST /api/product/price-guide/5': (body: unknown) => {
      sent.push(body);
      return { pieces: PIECES.map((piece) => (piece.id === 5 ? { ...piece, sold: false } : piece)) };
    },
  });
  const user = userEvent.setup();
  open('/portal/product/price-guide');
  expect(await screen.findByRole('heading', { level: 2, name: 'The price guide' })).toBeInTheDocument();
  const table = await screen.findByRole('table', { name: 'The price guide' });
  expect(within(table).getByRole('row', { name: /Smart bulbs/ })).toHaveTextContent('Smart bulbseach$20Yes');
  expect(within(table).getAllByRole('row')).toHaveLength(7);

  await user.click(within(table).getByRole('button', { name: 'Change Smart bulbs' }));
  const change = screen.getByRole('form', { name: 'Change Smart bulbs' });
  const price = within(change).getByLabelText(/Price, in dollars/);
  expect(price).toHaveValue('20');
  await user.clear(price);
  await user.type(price, 'twenty');
  await user.click(within(change).getByRole('button', { name: 'Save' }));
  expect(screen.getByRole('alert')).toHaveTextContent('Type the price in dollars, such as 25 or 25.50.');
  expect(sent).toEqual([]);
  await user.clear(price);
  await user.type(price, '22.50');
  await user.click(within(change).getByRole('button', { name: 'Save' }));
  expect(await screen.findByText('Saved: Smart bulbs, $22.50.')).toBeInTheDocument();
  expect(sent[0]).toEqual({ name: 'Smart bulbs', unit: 'each', priceCents: 2250, sold: true });

  const add = screen.getByRole('form', { name: 'Add a smart device' });
  await user.type(within(add).getByLabelText('Smart device'), 'Smart plug for a 240-volt outlet');
  await user.type(within(add).getByLabelText(/Unit/), 'each');
  await user.type(within(add).getByLabelText(/Price, in dollars/), '60');
  await user.click(within(add).getByRole('button', { name: 'Add to the price guide' }));
  expect(await screen.findByText('Added to the price guide: Smart plug for a 240-volt outlet, $60.')).toBeInTheDocument();
  expect(sent[1]).toEqual({ name: 'Smart plug for a 240-volt outlet', unit: 'each', priceCents: 6000 });

  await user.click(screen.getByRole('button', { name: 'Stop selling Hub' }));
  expect(await screen.findByText('We no longer sell: Hub.')).toBeInTheDocument();
  expect(sent[2]).toEqual({ name: 'Hub', unit: 'each', priceCents: 20000, sold: false });
  expect(screen.getByRole('row', { name: /Hub/ })).toHaveTextContent('No longer sold');
  expect(screen.getByRole('button', { name: 'Sell Hub again' })).toBeInTheDocument();
});

test('the price guide shows what the backend refuses, and says when it is empty or cannot be loaded', async () => {
  backend(TESS, {
    ...PRODUCT,
    'GET /api/product/price-guide': { pieces: [] },
    'POST /api/product/price-guide': answer(400, { message: 'Give the smart device a name.' }),
  });
  const user = userEvent.setup();
  const empty = open('/portal/product/price-guide');
  expect(await screen.findByText('The price guide has no smart devices yet.')).toBeInTheDocument();
  await user.type(screen.getByLabelText(/Price, in dollars/), '5');
  await user.click(screen.getByRole('button', { name: 'Add to the price guide' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Give the smart device a name.');
  empty.unmount();

  backend(TESS, { ...PRODUCT, 'GET /api/product/price-guide': answer(403, {}) });
  open('/portal/product/price-guide');
  expect(await screen.findByRole('alert')).toHaveTextContent('This belongs to another role. Each role opens only its own pages.');
});

test('a sales specialist reads the price guide and cannot change it', async () => {
  backend(PRIYA, { ...SALES, 'GET /api/product/price-guide': { pieces: PIECES } });
  open('/portal/sales/price-guide');
  const table = await screen.findByRole('table', { name: 'The price guide' });
  expect(within(table).getByRole('row', { name: /Hub/ })).toHaveTextContent('$200');
  expect(screen.queryByRole('button', { name: 'Change Hub' })).not.toBeInTheDocument();
  expect(screen.queryByRole('form', { name: 'Add a smart device' })).not.toBeInTheDocument();
  expect(screen.getByText(/Only the tangible products manager and specialists, and the chief product officer, change the price guide/)).toBeInTheDocument();
});

// ------------------------------------------------------------------ Product and Services: questions from Sales

const QUESTION = {
  id: 1,
  requestId: 1,
  customerId: 5,
  customer: 'Maya Okafor',
  question: 'The customer wants a smart plug for a 240-volt dryer outlet. Do we sell one?',
  askedBy: 'Priya Raman, Sales specialist',
  askedAt: '2027-01-15T16:00:00Z',
  answer: null,
  answeredBy: null,
  answeredAt: null,
};
const ANSWERED = { ...QUESTION, id: 2, question: 'Do we sell bulbs for a ceiling fan?', answer: 'Yes: the smart bulb fits it.', answeredBy: 'Tess Proudfoot, Tangible products specialist', answeredAt: '2027-01-15T18:00:00Z' };

test('a tangible products specialist answers a question from Sales', async () => {
  const sent: unknown[] = [];
  backend(TESS, {
    ...PRODUCT,
    'GET /api/product/questions': [QUESTION, ANSWERED],
    'POST /api/product/questions/1/answer': (body: unknown) => {
      sent.push(body);
      return [{ ...QUESTION, answer: 'Not yet. Tell her we do not.', answeredBy: 'Tess Proudfoot, Tangible products specialist', answeredAt: '2027-01-15T19:00:00Z' }, ANSWERED];
    },
  });
  const user = userEvent.setup();
  open('/portal/product/questions');
  expect(await screen.findByRole('heading', { level: 2, name: 'Questions from Sales' })).toBeInTheDocument();
  expect(await screen.findByRole('heading', { name: 'Waiting for an answer' })).toBeInTheDocument();
  expect(screen.getByText('Do we sell bulbs for a ceiling fan?').closest('article')).toHaveTextContent('Answer: Yes: the smart bulb fits it.');

  const form = screen.getByRole('form', { name: 'Answer the question about Maya Okafor' });
  await user.type(within(form).getByLabelText('Your answer'), 'Not yet. Tell her we do not.');
  await user.dblClick(within(form).getByRole('button', { name: 'Send the answer' }));
  expect(await screen.findByText("Answered. Priya Raman, Sales specialist sees it on the customer's record.")).toBeInTheDocument();
  expect(sent).toEqual([{ answer: 'Not yet. Tell her we do not.' }]);
  expect(screen.getByText('Every question is answered.')).toBeInTheDocument();
  expect(screen.queryByRole('form', { name: /Answer the question/ })).not.toBeInTheDocument();
});

test('the questions page shows a refusal, says when there are none, and hides the form from those who only read', async () => {
  backend(TESS, {
    ...PRODUCT,
    'GET /api/product/questions': [QUESTION],
    'POST /api/product/questions/1/answer': answer(400, { message: 'Write your answer first.' }),
  });
  const user = userEvent.setup();
  const first = open('/portal/product/questions');
  await user.click(await screen.findByRole('button', { name: 'Send the answer' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Write your answer first.');
  first.unmount();

  backend(TESS, { ...PRODUCT, 'GET /api/product/questions': [] });
  const none = open('/portal/product/questions');
  expect(await screen.findByText('Sales and Marketing has no questions right now.')).toBeInTheDocument();
  none.unmount();

  backend({ ...TESS, permissions: TESS.permissions.filter((p) => p !== 'product.questions.answer') }, { ...PRODUCT, 'GET /api/product/questions': [QUESTION] });
  const reader = open('/portal/product/questions');
  expect(await screen.findByText(/Only the tangible products manager and specialists, and the chief product officer, answer/)).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Send the answer' })).not.toBeInTheDocument();
  reader.unmount();

  // A services specialist has no such page.
  backend(SERVICES_SPECIALIST, PRODUCT);
  open('/portal/product/questions');
  expect(await screen.findByRole('heading', { name: "This page doesn't exist" })).toBeInTheDocument();
});

// ------------------------------------------------------------------ Operations: the open days

const DAYS = [
  { day: '2027-01-19', installations: 2, installationsTaken: 1, visits: 2, morningBooked: 1, afternoonBooked: 0 },
  { day: '2027-01-20', installations: 2, installationsTaken: 0, visits: 2, morningBooked: 0, afternoonBooked: 0 },
];

test('the installation manager changes the room on an open day', async () => {
  const sent: unknown[] = [];
  backend(LUIS, {
    ...OPERATIONS,
    'GET /api/operations/open-days': DAYS,
    'POST /api/operations/open-days/2027-01-19': (body: unknown) => {
      sent.push(body);
      return [{ ...DAYS[0], visits: 3 }, DAYS[1]];
    },
  });
  const user = userEvent.setup();
  open('/portal/operations/open-days');
  expect(await screen.findByRole('heading', { level: 2, name: 'Open days' })).toBeInTheDocument();
  const table = await screen.findByRole('table', { name: 'Open days' });
  expect(within(table).getByRole('row', { name: /Tuesday, January 19/ })).toHaveTextContent('Tuesday, January 1921210');

  await user.click(within(table).getByRole('button', { name: 'Change Tuesday, January 19' }));
  const form = screen.getByRole('form', { name: 'Change Tuesday, January 19' });
  const visits = within(form).getByLabelText('Room for visits, in each half of the day');
  await user.clear(visits);
  await user.type(visits, 'many');
  await user.click(within(form).getByRole('button', { name: 'Save the day' }));
  expect(screen.getByRole('alert')).toHaveTextContent('Type two whole numbers. Type 0 to close the day.');
  await user.clear(visits);
  await user.type(visits, '3');
  await user.dblClick(within(form).getByRole('button', { name: 'Save the day' }));
  expect(await screen.findByText('Saved: Tuesday, January 19.')).toBeInTheDocument();
  expect(sent).toEqual([{ installations: 2, visits: 3 }]);
  expect(screen.getByRole('row', { name: /Tuesday, January 19/ })).toHaveTextContent('Tuesday, January 1921310');
});

test('the open days show a refusal, an empty list, and no "Change" for an installation specialist', async () => {
  backend(LUIS, {
    ...OPERATIONS,
    'GET /api/operations/open-days': DAYS,
    'POST /api/operations/open-days/2027-01-19': answer(400, { message: 'One visit is already booked that morning, so the room cannot be less than 1.' }),
  });
  const user = userEvent.setup();
  const first = open('/portal/operations/open-days');
  await user.click(await screen.findByRole('button', { name: 'Change Tuesday, January 19' }));
  await user.click(screen.getByRole('button', { name: 'Save the day' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('One visit is already booked that morning, so the room cannot be less than 1.');
  first.unmount();

  backend(DANA, { ...OPERATIONS, 'GET /api/operations/open-days': [] });
  const none = open('/portal/operations/open-days');
  expect(await screen.findByText('No day is open yet.')).toBeInTheDocument();
  none.unmount();

  backend(DANA, { ...OPERATIONS, 'GET /api/operations/open-days': DAYS });
  open('/portal/operations/open-days');
  expect(await screen.findByRole('table', { name: 'Open days' })).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /^Change/ })).not.toBeInTheDocument();
  expect(screen.getByText('Only the installation manager and the chief operating officer change the open days.')).toBeInTheDocument();
});

// ------------------------------------------------------------------ Operations: the visits

function visit(more: Partial<VisitRow> = {}): VisitRow {
  return {
    id: 1,
    requestId: 2,
    customerId: 6,
    customer: 'Sam Rivera',
    address: '14 Mill Lane',
    zipCode: '17011',
    phone: '717-555-0144',
    day: '2027-01-19',
    part: 'Morning',
    state: 'Booked',
    whoGoes: null,
    whoGoesId: null,
    yours: false,
    canEnter: false,
    candidates: [],
    ...more,
  };
}
const CANDIDATES = [
  { personId: 31, name: 'Dana Brooks, Installation specialist', free: true },
  { personId: 32, name: 'Omar Haddad, Installation specialist', free: false },
];

test('the installation manager chooses who goes, and only someone free that half of the day', async () => {
  const sent: unknown[] = [];
  let finish: (value: Response) => void = () => {};
  backend(LUIS, {
    ...OPERATIONS,
    'GET /api/operations/visits': [visit({ candidates: CANDIDATES })],
    'POST /api/operations/visits/1/who-goes': (body: unknown) => {
      sent.push(body);
      return new Promise<Response>((resolve) => (finish = resolve));
    },
  });
  const user = userEvent.setup();
  open('/portal/operations');
  expect(await screen.findByRole('heading', { level: 2, name: 'Visits' })).toBeInTheDocument();
  const table = await screen.findByRole('table', { name: 'Booked visits' });
  const row = within(table).getByRole('row', { name: /Sam Rivera/ });
  expect(row).toHaveTextContent('Tuesday, January 19, morning');
  expect(row).toHaveTextContent('14 Mill Lane');
  expect(row).toHaveTextContent('Nobody chosen yet');
  expect(within(row).getByRole('link', { name: 'Sam Rivera' })).toHaveAttribute('href', '/portal/operations/customers/6');

  await user.click(within(row).getByRole('button', { name: 'Choose who goes to Sam Rivera' }));
  expect(within(row).getByRole('alert')).toHaveTextContent('Choose who goes first.');
  expect(within(row).getByRole('option', { name: 'Omar Haddad, Installation specialist (not free then)' })).toBeDisabled();
  await user.selectOptions(within(row).getByRole('combobox', { name: 'Who goes to Sam Rivera' }), '31');
  const choose = within(row).getByRole('button', { name: 'Choose who goes to Sam Rivera' });
  await user.dblClick(choose);
  await waitFor(() => expect(choose).toBeDisabled());
  finish(answer(200, [visit({ candidates: CANDIDATES, whoGoes: 'Dana Brooks, Installation specialist', whoGoesId: 31 })]));

  expect(await screen.findByText('Dana Brooks, Installation specialist goes to Sam Rivera.')).toBeInTheDocument();
  expect(sent).toEqual([{ personId: 31 }]);
  expect(screen.getByRole('button', { name: 'Change who goes to Sam Rivera' })).toBeInTheDocument();
});

test('the visits page shows a refusal, an empty list, a failed load, and nothing to choose for a specialist', async () => {
  backend(LUIS, {
    ...OPERATIONS,
    'GET /api/operations/visits': [visit({ candidates: CANDIDATES })],
    'POST /api/operations/visits/1/who-goes': answer(400, { message: 'Dana Brooks already has a visit that morning.' }),
  });
  const user = userEvent.setup();
  const first = open('/portal/operations/visits');
  await user.selectOptions(await screen.findByRole('combobox', { name: 'Who goes to Sam Rivera' }), '31');
  await user.click(screen.getByRole('button', { name: 'Choose who goes to Sam Rivera' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Dana Brooks already has a visit that morning.');
  first.unmount();

  backend(DANA, { ...OPERATIONS, 'GET /api/operations/visits': [] });
  const none = open('/portal/operations/visits');
  expect(await screen.findByText('No visit is booked right now.')).toBeInTheDocument();
  none.unmount();

  backend(DANA, { ...OPERATIONS, 'GET /api/operations/visits': answer(500, {}) });
  const broken = open('/portal/operations/visits');
  expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong. Please try again.');
  broken.unmount();

  // Before the day of the visit, the person who goes sees it and cannot enter anything yet.
  backend(DANA, {
    ...OPERATIONS,
    'GET /api/operations/visits': [visit({ whoGoes: 'Dana Brooks, Installation specialist', whoGoesId: 31, yours: true }), visit({ id: 2, customer: 'Old Visit', state: 'Done' })],
  });
  open('/portal/operations/visits');
  expect(await screen.findByText('You enter the counts and photos on the day of the visit.')).toBeInTheDocument();
  expect(screen.queryByRole('combobox')).not.toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /Enter the counts and photos/ })).not.toBeInTheDocument();
  expect(within(screen.getByRole('table', { name: 'Visits that are done' })).getByRole('row', { name: /Old Visit/ })).toBeInTheDocument();
});

test('on the day, the person who went enters the counts and a photo, and gives the check to Sales and Marketing', async () => {
  const mine = visit({ whoGoes: 'Dana Brooks, Installation specialist', whoGoesId: 31, yours: true, canEnter: true });
  const check = homeCheck();
  let done: { rooms: { name: string; outlets: number | null }[] } | undefined;
  let calls = 0;
  const pretend = backend(DANA, {
    ...OPERATIONS,
    'GET /api/operations/visits': [mine],
    'GET /api/operations/visits/1': { visit: mine, homeCheck: check },
    'POST /api/operations/visits/1/photos': { visit: mine, homeCheck: homeCheck({ photos: [photo({ sentBy: 'Dana Brooks, Installation specialist' })] }) },
    'POST /api/operations/visits/1/rooms': { visit: mine, homeCheck: check },
    'POST /api/operations/visits/1/done': (body: unknown) => {
      calls++;
      done = body as typeof done;
      return [{ ...mine, state: 'Done' }];
    },
  });
  const user = userEvent.setup();
  open('/portal/operations/visits');
  await user.click(await screen.findByRole('button', { name: 'Enter the counts and photos for Sam Rivera' }));
  const form = await screen.findByRole('form', { name: "The check at Sam Rivera's home" });
  expect(within(form).getByRole('columnheader', { name: 'Photos' })).toBeInTheDocument();

  await user.type(within(form).getByLabelText('Kitchen: outlets'), '6');
  await user.type(within(form).getByLabelText('Kitchen: lights'), '5');
  await user.click(within(form).getByRole('button', { name: 'Add photos for Kitchen' }));
  await user.click(within(form).getByRole('button', { name: /^A wall outlet/ }));
  await user.upload(
    within(form).getByLabelText('Kitchen: photo files'),
    new File([new Uint8Array([255, 216, 255])], 'kitchen-outlet.jpg', { type: 'image/jpeg' }),
  );
  expect(await within(form).findByText('Saved: kitchen-outlet.jpg.')).toBeInTheDocument();
  const sent = pretend.mock.calls.find(([path]) => path === '/api/operations/visits/1/photos')![1]!.body as FormData;
  expect(sent.get('kind')).toBe('Outlet');
  expect((sent.getAll('files') as File[])[0].name).toBe('kitchen-outlet.jpg');
  // Sending a photo keeps what was typed.
  expect(within(form).getByLabelText('Kitchen: outlets')).toHaveValue('6');

  await user.click(within(form).getByRole('button', { name: 'Save the list for later' }));
  expect(await within(form).findByText('The list is saved.')).toBeInTheDocument();

  await user.type(within(form).getByLabelText('Kitchen: outlets'), '6');
  await user.dblClick(within(form).getByRole('button', { name: 'The check is done: give it to Sales and Marketing' }));
  expect(await screen.findByText('The check is done. The request is with Sales and Marketing now, as "Photos received".')).toBeInTheDocument();
  expect(calls).toBe(1);
  expect(done!.rooms).toHaveLength(14);
  expect(screen.queryByRole('form', { name: "The check at Sam Rivera's home" })).not.toBeInTheDocument();
  expect(screen.getByRole('table', { name: 'Visits that are done' })).toBeInTheDocument();
});

test('when the backend refuses the finished check, the form says why and stays open', async () => {
  const mine = visit({ whoGoes: 'Dana Brooks, Installation specialist', whoGoesId: 31, yours: true, canEnter: true });
  backend(DANA, {
    ...OPERATIONS,
    'GET /api/operations/visits': [mine],
    'GET /api/operations/visits/1': { visit: mine, homeCheck: homeCheck() },
    'POST /api/operations/visits/1/done': answer(400, { message: 'Send at least one photo of a wall outlet first.' }),
  });
  const user = userEvent.setup();
  open('/portal/operations/visits');
  await user.click(await screen.findByRole('button', { name: 'Enter the counts and photos for Sam Rivera' }));
  const form = await screen.findByRole('form', { name: "The check at Sam Rivera's home" });
  await user.click(within(form).getByRole('button', { name: 'The check is done: give it to Sales and Marketing' }));
  expect(await within(form).findByRole('alert')).toHaveTextContent('Send at least one photo of a wall outlet first.');
  await user.click(screen.getByRole('button', { name: 'Close this form' }));
  expect(screen.queryByRole('form', { name: "The check at Sam Rivera's home" })).not.toBeInTheDocument();
});

// ------------------------------------------------------------------ Finance: the payments

test('Finance sees every pretend payment, and whether it worked', async () => {
  backend(AMARA, {
    ...FINANCE,
    'GET /api/finance/payments': [
      { id: 2, requestId: 2, customerId: 6, customer: 'Sam Rivera', whatFor: 'Home-check visit', amountCents: 19900, worked: true, paidAt: '2027-01-15T15:05:00Z' },
      { id: 1, requestId: 2, customerId: 6, customer: 'Sam Rivera', whatFor: 'Home-check visit', amountCents: 19900, worked: false, paidAt: '2027-01-15T15:04:00Z' },
    ],
  });
  open('/portal/finance');
  expect(await screen.findByRole('heading', { level: 2, name: 'Payments' })).toBeInTheDocument();
  const table = await screen.findByRole('table', { name: 'Payments' });
  const rows = within(table).getAllByRole('row');
  expect(rows[1]).toHaveTextContent('Sam RiveraHome-check visit$199Paid');
  expect(rows[2]).toHaveTextContent('Sam RiveraHome-check visit$199Failed');
  expect(within(rows[1]).getByRole('link', { name: 'Sam Rivera' })).toHaveAttribute('href', '/portal/finance/customers/6');
  expect(screen.getByText(/No card number is ever saved/)).toBeInTheDocument();
  expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
  expect(await screen.findByText('No refund waits to be paid.')).toBeInTheDocument();
});

test('the payments page says when it is loading, empty, refused, and it is not there without the permission', async () => {
  let finish: (value: Response) => void = () => {};
  backend(AMARA, { ...FINANCE, 'GET /api/finance/payments': () => new Promise<Response>((resolve) => (finish = resolve)) });
  const waiting = open('/portal/finance/payments');
  expect(await screen.findByText('Loading the payments…')).toBeInTheDocument();
  finish(answer(200, []));
  expect(await screen.findByText('No customer has paid anything yet.')).toBeInTheDocument();
  waiting.unmount();

  backend(AMARA, { ...FINANCE, 'GET /api/finance/payments': answer(403, {}) });
  const refused = open('/portal/finance/payments');
  expect(await screen.findByRole('alert')).toHaveTextContent('This belongs to another role. Each role opens only its own pages.');
  refused.unmount();

  backend({ ...AMARA, permissions: ['portal.finance', 'customers.record.read'] }, FINANCE);
  open('/portal/finance/payments');
  expect(await screen.findByRole('heading', { name: "This page doesn't exist" })).toBeInTheDocument();
});

// ------------------------------------------------------------------ the sales manager's first page

const LATE_ROW = {
  requestId: 3,
  customerId: 7,
  customer: 'Jo Bauer',
  status: 'Photos received',
  picked: 'I want to automate my home',
  zipCode: '17011',
  phone: '717-555-0170',
  email: 'jo.bauer@example.com',
  arrived: '2027-01-11T15:00:00Z',
  waitingFor: 'Sales and Marketing',
  waitingSince: '2027-01-12T15:00:00Z',
  whoHasIt: 'Priya Raman, Sales specialist',
  toDo: 'Send the quote. It is late: the sales manager is told',
  late: true,
};

test('the sales manager lands on the quotes above $5,000 and the quotes that are late', async () => {
  backend(GRACE, {
    ...SALES,
    'GET /api/sales/quotes/to-check': [
      { quoteId: 4, requestId: 2, customerId: 6, customer: 'Sam Rivera', totalCents: 620000, writtenBy: 'Priya Raman, Sales specialist', writtenAt: '2027-01-15T16:00:00Z', yours: false },
      { quoteId: 5, requestId: 3, customerId: 7, customer: 'Jo Bauer', totalCents: 710000, writtenBy: 'Grace Liu, Sales manager', writtenAt: '2027-01-15T17:00:00Z', yours: true },
    ],
    'GET /api/sales/quotes/late': [LATE_ROW],
  });
  open('/portal/sales');
  expect(await screen.findByRole('heading', { level: 2, name: 'Quotes above $5,000' })).toBeInTheDocument();
  const table = await screen.findByRole('table', { name: 'Quotes above $5,000 to check' });
  const theirs = within(table).getByRole('row', { name: /Sam Rivera/ });
  expect(theirs).toHaveTextContent('$6,200');
  expect(theirs).toHaveTextContent('Priya Raman, Sales specialist');
  expect(theirs).toHaveTextContent('Check it on the record');
  expect(within(theirs).getByRole('link', { name: 'Sam Rivera' })).toHaveAttribute('href', '/portal/sales/customers/6');
  expect(within(table).getByRole('row', { name: /Jo Bauer/ })).toHaveTextContent('You wrote it, so someone else has to check it');

  expect(screen.getByRole('heading', { level: 2, name: 'Quotes that are late' })).toBeInTheDocument();
  const late = await screen.findByRole('table', { name: 'Quotes that are late' });
  expect(within(late).getByRole('row', { name: /Jo Bauer/ })).toHaveTextContent('It is late: the sales manager is told');
});

test('the page says when no quote waits and none is late, when it cannot be loaded, and a specialist has no such page', async () => {
  backend(GRACE, SALES);
  const empty = open('/portal/sales/quotes-to-check');
  expect(await screen.findByText('No quote is waiting for a check.')).toBeInTheDocument();
  expect(await screen.findByText('No quote is late.')).toBeInTheDocument();
  empty.unmount();

  backend(GRACE, { ...SALES, 'GET /api/sales/quotes/to-check': answer(500, {}) });
  const broken = open('/portal/sales/quotes-to-check');
  expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong. Please try again.');
  broken.unmount();

  backend(PRIYA, { ...SALES, 'GET /api/sales/requests': [] });
  const hers = open('/portal/sales');
  expect(await screen.findByRole('heading', { level: 2, name: 'Customers waiting' })).toBeInTheDocument();
  hers.unmount();
  backend(PRIYA, SALES);
  open('/portal/sales/quotes-to-check');
  expect(await screen.findByRole('heading', { name: "This page doesn't exist" })).toBeInTheDocument();
});

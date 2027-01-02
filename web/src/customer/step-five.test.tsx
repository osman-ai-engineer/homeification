import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { MyRequest, Signed, Signing } from '../shared/api';
import { MAYAS_QUOTE } from '../shared/step-four-fixtures';
import { answer, backend, foldOf, MAYA_SIGNED_IN, open, openTab, pretendBrowser } from '../shared/test-backend';

// Step 5 of the journey on the customer's own page: "Yes, go ahead", the day, the agreement, the
// signature and the first payment; then the day they have, their agreement and receipt, and cancelling.

const HER_PORTAL = { 'GET /api/portals/customer': { key: 'customer', name: 'Your home', ledBy: null, teams: [] } };

const AGREEMENT = [
  'YOUR AGREEMENT WITH HOMEIFICATION',
  'What you get: 50 smart plugs and 40 smart bulbs, put in and working.',
  'What it costs: $3,000.',
  'When you pay: $1,500 when you sign, and $1,500 after you tested everything.',
  'How you can cancel: until two working days before your installation, you get your first payment back.',
  'THE TERMS',
  'Homeification is a fictional company, made for teaching.',
].join('\n');

function signing(more: Partial<Signing> = {}): Signing {
  return {
    quoteId: 1,
    days: ['2027-01-25', '2027-01-26', '2027-01-27'],
    keptDay: null,
    keptUntil: null,
    text: AGREEMENT,
    addressNeeded: false,
    payNowCents: 150000,
    whyNot: null,
    ...more,
  };
}

function her(more: Partial<MyRequest> = {}): MyRequest {
  return {
    id: 1,
    picked: 'I want to automate my home',
    arrived: '2027-01-13T00:42:00Z',
    zipCode: '17011',
    status: 'Quote sent',
    reason: null,
    forYou: 'Your price is ready.',
    callAt: null,
    callWords: null,
    asksForATime: false,
    yourAnswer: null,
    requirements: null,
    homeCheck: null,
    visit: null,
    quote: MAYAS_QUOTE,
    yourQuestion: null,
    askedForFewerRooms: false,
    signing: signing(),
    signed: null,
    ...more,
  };
}

function signed(more: Partial<Signed> = {}): Signed {
  return {
    day: '2027-01-26',
    signedAt: '2027-01-16T02:20:00Z',
    paidCents: 150000,
    canCancel: true,
    fullRefund: true,
    freeUntil: '2027-01-24',
    refunds: [],
    ...more,
  };
}

const SIGNED = her({
  status: 'Signed and paid',
  forYou: "Thank you. We'll see you on Tuesday, January 26.",
  signing: null,
  signed: signed(),
});

function page(request: MyRequest, routes: Record<string, unknown> = {}) {
  const pretend = backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [request], ...routes });
  open('/portal/customer');
  return pretend;
}

/** The test browser has no drawing, so the canvas gets a pen that draws nothing and a fixed picture. */
function pretendCanvas() {
  const pen = { clearRect: vi.fn(), beginPath: vi.fn(), moveTo: vi.fn(), lineTo: vi.fn(), stroke: vi.fn() };
  vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(pen as unknown as CanvasRenderingContext2D);
  vi.spyOn(HTMLCanvasElement.prototype, 'toDataURL').mockReturnValue('data:image/png;base64,AAAA');
  return pen;
}

beforeEach(() => {
  pretendBrowser();
  pretendCanvas();
});
afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

// ------------------------------------------------------------------ yes, go ahead

test('Maya says yes with a keyboard only: she picks Tuesday, agrees, types her name and pays $1,500', async () => {
  let sent: unknown;
  page(her(), {
    'POST /api/my/requests/1/sign': (body: unknown) => {
      sent = body;
      return [SIGNED];
    },
  });
  const user = userEvent.setup();
  expect(await screen.findByRole('heading', { name: 'Ready to go ahead?' })).toBeInTheDocument();
  expect(screen.getByText(/pay\s+\$1,500 today/)).toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: 'Yes, go ahead' }));

  const form = screen.getByRole('form', { name: 'Yes, go ahead' });
  // The agreement is there to read before signing, with its headings in plain letters.
  const agreement = within(form).getByRole('region', { name: 'Your agreement' });
  expect(within(agreement).getByRole('heading', { name: 'Your agreement with Homeification' })).toBeInTheDocument();
  expect(within(agreement).getByText('What it costs: $3,000.')).toBeInTheDocument();
  expect(within(agreement).getByText('Homeification is a fictional company, made for teaching.')).toBeInTheDocument();
  expect(agreement).toHaveAttribute('tabindex', '0');
  expect(within(form).getByText(/Please don't enter real personal details/i)).toBeInTheDocument();
  expect(within(form).getByText(/Never copy a signature from an ID/)).toBeInTheDocument();

  // Nothing goes to the backend until every part is there. Each gap is named.
  const pay = within(form).getByRole('button', { name: 'Sign and pay $1,500' });
  await user.click(pay);
  expect(within(form).getByRole('alert')).toHaveTextContent('Pick a day for your installation.');
  within(form).getByRole('radio', { name: 'Tuesday, January 26' }).focus();
  await user.keyboard(' ');
  await user.click(pay);
  expect(within(form).getByRole('alert')).toHaveTextContent('Tick the box to say that you read the agreement and agree to it.');
  within(form).getByRole('checkbox', { name: 'I read the agreement, and I agree to it' }).focus();
  await user.keyboard(' ');
  await user.click(pay);
  expect(within(form).getByRole('alert')).toHaveTextContent('Sign the agreement: draw your signature, or type your name.');
  expect(sent).toBeUndefined();

  // The keyboard way to sign: no drawing is needed.
  within(form).getByRole('radio', { name: 'Type my name to sign' }).focus();
  await user.keyboard(' ');
  expect(within(form).queryByRole('img')).not.toBeInTheDocument();
  await user.type(within(form).getByLabelText(/Your full name/), 'Maya Okafor{Enter}');

  expect(await screen.findByText("Thank you. We'll see you on Tuesday, January 26.")).toBeInTheDocument();
  expect(sent).toEqual({ quoteId: 1, day: '2027-01-26', agreed: true, typedName: 'Maya Okafor', drawn: null, address: null, paymentWorks: true });
  expect(screen.queryByRole('form', { name: 'Yes, go ahead' })).not.toBeInTheDocument();
});

test('she draws her signature, clears it, draws again, and a second click pays only once', async () => {
  const sent: { drawn: string | null; typedName: string | null }[] = [];
  page(her(), {
    'POST /api/my/requests/1/sign': (body: unknown) => {
      sent.push(body as (typeof sent)[number]);
      return [SIGNED];
    },
  });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Yes, go ahead' }));
  const form = screen.getByRole('form', { name: 'Yes, go ahead' });
  await user.click(within(form).getByRole('radio', { name: 'Tuesday, January 26' }));
  await user.click(within(form).getByRole('checkbox', { name: 'I read the agreement, and I agree to it' }));

  const pad = within(form).getByRole('img', { name: 'An empty place to draw your signature' });
  expect(within(form).getByText('Nothing is drawn yet.')).toBeInTheDocument();
  expect(within(form).getByRole('button', { name: 'Clear and draw again' })).toBeDisabled();
  fireEvent.pointerDown(pad, { clientX: 10, clientY: 10, pointerId: 1 });
  fireEvent.pointerMove(pad, { clientX: 60, clientY: 30, pointerId: 1 });
  fireEvent.pointerUp(pad, { pointerId: 1 });
  expect(within(form).getByRole('img', { name: 'Your drawn signature' })).toBeInTheDocument();
  expect(within(form).getByText('Your signature is drawn.')).toBeInTheDocument();

  await user.click(within(form).getByRole('button', { name: 'Clear and draw again' }));
  expect(within(form).getByText('Nothing is drawn yet.')).toBeInTheDocument();
  await user.click(within(form).getByRole('button', { name: 'Sign and pay $1,500' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Sign the agreement: draw your signature, or type your name.');

  fireEvent.pointerDown(pad, { clientX: 10, clientY: 10, pointerId: 1 });
  fireEvent.pointerUp(pad, { pointerId: 1 });
  await user.dblClick(within(form).getByRole('button', { name: 'Sign and pay $1,500' }));
  expect(await screen.findByText("Thank you. We'll see you on Tuesday, January 26.")).toBeInTheDocument();
  expect(sent).toHaveLength(1);
  expect(sent[0]).toMatchObject({ drawn: 'data:image/png;base64,AAAA', typedName: null });
});

test('a drawing she left for "Type my name" is gone when she comes back to draw, and is never sent unseen', async () => {
  page(her());
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Yes, go ahead' }));
  const form = screen.getByRole('form', { name: 'Yes, go ahead' });
  const pad = within(form).getByRole('img', { name: 'An empty place to draw your signature' });
  fireEvent.pointerDown(pad, { clientX: 10, clientY: 10, pointerId: 1 });
  fireEvent.pointerUp(pad, { pointerId: 1 });
  expect(within(form).getByText('Your signature is drawn.')).toBeInTheDocument();
  await user.click(within(form).getByRole('radio', { name: 'Type my name to sign' }));
  await user.click(within(form).getByRole('radio', { name: 'Draw my signature' }));
  expect(within(form).getByText('Nothing is drawn yet.')).toBeInTheDocument();
});

test('a new price asks for a new yes: what she agreed to for the old one does not stay ticked', async () => {
  page(her(), {
    'POST /api/my/requests/1/question': [her({ quote: { ...MAYAS_QUOTE, id: 2 }, signing: signing({ quoteId: 2, text: 'A NEW AGREEMENT' }) })],
  });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Yes, go ahead' }));
  await user.click(screen.getByRole('checkbox', { name: 'I read the agreement, and I agree to it' }));
  await user.type(screen.getByRole('textbox', { name: 'Your question' }), 'Is the hub included?');
  await user.click(screen.getByRole('button', { name: 'Send my question' }));
  await waitFor(() => expect(screen.queryByRole('checkbox', { name: 'I read the agreement, and I agree to it', checked: true })).not.toBeInTheDocument());
});

test('a payment that fails signs nothing: the page says so, keeps her day, and she tries again', async () => {
  const sent: { paymentWorks: boolean; day: string }[] = [];
  const kept = her({ signing: signing({ keptDay: '2027-01-26', keptUntil: '2027-01-17T02:20:00Z' }) });
  page(her(), {
    'POST /api/my/requests/1/sign': (body: unknown) => {
      sent.push(body as (typeof sent)[number]);
      return sent.length === 1 ? answer(402, { message: "The payment didn't work, so nothing is signed. We keep Tuesday, January 26 for you for 24 hours." }) : [SIGNED];
    },
    'GET /api/my/requests': () => (sent.length === 0 ? [her()] : [kept]),
  });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Yes, go ahead' }));
  let form = screen.getByRole('form', { name: 'Yes, go ahead' });
  await user.click(within(form).getByRole('radio', { name: 'Tuesday, January 26' }));
  await user.click(within(form).getByRole('checkbox', { name: 'I read the agreement, and I agree to it' }));
  await user.click(within(form).getByRole('radio', { name: 'Type my name to sign' }));
  await user.type(within(form).getByLabelText(/Your full name/), 'Maya Okafor');
  await user.click(within(form).getByRole('button', { name: 'Try a payment that fails' }));
  expect(await within(form).findByRole('alert')).toHaveTextContent("The payment didn't work, so nothing is signed.");
  expect(sent[0]).toMatchObject({ paymentWorks: false, day: '2027-01-26' });

  // What she typed is still there, so trying again is one press.
  form = screen.getByRole('form', { name: 'Yes, go ahead' });
  expect(within(form).getByLabelText(/Your full name/)).toHaveValue('Maya Okafor');
  await user.click(within(form).getByRole('button', { name: 'Sign and pay $1,500' }));
  expect(await screen.findByText("Thank you. We'll see you on Tuesday, January 26.")).toBeInTheDocument();
  expect(sent[1]).toMatchObject({ paymentWorks: true, day: '2027-01-26' });
});

test('when she comes back after a failed payment, the form is open with the day we keep for her', async () => {
  page(her({ signing: signing({ keptDay: '2027-01-26', keptUntil: '2027-01-17T02:20:00Z' }) }));
  const form = await screen.findByRole('form', { name: 'Yes, go ahead' });
  expect(within(form).getAllByRole('status')[0]).toHaveTextContent(
    "Your last payment didn't work, so nothing is signed or ordered yet. We keep Tuesday, January 26 for you until Sat, Jan 16, 9:20 pm. You can try again now.",
  );
  expect(within(form).getByRole('radio', { name: 'Tuesday, January 26 (we keep it for you)' })).toBeChecked();
});

test('the street address is asked when we do not have it, and a visit that covers the first payment means nothing to pay', async () => {
  let sent: unknown;
  page(her({ signing: signing({ addressNeeded: true, payNowCents: 0 }) }), {
    'POST /api/my/requests/1/sign': (body: unknown) => {
      sent = body;
      return [SIGNED];
    },
  });
  const user = userEvent.setup();
  expect(await screen.findByText(/pay\s+nothing today/)).toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: 'Yes, go ahead' }));
  const form = screen.getByRole('form', { name: 'Yes, go ahead' });
  expect(within(form).getByText('The visit you paid for covers your first payment. You pay the rest only when everything works.')).toBeInTheDocument();
  expect(within(form).queryByRole('button', { name: 'Try a payment that fails' })).not.toBeInTheDocument();
  await user.click(within(form).getByRole('radio', { name: 'Monday, January 25' }));
  await user.click(within(form).getByRole('checkbox', { name: 'I read the agreement, and I agree to it' }));
  await user.click(within(form).getByRole('radio', { name: 'Type my name to sign' }));
  await user.type(within(form).getByLabelText(/Your full name/), 'Maya Okafor');
  await user.click(within(form).getByRole('button', { name: 'Sign my agreement' }));
  expect(within(form).getByRole('alert')).toHaveTextContent("Type the address of your home. We can't come without it.");
  await user.type(within(form).getByLabelText(/The street address of your home/), '12 Orchard Road');
  await user.click(within(form).getByRole('button', { name: 'Sign my agreement' }));
  await waitFor(() => expect(sent).toMatchObject({ address: '12 Orchard Road', day: '2027-01-25' }));
});

test('when she cannot sign right now, the page says why and offers no form', async () => {
  page(her({ signing: signing({ whyNot: 'This price is older than 30 days, so it can no longer be signed. We told our sales team, and they will send you a new one.' }) }));
  expect(await screen.findByText(/This price is older than 30 days, so it can no longer be signed\./)).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Yes, go ahead' })).not.toBeInTheDocument();
});

test('a day that somebody else just took is said in plain words, and "Not now" closes the form', async () => {
  page(her(), { 'POST /api/my/requests/1/sign': answer(409, { message: 'Someone has just taken this day. Please pick another one.' }) });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Yes, go ahead' }));
  const form = screen.getByRole('form', { name: 'Yes, go ahead' });
  await user.click(within(form).getByRole('radio', { name: 'Tuesday, January 26' }));
  await user.click(within(form).getByRole('checkbox', { name: 'I read the agreement, and I agree to it' }));
  await user.click(within(form).getByRole('radio', { name: 'Type my name to sign' }));
  await user.type(within(form).getByLabelText(/Your full name/), 'Maya Okafor');
  await user.click(within(form).getByRole('button', { name: 'Sign and pay $1,500' }));
  expect(await within(form).findByRole('alert')).toHaveTextContent('Someone has just taken this day. Please pick another one.');
  await user.click(within(form).getByRole('button', { name: 'Not now' }));
  expect(screen.queryByRole('form', { name: 'Yes, go ahead' })).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Yes, go ahead' })).toBeInTheDocument();
});

// ------------------------------------------------------------------ it costs too much

test('"It costs too much": she asks for fewer rooms, and the page says a new price is coming', async () => {
  let sent: unknown;
  page(her(), {
    'POST /api/my/requests/1/fewer-rooms': (body: unknown) => {
      sent = body;
      return [her({ askedForFewerRooms: true })];
    },
  });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'It costs too much' }));
  const form = screen.getByRole('form', { name: 'It costs too much' });
  expect(within(form).getByText(/Please don't enter real personal details/i)).toBeInTheDocument();
  await user.type(within(form).getByLabelText('Which rooms matter most to you?'), 'Only the kitchen and the living room');
  await user.click(within(form).getByRole('button', { name: 'Ask for a smaller price' }));
  expect(await screen.findByText(/You asked for a price with fewer rooms\. A sales specialist writes it/)).toBeInTheDocument();
  expect(sent).toEqual({ text: 'Only the kitchen and the living room' });
  expect(screen.queryByRole('button', { name: 'It costs too much' })).not.toBeInTheDocument();
  // The quote she has can still be signed.
  expect(screen.getByRole('button', { name: 'Yes, go ahead' })).toBeInTheDocument();
});

test('an empty "fewer rooms" is refused by the backend in plain words', async () => {
  page(her(), { 'POST /api/my/requests/1/fewer-rooms': answer(400, { message: 'Tell us which rooms matter most to you.' }) });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'It costs too much' }));
  await user.click(screen.getByRole('button', { name: 'Ask for a smaller price' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Tell us which rooms matter most to you.');
});

// ------------------------------------------------------------------ the keyboard keeps its place

test.each<[string, MyRequest, { heading: string } | { group: string }, string]>([
  ['Yes, go ahead', her(), { heading: 'Yes, go ahead' }, 'Not now'],
  ['It costs too much', her(), { heading: 'It costs too much' }, 'Not now'],
  ['No, thank you', her(), { heading: 'No, thank you' }, 'Not now'],
  ['Cancel my installation', SIGNED, { group: 'Cancel my installation' }, 'Keep my installation'],
])('"%s": the focus follows what opens, and comes back to the button', async (button, request, opens, close) => {
  page(request);
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: button }));
  const place = 'heading' in opens ? screen.getByRole('heading', { name: opens.heading }) : screen.getByRole('group', { name: opens.group });
  expect(place).toHaveFocus();
  await user.click(screen.getByRole('button', { name: close }));
  expect(screen.getByRole('button', { name: button })).toHaveFocus();
});

test('the focus follows "Are you sure?" and "Go back" before she says no', async () => {
  page(her());
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'No, thank you' }));
  await user.click(screen.getByRole('button', { name: 'Say no to this price' }));
  expect(screen.getByRole('group', { name: 'Are you sure?' })).toHaveFocus();
  await user.click(screen.getByRole('button', { name: 'Go back' }));
  expect(screen.getByRole('button', { name: 'Say no to this price' })).toHaveFocus();
});

test('after she asked for a smaller price the focus is on the note that says so', async () => {
  page(her(), { 'POST /api/my/requests/1/fewer-rooms': [her({ askedForFewerRooms: true })] });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'It costs too much' }));
  await user.click(screen.getByRole('button', { name: 'Ask for a smaller price' }));
  expect(await screen.findByText(/^You asked for a price with fewer rooms\./)).toHaveFocus();
});

test('after she cancelled, the focus is on her request: the part with the button is gone', async () => {
  page(SIGNED, { 'POST /api/my/requests/1/cancel': [her({ status: 'Closed', reason: 'cancelled', signing: null, signed: signed({ canCancel: false }) })] });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Cancel my installation' }));
  await user.click(screen.getByRole('button', { name: 'Yes, cancel my installation' }));
  expect(await screen.findByRole('heading', { name: 'Your cancelled installation' })).toBeInTheDocument();
  expect(screen.getByRole('heading', { level: 2, name: 'I want to automate my home' })).toHaveFocus();
});

// ------------------------------------------------------------------ signed and paid

test('"Signed and paid" shows her day, her agreement and receipt, and what happens next', async () => {
  page(SIGNED);
  expect(await screen.findByRole('heading', { name: 'Your installation' })).toBeInTheDocument();
  expect(screen.getByText('Your day').nextElementSibling).toHaveTextContent('Tuesday, January 26');
  expect(screen.getByText('You signed on').nextElementSibling).toHaveTextContent('Fri, Jan 15, 9:20 pm');
  expect(screen.getByText('You paid').nextElementSibling).toHaveTextContent('$1,500');
  expect(screen.getByRole('link', { name: 'Read and print your agreement' })).toHaveAttribute('href', '/portal/customer/agreement/1');
  expect(screen.getByRole('link', { name: 'Open your receipt' })).toHaveAttribute('href', '/portal/customer/receipt/1');
  expect(screen.getByRole('heading', { name: 'What happens next' })).toBeInTheDocument();
  expect(screen.getByText(/On Tuesday, January 26, our installers come to your home\./)).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Yes, go ahead' })).not.toBeInTheDocument();
});

test('"Cancel my installation" says honestly what she gets back, before she confirms', async () => {
  let sent: unknown;
  const cancelled = her({
    status: 'Closed',
    reason: 'cancelled',
    forYou: 'You cancelled your installation.',
    signing: null,
    signed: signed({ canCancel: false, refunds: [{ state: 'Approved', approvedCents: 150000, decidedWhy: null, paidAt: null }] }),
  });
  page(SIGNED, {
    'POST /api/my/requests/1/cancel': (body: unknown) => {
      sent = body;
      return [cancelled];
    },
  });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Cancel my installation' }));
  const sure = screen.getByRole('group', { name: 'Cancel my installation' });
  expect(sure).toHaveTextContent('Do you want to cancel your installation on Tuesday, January 26?');
  expect(sure).toHaveTextContent('You get back the $1,500 you paid when you signed. That is true until Sunday, January 24.');
  expect(sent).toBeUndefined();

  // She can still change her mind.
  await user.click(within(sure).getByRole('button', { name: 'Keep my installation' }));
  expect(screen.queryByRole('group', { name: 'Cancel my installation' })).not.toBeInTheDocument();

  await user.click(screen.getByRole('button', { name: 'Cancel my installation' }));
  await user.dblClick(screen.getByRole('button', { name: 'Yes, cancel my installation' }));
  expect(await screen.findByRole('heading', { name: 'Your cancelled installation' })).toBeInTheDocument();
  expect(sent).toEqual({ fullRefund: true });
  expect(screen.getByText("You get back $1,500. Our Finance team pays it, and we email you when it's done.")).toBeInTheDocument();
  expect(screen.getByText('The day was').nextElementSibling).toHaveTextContent('Tuesday, January 26');
  expect(screen.queryByRole('button', { name: 'Cancel my installation' })).not.toBeInTheDocument();
  expect(screen.queryByRole('heading', { name: 'What happens next' })).not.toBeInTheDocument();
});

test('a late cancellation says that the customer support manager decides, and a refusal is shown', async () => {
  page(her({ status: 'Signed and paid', signing: null, signed: signed({ fullRefund: false }) }), {
    'POST /api/my/requests/1/cancel': answer(409, { message: 'What you get back has changed since this page opened. Please read it again.' }),
  });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Cancel my installation' }));
  const sure = screen.getByRole('group', { name: 'Cancel my installation' });
  expect(sure).toHaveTextContent('Your installation is less than two working days away.');
  expect(sure).toHaveTextContent('It may be less than the $1,500 you paid, or nothing.');
  await user.click(within(sure).getByRole('button', { name: 'Yes, cancel my installation' }));
  expect(await within(sure).findByRole('alert')).toHaveTextContent('What you get back has changed since this page opened. Please read it again.');
});

test('after cancelling, each outcome of the refund has its own sentence', async () => {
  const closed = (refunds: Signed['refunds'], paidCents = 150000) =>
    her({ status: 'Closed', reason: 'cancelled', signing: null, signed: signed({ canCancel: false, paidCents, refunds }) });

  const shows = (request: MyRequest) => {
    backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [request] });
    return open('/portal/customer');
  };

  const waiting = shows(closed([{ state: 'Waiting', approvedCents: null, decidedWhy: null, paidAt: null }]));
  expect(await screen.findByText('Our customer support manager is deciding what you get back. We email you the decision, with the reason.')).toBeInTheDocument();
  waiting.unmount();

  const refused = shows(closed([{ state: 'Refused', approvedCents: null, decidedWhy: 'The smart devices were already at your door.', paidAt: null }]));
  expect(await screen.findByText("We can't pay anything back. Our reason: The smart devices were already at your door.")).toBeInTheDocument();
  refused.unmount();

  const paid = shows(closed([{ state: 'Approved', approvedCents: 100000, decidedWhy: 'We keep what the smart devices cost to send back.', paidAt: '2027-01-26T15:00:00Z' }]));
  expect(await screen.findByText('We paid back $1,000 on Tue, Jan 26, 10:00 am. Our reason: We keep what the smart devices cost to send back.')).toBeInTheDocument();
  paid.unmount();

  shows(closed([], 0));
  expect(await screen.findByText('You paid nothing when you signed, so there is nothing to pay back.')).toBeInTheDocument();
  expect(screen.getByText('You paid').nextElementSibling).toHaveTextContent('Nothing yet');
});

// ------------------------------------------------------------------ the agreement and the receipt

test('her signed agreement opens as a page to read and print, with the name she typed', async () => {
  const print = vi.fn();
  vi.stubGlobal('print', print);
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests/1/agreement': {
      requestId: 1,
      customer: 'Maya Okafor',
      termsVersion: 1,
      text: AGREEMENT,
      signedName: 'Maya Okafor',
      signatureImage: null,
      signedAt: '2027-01-16T02:20:00Z',
    },
  });
  const user = userEvent.setup();
  open('/portal/customer/agreement/1');
  expect(await screen.findByRole('heading', { level: 1, name: 'Your agreement' })).toBeInTheDocument();
  const paper = await screen.findByRole('region', { name: 'The agreement you signed' });
  expect(within(paper).getByRole('heading', { level: 3, name: 'The terms' })).toBeInTheDocument();
  expect(within(paper).getByText('What it costs: $3,000.')).toBeInTheDocument();
  expect(within(paper).getByText(/Signed by Maya Okafor on Friday, January 15, 2027.*, by typing their name\./)).toBeInTheDocument();
  expect(screen.getByText(/This is the agreement exactly as you signed it\./)).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Back to your page' })).toHaveAttribute('href', '/portal/customer');
  expect(screen.getByRole('link', { name: 'Open your receipt' })).toHaveAttribute('href', '/portal/customer/receipt/1');
  await user.click(screen.getByRole('button', { name: 'Print this page' }));
  expect(print).toHaveBeenCalledTimes(1);
});

test('a drawn signature is shown as a picture, and an agreement that is not hers is not found', async () => {
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests/1/agreement': {
      requestId: 1,
      customer: 'Maya Okafor',
      termsVersion: 1,
      text: AGREEMENT,
      signedName: null,
      signatureImage: 'data:image/png;base64,AAAA',
      signedAt: '2027-01-16T02:20:00Z',
    },
  });
  const mine = open('/portal/customer/agreement/1');
  expect(await screen.findByRole('img', { name: 'Your drawn signature' })).toHaveAttribute('src', 'data:image/png;base64,AAAA');
  mine.unmount();

  open('/portal/customer/agreement/2');
  expect(await screen.findByRole('alert')).toBeInTheDocument();
  expect(screen.queryByRole('region', { name: 'The agreement you signed' })).not.toBeInTheDocument();
});

test('her receipt lists what she paid and what we paid back, and says that the money is pretend', async () => {
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests/1/receipt': {
      requestId: 1,
      customer: 'Maya Okafor',
      paid: [{ what: 'First payment', amountCents: 150000, at: '2027-01-16T02:20:00Z' }],
      paidBack: [{ what: 'Refund', amountCents: 150000, at: '2027-01-19T15:00:00Z' }],
    },
  });
  open('/portal/customer/receipt/1');
  expect(await screen.findByRole('heading', { level: 1, name: 'Your receipt' })).toBeInTheDocument();
  const table = await screen.findByRole('table', { name: 'What you paid' });
  const rows = within(table).getAllByRole('row');
  expect(rows[1]).toHaveTextContent('First paymentFri, Jan 15, 9:20 pm$1,500');
  expect(rows[2]).toHaveTextContent('Refund: we paid this back to youTue, Jan 19, 10:00 am−$1,500');
  expect(rows[3]).toHaveTextContent('You paid, after what we paid back$0');
  expect(screen.getByText(/No money moved, and this is not a real receipt\./)).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Open your agreement' })).toHaveAttribute('href', '/portal/customer/agreement/1');
});

test('a page of her portal that does not exist says so', async () => {
  backend(MAYA_SIGNED_IN, HER_PORTAL);
  open('/portal/customer/agreement');
  expect(await screen.findByRole('heading', { name: "This page doesn't exist" })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Go to your page' })).toHaveAttribute('href', '/portal/customer');
});

// ------------------------------------------------------------------ the thank-you email, and her own words

test('the thank-you email links to her signed agreement and her receipt', async () => {
  page(SIGNED, {
    'GET /api/my/emails': [
      {
        id: 9,
        requestId: 1,
        kind: 'signed',
        address: 'maya.okafor@example.com',
        subject: "Thank you, Maya. We'll see you on Tuesday, January 26.",
        body: 'Your agreement is signed, and we have your first payment of $1,500.',
        link: null,
        sentAt: '2027-01-16T02:20:00Z',
      },
    ],
  });
  await openTab('Emails');
  const email = foldOf("Thank you, Maya. We'll see you on Tuesday, January 26.");
  expect(email).toHaveAttribute('open');
  expect(within(email).getByRole('link', { name: 'Your signed agreement' })).toHaveAttribute('href', '/portal/customer/agreement/1');
  expect(within(email).getByRole('link', { name: 'Your receipt' })).toHaveAttribute('href', '/portal/customer/receipt/1');
});

test('her own page talks to her: the labels say "you", and our notes stay as they were written', async () => {
  page(
    her({
      status: 'Waiting for photos',
      quote: null,
      signing: null,
      requirements: {
        ownsOrRents: 'Owns',
        address: null,
        ownWords: 'Switch everything on and off from a phone app, with smart plugs in the outlets she has',
        whatElse: 'Lights that go off by themselves',
        plugsOff: 'The iron',
        neverOff: 'The fridge',
        kind: 'A single-family home',
        roomsInside: ['Kitchen'],
        outside: [],
        counts: 'Maya will count them',
        firstCheck: 'Customer',
        heardFrom: 'Billboard',
        wants: [{ what: 'Lights off', howToTry: 'Leave each room' }],
        confirmedBy: 'Priya Raman',
        confirmedAt: '2027-01-14T17:30:00Z',
      },
    }),
  );
  expect(await screen.findByText('What you asked for')).toBeInTheDocument();
  expect(screen.getByText(/These are our notes from the call, in the words of the person who wrote them/)).toBeInTheDocument();
  expect(screen.getByText('What you asked for').nextElementSibling).toHaveTextContent('with smart plugs in the outlets she has');
  expect(screen.getByText('What else you asked for')).toBeInTheDocument();
  expect(screen.getByText('Your street address').nextElementSibling).toHaveTextContent('Not given yet. We ask you when you sign.');
  expect(screen.getByText('Your rooms inside')).toBeInTheDocument();
  expect(screen.getByText('Who checks your home first').nextElementSibling).toHaveTextContent('You, with our guide');
  expect(screen.getByText('What you asked for, and how you try it at the end')).toBeInTheDocument();
  expect(screen.queryByText('What do they want?')).not.toBeInTheDocument();
});

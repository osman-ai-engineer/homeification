import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { MyRequest, MyTesting } from '../shared/api';
import { piece } from '../shared/step-six-fixtures';
import { DONE, LINES, myTesting, OPEN, PAID, PLANNED, SIGNED, THURSDAY, TUESDAY } from '../shared/step-seven-fixtures';
import { answer, backend, foldOf, MAYA_SIGNED_IN, open, openFold, openTab, pretendBrowser } from '../shared/test-backend';

// Step 7 of the journey on the customer's own page: the list with Yes and No, the fix, the
// signature with the last payment, and the finished home with its free help and its warranty.

const HER_PORTAL = { 'GET /api/portals/customer': { key: 'customer', name: 'Your home', ledBy: null, teams: [] } };
const PIECES = [piece(), piece({ id: 2, roomId: 8, room: 'Kitchen', pieceKey: 'bulb', piece: 'Smart bulbs', howMany: 5, controls: 'The lights' })];

function her(status: string, testing: Partial<MyTesting> = {}, more: Partial<MyRequest> = {}): MyRequest {
  return {
    id: 1,
    picked: 'I want to automate my home',
    arrived: '2027-01-13T00:42:00Z',
    zipCode: '17011',
    status,
    reason: null,
    forYou: "Everything is installed. Now it's your turn: try the things on your list this evening.",
    callAt: null,
    callWords: null,
    asksForATime: false,
    yourAnswer: null,
    requirements: null,
    homeCheck: null,
    visit: null,
    quote: null,
    yourQuestion: null,
    signed: { day: '2027-01-26', signedAt: '2027-01-16T02:20:00Z', paidCents: 150000, canCancel: false, fullRefund: false, freeUntil: '2027-01-21', refunds: [] },
    installing: {
      day: '2027-01-26', mayMove: false, moveWhy: null, moneyBack: false, days: [], whoComes: [], orderedAt: '2027-01-18T14:00:00Z',
      arrivedAt: '2027-01-21T19:00:00Z', order: [], extras: [], pieces: PIECES, toTry: [], lastPaymentCents: 150000,
    },
    testing: myTesting(testing),
    ...more,
  };
}

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

test('"Testing": every line needs Yes or No, a No needs her own words, and the list is sent once', async () => {
  const sent = vi.fn(() => [her('Something to fix', { rounds: [TUESDAY], nextRound: 2, canAnswer: false, fixes: [] })]);
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests': [her('Testing')],
    'POST /api/my/requests/1/test-list': sent,
    'GET /api/my/emails': [{ id: 9, requestId: 1, kind: 'test-list', address: 'maya.okafor@example.com', subject: 'Everything is installed. Try these this evening', body: 'Hi Maya. Everything is installed.', link: null, sentAt: '2027-01-26T20:00:00Z' }],
  });
  open('/portal/customer');
  const user = userEvent.setup();
  const list = await screen.findByRole('region', { name: 'Try these this evening' });
  expect(list).toHaveTextContent('You pay the second half only once you have tried everything, and it works.');
  expect(within(list).getAllByRole('group').map((group) => group.querySelector('legend')?.textContent)).toEqual([
    '1. Switch things on and off from her phone',
    '2. Lights off when nobody is in the room',
    '3. The fridge and the Wi-Fi router never go off',
  ]);
  expect(list).toHaveTextContent('To try it: Leave each room, and wait ten minutes');
  // Nothing asks her to sign or to pay.
  expect(screen.queryByRole('form', { name: 'Sign your list and pay' })).not.toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /pay/i })).not.toBeInTheDocument();
  await openTab('Emails');
  expect(within(foldOf('Everything is installed. Try these this evening')).getByText('Your list is under "Your home".')).toBeVisible();
  await openTab('Your home');
  // What we installed is one closed line under the list, and opens on click.
  expect(foldOf('What we installed, room by room')).not.toHaveAttribute('open');
  await openFold('What we installed, room by room');
  expect(within(screen.getByRole('table', { name: 'What we installed, room by room' })).getAllByRole('row')[2]).toHaveTextContent('KitchenSmart bulbs5The lights');

  await user.click(within(list).getByRole('button', { name: 'Send my list' }));
  expect(within(list).getByRole('alert')).toHaveTextContent('Choose Yes or No for every line. This one has no answer yet: "Switch things on and off from her phone".');
  const groups = within(list).getAllByRole('group');
  await user.click(within(groups[0]).getByRole('radio', { name: 'Yes, it works' }));
  await user.click(within(groups[1]).getByRole('radio', { name: "No, it doesn't" }));
  await user.click(within(groups[2]).getByRole('radio', { name: 'Yes, it works' }));
  await user.click(within(list).getByRole('button', { name: 'Send my list' }));
  expect(within(list).getByRole('alert')).toHaveTextContent('Tell us in your own words what doesn\'t work: "Lights off when nobody is in the room".');
  expect(sent).not.toHaveBeenCalled();

  await user.type(within(groups[1]).getByRole('textbox', { name: /What doesn't work/ }), "Not in one of the kids' rooms.");
  await user.dblClick(within(list).getByRole('button', { name: 'Send my list' }));
  await waitFor(() => expect(sent).toHaveBeenCalledTimes(1));
  expect(sent).toHaveBeenCalledWith({
    round: 1,
    answers: [
      { wantId: 1, works: true, comment: null },
      { wantId: 2, works: false, comment: "Not in one of the kids' rooms." },
      { wantId: 3, works: true, comment: null },
    ],
  });
  expect(await screen.findByRole('region', { name: 'We come back and fix it' })).toBeInTheDocument();
});

test('"Something to fix": she reads what she told us and when we come back, and nothing asks her to pay', async () => {
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [her('Something to fix', { rounds: [TUESDAY], nextRound: 2, canAnswer: false, fixes: [PLANNED] })] });
  const planned = open('/portal/customer');
  const fixing = await screen.findByRole('region', { name: 'We come back and fix it' });
  expect(fixing).toHaveTextContent('Lights off when nobody is in the room: "Not in one of the kids\' rooms."');
  expect(within(fixing).getByRole('list', { name: 'When we come back' })).toHaveTextContent('Dana Brooks comes back on Thursday, January 28, at 5:30 pm.');
  expect(fixing).toHaveTextContent("The fix costs you nothing. You don't pay until you have tried everything again, and it works.");
  expect(screen.queryByRole('button', { name: /pay|Send my list/i })).not.toBeInTheDocument();
  // Her answers are kept, round by round.
  const rows = within(screen.getByRole('table', { name: 'Your answers so far' })).getAllByRole('row');
  expect(rows[0]).toHaveTextContent('What you asked forWhat you tryTue, Jan 26, 10:00 pm');
  expect(rows[2]).toHaveTextContent('Lights off when nobody is in the roomLeave each room, and wait ten minutesNo: "Not in one of the kids\' rooms."');
  planned.unmount();

  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [her('Something to fix', { rounds: [TUESDAY], nextRound: 2, canAnswer: false, fixes: [{ ...PLANNED, day: null, time: null, whoGoes: null, whoGoesId: null }] })] });
  open('/portal/customer');
  expect(await screen.findByText('Our installation specialist calls you, and you agree on a time together.')).toBeInTheDocument();
});

test('"Testing" again: she reads what we did, and answers the list a second time', async () => {
  const sent = vi.fn(() => [her('Testing', { rounds: [TUESDAY, THURSDAY], nextRound: 3, canSign: true, fixes: [DONE] })]);
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests': [her('Testing', { rounds: [TUESDAY], nextRound: 2, fixes: [DONE] })],
    'POST /api/my/requests/1/test-list': sent,
  });
  open('/portal/customer');
  const user = userEvent.setup();
  const list = await screen.findByRole('region', { name: 'Try your list again' });
  expect(within(list).getByRole('list', { name: 'What we fixed' })).toHaveTextContent('Fixed: Put the sensor on another wall, away from the curtain.');
  expect(list).toHaveTextContent('It cost you nothing.');
  for (const group of within(list).getAllByRole('group')) await user.click(within(group).getByRole('radio', { name: 'Yes, it works' }));
  await user.click(within(list).getByRole('button', { name: 'Send my list' }));
  await waitFor(() => expect(sent).toHaveBeenCalledWith({ round: 2, answers: LINES.map((line) => ({ wantId: line.wantId, works: true, comment: null })) }));
  expect(await screen.findByRole('form', { name: 'Sign your list and pay' })).toBeInTheDocument();
});

test('the check: with every answer Yes she signs and pays the last payment, once', async () => {
  const signed = vi.fn(() => [her('Finished', { rounds: [TUESDAY, THURSDAY], nextRound: 3, canAnswer: false, fixes: [DONE], signed: SIGNED, money: PAID })]);
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests': [her('Testing', { rounds: [TUESDAY, THURSDAY], nextRound: 3, canSign: true, fixes: [DONE] })],
    'POST /api/my/requests/1/sign-test-list': signed,
  });
  open('/portal/customer');
  const user = userEvent.setup();
  const form = await screen.findByRole('form', { name: 'Sign your list and pay' });
  expect(screen.getByRole('region', { name: 'Everything works' })).toHaveTextContent('Every answer on your list is Yes.');
  expect(form).toHaveTextContent('Your 30 days of free help and your 12-month warranty start the moment you sign.');
  expect(form).toHaveTextContent('This is a pretend payment.');
  await user.click(within(form).getByRole('button', { name: 'Sign and pay $1,500' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Sign your list: draw your signature, or type your name.');
  expect(signed).not.toHaveBeenCalled();
  await user.click(within(form).getByRole('radio', { name: /Type my name/ }));
  await user.type(within(form).getByRole('textbox', { name: /name/i }), 'Maya Okafor');
  await user.dblClick(within(form).getByRole('button', { name: 'Sign and pay $1,500' }));
  await waitFor(() => expect(signed).toHaveBeenCalledTimes(1));
  expect(signed).toHaveBeenCalledWith({ round: 2, typedName: 'Maya Okafor', drawn: null, paymentWorks: true });

  const finished = await screen.findByRole('region', { name: 'Your home is finished' });
  expect(finished).toHaveTextContent('Free help untilFebruary 27, 2027');
  expect(finished).toHaveTextContent('Warranty untilJanuary 28, 2028');
  expect(finished).toHaveTextContent('Your last payment$1,500, paid');
  expect(within(finished).getByRole('link', { name: 'Read and print your signed list' })).toHaveAttribute('href', '/portal/customer/list/1');
  expect(within(screen.getByRole('table', { name: 'What is in your home, room by room' })).getAllByRole('row')[1]).toHaveTextContent('Living roomHub1Every smart device in the home');
  expect(screen.queryByRole('group', { name: 'Your last payment is open' })).not.toBeInTheDocument();
  // After the warranty a repair is a new quote, so she can still ask for something new.
  expect(screen.getByText('I want something new')).toBeInTheDocument();
});

test('a refused signature is said in its own words, and a line we took out needs no answer', async () => {
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests': [her('Testing', { lines: [LINES[0], { ...LINES[1], takenOut: true }, LINES[2]], rounds: [TUESDAY], nextRound: 2, canSign: true })],
    'POST /api/my/requests/1/sign-test-list': answer(400, { message: 'Type your own name to sign: Maya Okafor. Or draw your signature.' }),
  });
  open('/portal/customer');
  const user = userEvent.setup();
  const form = await screen.findByRole('form', { name: 'Sign your list and pay' });
  await user.click(within(form).getByRole('radio', { name: /Type my name/ }));
  await user.type(within(form).getByRole('textbox', { name: /name/i }), 'Jordan Lee');
  await user.click(within(form).getByRole('button', { name: 'Sign and pay $1,500' }));
  expect(await within(form).findByRole('alert')).toHaveTextContent('Type your own name to sign: Maya Okafor. Or draw your signature.');
  // She may still answer again: the line we took out is not asked.
  await user.click(screen.getByText("Something doesn't work after all?"));
  const again = screen.getByRole('form', { name: 'Your list' });
  expect(within(again).getAllByRole('group')).toHaveLength(2);
  expect(again).toHaveTextContent("We couldn't make this work, so we took it out. You don't pay for it, and it needs no answer.");
});

test('a last payment that fails leaves the home finished, and she pays it later, also in parts', async () => {
  const finished = (testing: Partial<MyTesting>) => her('Finished', { rounds: [THURSDAY], nextRound: 2, canAnswer: false, signed: SIGNED, ...testing });
  const paid = vi.fn(() => [finished({ money: PAID })]);
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [finished({ money: OPEN })], 'POST /api/my/requests/1/last-payment': paid });
  const whole = open('/portal/customer');
  const user = userEvent.setup();
  const openPayment = await screen.findByRole('group', { name: 'Your last payment is open' });
  expect(openPayment).toHaveTextContent("Your payment didn't work, so $1,500 is still open. Your list is signed, and your free help and your warranty go on.");
  expect(screen.getByRole('region', { name: 'Your home is finished' })).toHaveTextContent('Your last payment$1,500, still open Open');
  await user.dblClick(within(openPayment).getByRole('button', { name: 'Pay $1,500' }));
  await waitFor(() => expect(paid).toHaveBeenCalledTimes(1));
  expect(paid).toHaveBeenCalledWith({ openCents: 150000, paymentWorks: true });
  await waitFor(() => expect(screen.queryByRole('group', { name: 'Your last payment is open' })).not.toBeInTheDocument());
  whole.unmount();

  const plan = {
    wholeCents: 150000, agreedBy: 'Amara Nwosu', agreedAt: '2027-02-27T15:00:00Z',
    parts: [
      { position: 1, dueDay: '2027-03-01', amountCents: 50000, paidAt: '2027-03-01T15:00:00Z' },
      { position: 2, dueDay: '2027-04-01', amountCents: 50000, paidAt: null },
      { position: 3, dueDay: '2027-05-01', amountCents: 50000, paidAt: null },
    ],
  };
  const refused = vi.fn(() => answer(409, { message: 'That payment did not work. Nothing was paid.' }));
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests': [finished({ money: { lastPaymentCents: 150000, paidCents: 50000, openCents: 100000, nextCents: 50000, plan } })],
    'POST /api/my/requests/1/last-payment': refused,
  });
  open('/portal/customer');
  const parts = await screen.findByRole('group', { name: 'Your last payment is open' });
  expect(within(within(parts).getByRole('table', { name: 'Your parts' })).getAllByRole('row').slice(1).map((row) => row.textContent)).toEqual([
    'Part 1March 1, 2027$500Paid on Mon, Mar 1, 10:00 am',
    'Part 2April 1, 2027$500Not yet',
    'Part 3May 1, 2027$500Not yet',
  ]);
  expect(screen.getByRole('region', { name: 'Your home is finished' })).toHaveTextContent('$1,500: $500 paid, $1,000 open');
  await user.click(within(parts).getByRole('button', { name: 'Try a payment that fails' }));
  await waitFor(() => expect(refused).toHaveBeenCalledWith({ openCents: 100000, paymentWorks: false }));
  expect(await within(parts).findByRole('alert')).toHaveTextContent('That payment did not work. Nothing was paid.');
  expect(within(parts).getByRole('button', { name: 'Pay the next part: $500' })).toBeEnabled();
});

test('paying one part rests the button, so a second click does not pay the next part too', async () => {
  const plan = (paidParts: number) => ({
    wholeCents: 150000, agreedBy: 'Amara Nwosu', agreedAt: '2027-02-27T15:00:00Z',
    parts: [1, 2, 3].map((position) => ({ position, dueDay: `2027-0${position + 2}-01`, amountCents: 50000, paidAt: position <= paidParts ? '2027-03-01T15:00:00Z' : null })),
  });
  const after = (paidParts: number) =>
    her('Finished', {
      rounds: [THURSDAY], nextRound: 2, canAnswer: false, signed: SIGNED,
      money: { lastPaymentCents: 150000, paidCents: paidParts * 50000, openCents: 150000 - paidParts * 50000, nextCents: 50000, plan: plan(paidParts) },
    });
  let paid = 0;
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [after(0)], 'POST /api/my/requests/1/last-payment': () => [after(++paid)] });
  open('/portal/customer');
  const user = userEvent.setup();
  const button = await screen.findByRole('button', { name: 'Pay the next part: $500' });
  await user.click(button);
  await waitFor(() => expect(screen.getByRole('table', { name: 'Your parts' })).toHaveTextContent(/Part 1.*Paid on/));
  await user.click(button);
  expect(button).toBeDisabled();
  expect(paid).toBe(1);
});

test('"I want something new" is a new request, and does not hold up this one', async () => {
  const asked = vi.fn(() => [her('Testing', { askedForSomethingNew: true })]);
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [her('Testing')], 'POST /api/my/requests/1/something-new': asked });
  open('/portal/customer');
  const user = userEvent.setup();
  await user.click(await screen.findByText('I want something new'));
  const form = screen.getByRole('form', { name: 'I want something new' });
  await user.click(within(form).getByRole('button', { name: 'Ask for a new price' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Tell us what you would like to add.');
  await user.type(within(form).getByRole('textbox', { name: 'What would you like to add?' }), 'The garden shed too.');
  await user.click(within(form).getByRole('button', { name: 'Ask for a new price' }));
  await waitFor(() => expect(asked).toHaveBeenCalledWith({ text: 'The garden shed too.' }));
  expect(await screen.findByText(/You asked for something new\. It is a new request on this page, with its own price\./)).toBeInTheDocument();
  // Her list is still there to answer.
  expect(screen.getByRole('form', { name: 'Your list' })).toBeInTheDocument();
});

test('her signed list is a page to read and print, and one that is not hers says so', async () => {
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests/1/test-list': { requestId: 1, customer: 'Maya Okafor', address: '123 Example Street, 17011', lines: LINES, rounds: [TUESDAY, THURSDAY], signed: SIGNED },
    'GET /api/my/requests/2/test-list': answer(404, { message: 'There is no signed list here.' }),
  });
  const hers = open('/portal/customer/list/1');
  const paper = await screen.findByRole('region', { name: 'The list you signed' });
  expect(paper).toHaveTextContent('The test list of Maya Okafor, request 1');
  const rows = within(within(paper).getByRole('table', { name: 'Your list, with every answer' })).getAllByRole('row');
  expect(rows[0]).toHaveTextContent('What you asked forWhat you tryTue, Jan 26, 10:00 pmThu, Jan 28, 9:20 pm');
  expect(rows[2]).toHaveTextContent('No: "Not in one of the kids\' rooms."Yes');
  expect(paper).toHaveTextContent('Signed by Maya Okafor on Thursday, January 28, 2027, 9:30 pm, by typing their name.');
  expect(paper).toHaveTextContent('Warranty untilJanuary 28, 2028');
  expect(screen.getByRole('button', { name: 'Print this page' })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Open your receipt' })).toHaveAttribute('href', '/portal/customer/receipt/1');
  hers.unmount();

  open('/portal/customer/list/2');
  expect(await screen.findByRole('alert')).toHaveTextContent('There is no signed list here.');
});

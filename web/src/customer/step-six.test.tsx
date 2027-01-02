import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { MyInstalling, MyRequest } from '../shared/api';
import { ALL_HERE, BIRCH_COMES, DANA_COMES, extra, MAYAS_ORDER } from '../shared/step-six-fixtures';
import { answer, backend, foldOf, MAYA_SIGNED_IN, open, openTab, pretendBrowser } from '../shared/test-backend';

// Step 6 of the journey on the customer's own page: who is coming, what has arrived, a new day when
// we ask for one, extras to say yes or no to, and at the end the list of things to try.

const HER_PORTAL = { 'GET /api/portals/customer': { key: 'customer', name: 'Your home', ledBy: null, teams: [] } };

function installing(more: Partial<MyInstalling> = {}): MyInstalling {
  return {
    day: '2027-01-26',
    mayMove: false,
    moveWhy: null,
    moneyBack: false,
    days: [],
    whoComes: [],
    orderedAt: '2027-01-18T14:00:00Z',
    arrivedAt: null,
    order: MAYAS_ORDER,
    extras: [],
    pieces: [],
    toTry: [],
    lastPaymentCents: 150000,
    ...more,
  };
}

function her(status: string, mine: Partial<MyInstalling> = {}, more: Partial<MyRequest> = {}): MyRequest {
  return {
    id: 1,
    picked: 'I want to automate my home',
    arrived: '2027-01-13T00:42:00Z',
    zipCode: '17011',
    status,
    reason: null,
    forYou: 'We are getting your installation ready.',
    callAt: null,
    callWords: null,
    asksForATime: false,
    yourAnswer: null,
    requirements: null,
    homeCheck: null,
    visit: null,
    quote: null,
    yourQuestion: null,
    signed: { day: '2027-01-26', signedAt: '2027-01-16T02:20:00Z', paidCents: 150000, canCancel: true, fullRefund: true, freeUntil: '2027-01-21', refunds: [] },
    installing: installing(mine),
    ...more,
  };
}

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

test('"Ordered": she sees her smart devices and what has arrived, and that the team is still to choose', async () => {
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [her('Ordered', { order: MAYAS_ORDER.map((line) => ({ ...line, arrived: line.pieceKey === 'bulb' ? 40 : 0 })) })] });
  open('/portal/customer');
  expect(await screen.findByRole('heading', { level: 3, name: 'Who is coming' })).toBeInTheDocument();
  expect(screen.getByText('We choose two of our installers for your day. The day before, we tell you here, and by email, who is coming.')).toBeInTheDocument();
  expect(screen.getByText('We ordered your smart devices on Mon, Jan 18, 9:00 am. We tick them off here as they arrive.')).toBeInTheDocument();
  const rows = within(screen.getByRole('table', { name: 'Your smart devices, and what has arrived' })).getAllByRole('row');
  expect(rows[1]).toHaveTextContent('Smart plugs, inside200 20 to come');
  expect(rows[3]).toHaveTextContent('Smart bulbs4040 All here');
  expect(rows[5]).toHaveTextContent('Switch covers with a button120 12 to come');
  // She can still cancel, and nothing asks her for a new day.
  expect(screen.getByRole('button', { name: 'Cancel my installation' })).toBeInTheDocument();
  expect(screen.queryByRole('form', { name: 'Pick a new day' })).not.toBeInTheDocument();
});

test('"Signed and paid": nothing is ordered yet, and the page says what happens next', async () => {
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [her('Signed and paid', { orderedAt: null, order: [] })] });
  open('/portal/customer');
  expect(await screen.findByText("We are about to order your smart devices. You don't need to do anything.")).toBeInTheDocument();
  expect(screen.getByRole('heading', { level: 3, name: 'What happens next' })).toBeInTheDocument();
});

test('"Ready to install": everything arrived, and she sees who is coming as drawings', async () => {
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests': [her('Ready to install', { whoComes: [DANA_COMES, BIRCH_COMES], arrivedAt: '2027-01-21T19:00:00Z', order: ALL_HERE })],
    'GET /api/my/emails': [
      { id: 7, requestId: 1, kind: 'who-is-coming', address: 'maya.okafor@example.com', subject: "We'll be with you tomorrow", body: "Hi Maya. Dana and one more team member will be with you tomorrow, between 9 and 9:30 am. This is Dana's picture, so you know who is at your door.", link: '/portal/customer', sentAt: '2027-01-25T14:00:00Z', picture: { name: 'Dana Brooks', avatar: '2:3:4' } },
    ],
  });
  open('/portal/customer');
  expect(await screen.findByText('On Tuesday, January 26, between 9 and 9:30 am, these two come to your home.')).toBeInTheDocument();
  expect(screen.getByRole('img', { name: 'A drawing of Dana Brooks' })).toBeInTheDocument();
  expect(screen.getByRole('img', { name: 'A drawing of Birch Dunmore' })).toBeInTheDocument();
  expect(screen.getByText('The pictures are drawings, not photos. Our installers never ask for your password.')).toBeInTheDocument();
  expect(screen.getByRole('status')).toHaveTextContent('Everything has arrived, on Thu, Jan 21, 2:00 pm.');
  // The email of the day before, with Dana's drawn picture.
  await openTab('Emails');
  const email = foldOf("We'll be with you tomorrow");
  expect(email).toHaveAttribute('open');
  expect(within(email).getByRole('img', { name: 'A drawing of Dana Brooks' })).toBeInTheDocument();
  expect(email).toHaveTextContent('Dana and one more team member will be with you tomorrow, between 9 and 9:30 am.');
  expect(email).toHaveTextContent('Dana Brooks. A drawing, not a photo.');
});

test('when the order is late she picks a new day for free', async () => {
  const late = { mayMove: true, moveWhy: 'The order is late: the 12 sensors', days: ['2027-01-27', '2027-01-28', '2027-01-29'] };
  const moved = vi.fn(() => [her('Ordered', { day: '2027-01-28' }, { signed: { day: '2027-01-28', signedAt: '2027-01-16T02:20:00Z', paidCents: 150000, canCancel: true, fullRefund: true, freeUntil: '2027-01-25', refunds: [] } })]);
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [her('Ordered', late)], 'POST /api/my/requests/1/new-day': moved });
  open('/portal/customer');
  const form = await screen.findByRole('form', { name: 'Pick a new day' });
  expect(form).toHaveTextContent("The order is late: the 12 sensors. We can't install on Tuesday, January 26. We're sorry.");
  expect(form).toHaveTextContent('Moving your installation costs you nothing.');
  // The day we can't keep is marked, and nobody is announced for it.
  expect(screen.getByText('Pick a new day', { selector: '.tag' })).toBeInTheDocument();
  expect(screen.queryByRole('heading', { name: 'Who is coming' })).not.toBeInTheDocument();
  expect(form).not.toHaveTextContent('you get back everything you paid');

  const user = userEvent.setup();
  await user.click(within(form).getByRole('button', { name: 'Move my installation to this day' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Pick a day for your installation.');
  expect(moved).not.toHaveBeenCalled();
  await user.click(within(form).getByRole('radio', { name: 'Thursday, January 28' }));
  await user.dblClick(within(form).getByRole('button', { name: 'Move my installation to this day' }));

  await waitFor(() => expect(moved).toHaveBeenCalledTimes(1));
  expect(moved).toHaveBeenCalledWith({ day: '2027-01-28' });
  await waitFor(() => expect(screen.queryByRole('form', { name: 'Pick a new day' })).not.toBeInTheDocument());
  expect(screen.getByText('Thursday, January 28')).toBeInTheDocument();
});

test('when nobody of ours is free she picks a new day, or cancels and gets everything back', async () => {
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests': [
      her('Ready to install', { mayMove: true, moneyBack: true, moveWhy: 'Nobody of our installation team is free on Tuesday, January 26', days: ['2027-01-27'], arrivedAt: '2027-01-21T19:00:00Z', order: ALL_HERE }),
    ],
    'POST /api/my/requests/1/new-day': answer(400, { message: "We can't come on that day. Please pick one of the days on the list." }),
  });
  open('/portal/customer');
  const form = await screen.findByRole('form', { name: 'Pick a new day' });
  expect(form).toHaveTextContent("If no day suits you, you can cancel below. Because we couldn't come, you get back everything you paid.");
  const user = userEvent.setup();
  await user.click(within(form).getByRole('radio', { name: 'Wednesday, January 27' }));
  await user.click(within(form).getByRole('button', { name: 'Move my installation to this day' }));
  expect(await within(form).findByRole('alert')).toHaveTextContent("We can't come on that day. Please pick one of the days on the list.");

  await user.click(screen.getByRole('button', { name: 'Cancel my installation' }));
  expect(screen.getByRole('group', { name: 'Cancel my installation' })).toHaveTextContent(
    "We couldn't come on the day you picked. So you get back the $1,500 you paid when you signed, whenever you cancel.",
  );
});

test('with no free day left, the page says so instead of an empty list', async () => {
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [her('Ordered', { mayMove: true, moveWhy: 'The order is late: the hub', days: [] })] });
  open('/portal/customer');
  const form = await screen.findByRole('form', { name: 'Pick a new day' });
  expect(form).toHaveTextContent('We have no free day right now. Please contact us, and we find one together.');
  expect(within(form).queryByRole('button')).not.toBeInTheDocument();
});

test('an extra shows its cost, and is added only when she signs her yes', async () => {
  const said = vi.fn(() => [her('Installing', { extras: [extra({ answer: 'Yes', signedName: 'Maya Okafor', answeredAt: '2027-01-26T15:10:00Z' })], lastPaymentCents: 155000, whoComes: [DANA_COMES, BIRCH_COMES] })]);
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests': [her('Installing', { extras: [extra()], whoComes: [DANA_COMES, BIRCH_COMES] }, { signed: { day: '2027-01-26', signedAt: '2027-01-16T02:20:00Z', paidCents: 150000, canCancel: false, fullRefund: false, freeUntil: '2027-01-21', refunds: [] } })],
    'POST /api/my/requests/1/extras/1/answer': said,
  });
  open('/portal/customer');
  const form = await screen.findByRole('form', { name: 'An extra: 1 x Sensors that turn off the lights' });
  expect(form).toHaveTextContent('Dana Brooks, our installer, can add 1 x Sensors that turn off the lights.');
  expect(form).toHaveTextContent('$50');
  expect(form).toHaveTextContent('It is added to your last payment only if you say yes here, in writing. If you say no, nothing changes.');
  expect(screen.getByText('Our installers are in your home today.')).toBeInTheDocument();
  // While they install, the installation can't be cancelled.
  expect(screen.queryByRole('button', { name: 'Cancel my installation' })).not.toBeInTheDocument();

  const user = userEvent.setup();
  await user.click(within(form).getByRole('button', { name: 'Yes, add it for $50' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('To say yes, sign: draw your signature, or type your name.');
  expect(said).not.toHaveBeenCalled();
  await user.click(within(form).getByRole('radio', { name: 'Type my name to sign' }));
  await user.type(within(form).getByRole('textbox', { name: /Your full name/ }), 'Maya Okafor');
  await user.dblClick(within(form).getByRole('button', { name: 'Yes, add it for $50' }));

  await waitFor(() => expect(said).toHaveBeenCalledTimes(1));
  expect(said).toHaveBeenCalledWith({ yes: true, typedName: 'Maya Okafor', drawn: null });
  expect(await screen.findByText(/You said yes in writing on Tue, Jan 26, 10:10 am\. It is added to your last payment\./)).toBeInTheDocument();
  expect(screen.getByText('Your last payment, after you have tested everything: $1,550.')).toBeInTheDocument();
  expect(screen.queryByRole('form', { name: /An extra/ })).not.toBeInTheDocument();
});

test('she can say no to an extra, and nothing changes', async () => {
  const said = vi.fn(() => [her('Installing', { extras: [extra({ answer: 'No', answeredAt: '2027-01-26T15:10:00Z' })] })]);
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [her('Installing', { extras: [extra()] })], 'POST /api/my/requests/1/extras/1/answer': said });
  open('/portal/customer');
  const form = await screen.findByRole('form', { name: /An extra/ });
  await userEvent.setup().click(within(form).getByRole('button', { name: "No, don't add it" }));
  await waitFor(() => expect(said).toHaveBeenCalledWith({ yes: false, typedName: null, drawn: null }));
  expect(await screen.findByText('You said no, so nothing changed.')).toBeInTheDocument();
  expect(screen.getByText('Your last payment, after you have tested everything: $1,500.')).toBeInTheDocument();
});

test('an outlet we did not use is on her page, with the electrician and the money that comes off', async () => {
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests': [
      her('Installing', { extras: [extra({ kind: 'Taken out', pieceKey: 'plug-inside', piece: 'Smart plugs, inside', priceCents: 2500, totalCents: 2500, why: 'The outlet for the Coffee machine in the Kitchen is hot.' })], lastPaymentCents: 147500 }),
    ],
  });
  open('/portal/customer');
  expect(await screen.findByRole('heading', { level: 3, name: 'What changed in your home' })).toBeInTheDocument();
  expect(screen.getByText(/The outlet for the Coffee machine in the Kitchen is hot\. We did not use it\. Please call a licensed electrician\. \$25 comes off your last payment\./)).toBeInTheDocument();
  expect(screen.getByText('Your last payment, after you have tested everything: $1,475.')).toBeInTheDocument();
  expect(screen.queryByRole('form', { name: /An extra/ })).not.toBeInTheDocument();
});

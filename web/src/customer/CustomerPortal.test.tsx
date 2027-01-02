import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { answer, backend, foldOf, MAYA_SIGNED_IN, open, openTab, pretendBrowser } from '../shared/test-backend';

const HER_PORTAL = { 'GET /api/portals/customer': { key: 'customer', name: 'Your home', ledBy: null, teams: [] } };

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

test('Maya sees her request and what happens next', async () => {
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests': [
      {
        id: 1,
        picked: 'I want to automate my home',
        arrived: '2027-01-13T00:42:00Z',
        zipCode: '17011',
        status: 'New',
        forYou: 'We have your request. Our sales team will call you, usually within two working days.',
      },
    ],
  });
  open('/portal/customer');
  expect(await screen.findByRole('heading', { level: 1, name: 'Welcome, Maya' })).toBeInTheDocument();
  expect(await screen.findByRole('heading', { level: 2, name: 'I want to automate my home' })).toBeInTheDocument();
  expect(screen.getByText('We have your request. Our sales team will call you, usually within two working days.')).toBeInTheDocument();
  expect(screen.getByText('New')).toBeInTheDocument();
  expect(screen.getByText('Tue, Jan 12, 7:42 pm')).toBeInTheDocument();
});

test('before she asks, her page says how to ask', async () => {
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [] });
  open('/portal/customer');
  expect(await screen.findByRole('heading', { name: "You haven't asked us for anything yet" })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Ask for help' })).toHaveAttribute('href', '/#ask');
});

test('her page says when her request cannot be loaded', async () => {
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': answer(500, {}) });
  open('/portal/customer');
  expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong. Please try again.');
  expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
});

// ------------------------------------------------------------------ step 3: the first call

const HER_REQUEST = {
  id: 1,
  picked: 'I want to automate my home',
  arrived: '2027-01-13T00:42:00Z',
  zipCode: '17011',
  status: 'Called, no answer',
  reason: null,
  forYou: "We tried to call you. When is a good time? Tell us below, and we'll call you then.",
  callAt: null,
  callWords: null,
  asksForATime: true,
  yourAnswer: null,
  requirements: null,
};

const MISSED_CALL = {
  id: 1,
  requestId: 1,
  kind: 'missed-call',
  address: 'maya.okafor@example.com',
  subject: 'We tried to call you. When is a good time?',
  body: "We called you today about your home. Tell us a day and a time that suit you, and we'll call you then.",
  link: '/portal/customer',
  sentAt: '2027-01-13T15:15:00Z',
};

test('Maya reads our email on her page, and answers when a good time is', async () => {
  let sent: unknown;
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests': [HER_REQUEST],
    'GET /api/my/emails': [MISSED_CALL],
    'POST /api/my/requests/1/good-time': (body: unknown) => {
      sent = body;
      return [{ ...HER_REQUEST, forYou: 'Thank you. We have your answer, and a sales specialist will call you then.', yourAnswer: 'Tomorrow, at lunchtime' }];
    },
  });
  const user = userEvent.setup();
  open('/portal/customer');

  // Her emails are one part of her page. The newest is open.
  await openTab('Emails');
  const email = foldOf('We tried to call you. When is a good time?');
  expect(email).toHaveAttribute('open');
  expect(email).toHaveTextContent('To maya.okafor@example.com, Wed, Jan 13, 10:15 am');
  // She is on her page already, so the email's link is not repeated.
  expect(within(email).queryByRole('link')).not.toBeInTheDocument();

  await openTab('Your home');
  const form = screen.getByRole('form', { name: 'When is a good time?' });
  expect(within(form).getByRole('note')).toHaveTextContent('This is a demo');
  await user.click(within(form).getByRole('button', { name: 'Load sample data' }));
  expect(within(form).getByLabelText(/When is a good time for our call/)).toHaveValue('Tomorrow, at lunchtime');
  await user.click(within(form).getByRole('button', { name: 'Send my answer' }));

  expect(await screen.findByText('You told us: "Tomorrow, at lunchtime"')).toBeInTheDocument();
  expect(sent).toEqual({ text: 'Tomorrow, at lunchtime' });
  expect(screen.getByText('Thank you. We have your answer, and a sales specialist will call you then.')).toBeInTheDocument();
  expect(screen.getByLabelText(/Would another time suit you better/)).toHaveValue('');
});

test('an empty answer is refused in plain words', async () => {
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests': [HER_REQUEST],
    'POST /api/my/requests/1/good-time': answer(400, { message: 'Please tell us a day and a time that suit you.' }),
  });
  const user = userEvent.setup();
  open('/portal/customer');
  await user.click(await screen.findByRole('button', { name: 'Send my answer' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Please tell us a day and a time that suit you.');
  await openTab('Emails');
  expect(screen.getByText("We haven't emailed you yet.")).toBeInTheDocument();
});

test('her page shows the agreed time for the call', async () => {
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests': [
      { ...HER_REQUEST, status: 'Call agreed', forYou: "We'll call you on Thu, Jan 14, 12:30 pm.", callAt: '2027-01-14T17:30:00Z', callWords: 'Thursday, lunchtime', asksForATime: false },
    ],
  });
  open('/portal/customer');
  expect(await screen.findByText("We'll call you on Thu, Jan 14, 12:30 pm.")).toBeInTheDocument();
  expect(screen.getByText('Our call').nextElementSibling).toHaveTextContent('Thu, Jan 14, 12:30 pm ("Thursday, lunchtime")');
  expect(screen.queryByRole('form', { name: 'When is a good time?' })).not.toBeInTheDocument();
});

test('once she said yes, her page shows what we wrote down and what to do next', async () => {
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests': [
      {
        ...HER_REQUEST,
        status: 'Waiting for photos',
        forYou: "It's your turn: check your home yourself. Go from room to room, count your outlets and lights, and take one photo of each kind of wall outlet and light socket. Our guide shows how.",
        asksForATime: false,
        requirements: {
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
        },
      },
    ],
  });
  open('/portal/customer');
  expect(await screen.findByText(/It's your turn: check your home yourself\./)).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Read the guide: Check your home yourself' })).toHaveAttribute('href', '/check-your-home');
  expect(screen.getByRole('heading', { name: 'What we wrote down on our call' })).toBeInTheDocument();
  expect(screen.getByText(/You said yes to this on Thu, Jan 14, 12:30 pm\. Priya Raman wrote it\s+down\./)).toBeInTheDocument();
  expect(screen.getByText('Switch everything on and off from a phone app, with smart plugs in the outlets she has')).toBeInTheDocument();
  expect(screen.getByText('You, with our guide')).toBeInTheDocument();
  expect(screen.getByText('Lights off when nobody is in the room. To try it: Leave each room, and wait ten minutes')).toBeInTheDocument();
  // How she heard about us is ours to count, not hers to read back.
  expect(screen.queryByText('Billboard')).not.toBeInTheDocument();
});

test('a closed request says so', async () => {
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests': [
      { ...HER_REQUEST, status: 'Closed', reason: 'no answer', forYou: "We didn't hear from you, so we closed this request. If you'd still like our help, ask us again.", asksForATime: false },
    ],
  });
  open('/portal/customer');
  expect(await screen.findByText(/We didn't hear from you, so we closed this request\./)).toBeInTheDocument();
  expect(screen.getByText('Closed')).toBeInTheDocument();
});

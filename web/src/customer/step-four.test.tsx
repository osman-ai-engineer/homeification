import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { MyRequest } from '../shared/api';
import { MAYAS_PHOTOS } from '../public/maya';
import { homeCheck, MAYAS_QUOTE, photo } from '../shared/step-four-fixtures';
import { answer, backend, MAYA_SIGNED_IN, open, pretendBrowser } from '../shared/test-backend';

// Step 4 of the journey on the customer's own page: the list and photos, our visit, and the price.

const HER_PORTAL = { 'GET /api/portals/customer': { key: 'customer', name: 'Your home', ledBy: null, teams: [] } };

function her(more: Partial<MyRequest> = {}): MyRequest {
  return {
    id: 1,
    picked: 'I want to automate my home',
    arrived: '2027-01-13T00:42:00Z',
    zipCode: '17011',
    status: 'Waiting for photos',
    reason: null,
    forYou: 'Please send us your list and photos.',
    callAt: null,
    callWords: null,
    asksForATime: false,
    yourAnswer: null,
    requirements: null,
    homeCheck: homeCheck(),
    visit: null,
    quote: null,
    yourQuestion: null,
    ...more,
  };
}

const RECEIVED = her({ status: 'Photos received', forYou: 'We have your list and photos. We are working on your price.', homeCheck: null });
const TIMES = [
  { day: '2027-01-19', part: 'Morning' as const },
  { day: '2027-01-19', part: 'Afternoon' as const },
  { day: '2027-01-20', part: 'Morning' as const },
];
const ASKED_FOR_A_VISIT = her({ status: 'Visit requested', forYou: 'Pick a day for our visit.', homeCheck: null, visit: { feeCents: 19900, times: TIMES, booked: null } });
const WITH_A_PRICE = her({ status: 'Quote sent', forYou: 'Your price is ready.', homeCheck: null, quote: MAYAS_QUOTE });

function page(request: MyRequest, routes: Record<string, unknown> = {}) {
  const pretend = backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [request], ...routes });
  open('/portal/customer');
  return pretend;
}

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

// ------------------------------------------------------------------ the list

test('Maya fills in her list, sees the totals, and sends it', async () => {
  let sent: { rooms: { name: string; outlets: number | null; outside: boolean; id: number | null; pluggedIn: string }[] } | undefined;
  page(her(), {
    'POST /api/my/requests/1/send-list': (body: unknown) => {
      sent = body as typeof sent;
      return [RECEIVED];
    },
  });
  const user = userEvent.setup();
  const form = await screen.findByRole('form', { name: 'Your list and photos' });
  expect(within(form).getByText(/Please don't enter real personal details/i)).toBeInTheDocument();
  expect(within(form).getByText(/Counted so far/).parentElement).toHaveTextContent('0 outlets');
  expect(within(form).getByText('If an outlet is burnt, broken or hot, stop using it and call us.')).toBeInTheDocument();

  await user.click(within(form).getByRole('button', { name: 'Load sample data' }));
  expect(within(form).getByLabelText('Kitchen: outlets')).toHaveValue('6');
  expect(within(form).getByLabelText('Finished basement: what is plugged into each outlet')).toHaveValue('TV, two lamps, heater, washer');
  expect(within(form).getByText(/Counted so far/).parentElement).toHaveTextContent(
    'Counted so far: 50 outlets: 45 inside and 5 outside. 40 lights. 22 things to control.',
  );

  await user.click(within(form).getByRole('button', { name: 'Send my list and photos' }));
  expect(await screen.findByText('We have your list and photos. We are working on your price.')).toBeInTheDocument();
  expect(screen.queryByRole('form', { name: 'Your list and photos' })).not.toBeInTheDocument();
  expect(sent!.rooms).toHaveLength(14);
  expect(sent!.rooms[7]).toEqual({ id: 8, name: 'Kitchen', outside: false, outlets: 6, lights: 5, pluggedIn: 'Fridge, coffee machine, radio', toControl: 'Coffee machine, radio' });
  expect(sent!.rooms[13]).toMatchObject({ name: 'Backyard', outside: true, outlets: 3 });
});

test('she types a count herself, adds a room that is missing, and saves the list for later', async () => {
  let saved: { rooms: Record<string, unknown>[] } | undefined;
  page(her(), {
    'POST /api/my/requests/1/rooms': (body: unknown) => {
      saved = body as typeof saved;
      const rooms = [...homeCheck().rooms];
      rooms[7] = { ...rooms[7], outlets: 6 };
      rooms.push({ ...rooms[0], id: 15, name: 'Laundry room', outlets: null, added: true });
      return [her({ homeCheck: homeCheck({ rooms }) })];
    },
  });
  const user = userEvent.setup();
  const form = await screen.findByRole('form', { name: 'Your list and photos' });
  await user.type(within(form).getByLabelText('Kitchen: outlets'), '6');

  // A room needs a name, and no room is there twice.
  await user.click(within(form).getByRole('button', { name: 'Add this room' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Type the name of the room first.');
  await user.type(within(form).getByLabelText('Name of the room'), 'Laundry room');
  await user.click(within(form).getByRole('button', { name: 'Add this room' }));
  expect(within(form).getByLabelText('Laundry room: outlets')).toBeInTheDocument();
  expect(within(form).getByRole('button', { name: 'Remove Laundry room' })).toBeInTheDocument();
  expect(within(form).queryByRole('button', { name: 'Remove Kitchen' })).not.toBeInTheDocument();

  await user.click(within(form).getByRole('button', { name: 'Save my list for later' }));
  expect(await within(form).findByText('Your list is saved. You can go on later.')).toBeInTheDocument();
  expect(saved!.rooms).toHaveLength(15);
  expect(saved!.rooms[7]).toMatchObject({ id: 8, name: 'Kitchen', outlets: 6, lights: null });
  expect(saved!.rooms[14]).toEqual({ id: null, name: 'Laundry room', outside: false, outlets: null, lights: null, pluggedIn: '', toControl: '' });
  expect(within(form).getByLabelText('Kitchen: outlets')).toHaveValue('6');
});

test('when the backend refuses the list, the page says why and keeps what she typed', async () => {
  page(her(), {
    'POST /api/my/requests/1/send-list': answer(400, { message: 'Kitchen: please count the outlets. Type 0 if it has none.' }),
  });
  const user = userEvent.setup();
  const form = await screen.findByRole('form', { name: 'Your list and photos' });
  await user.type(within(form).getByLabelText('Pantry: lights'), '1');
  await user.click(within(form).getByRole('button', { name: 'Send my list and photos' }));
  expect(await within(form).findByRole('alert')).toHaveTextContent('Kitchen: please count the outlets. Type 0 if it has none.');
  expect(within(form).getByLabelText('Pantry: lights')).toHaveValue('1');
});

test('a double click on "Send my list and photos" sends one request', async () => {
  let calls = 0;
  let finish: (value: Response) => void = () => {};
  page(her(), {
    'POST /api/my/requests/1/send-list': () => {
      calls++;
      return new Promise<Response>((resolve) => (finish = resolve));
    },
  });
  const user = userEvent.setup();
  const button = await screen.findByRole('button', { name: 'Send my list and photos' });
  await user.dblClick(button);
  await waitFor(() => expect(button).toBeDisabled());
  expect(calls).toBe(1);
  finish(answer(200, [RECEIVED]));
  expect(await screen.findByText('Photos received')).toBeInTheDocument();
});

// ------------------------------------------------------------------ the photos

test('she adds a photo of an outlet in the row of its room, sees it there, and takes it out again', async () => {
  const pretend = page(her(), {
    'POST /api/my/requests/1/photos': [her({ homeCheck: homeCheck({ photos: [photo()] }) })],
    'DELETE /api/my/requests/1/photos/1': [her()],
  });
  const user = userEvent.setup();
  const form = await screen.findByRole('form', { name: 'Your list and photos' });
  expect(within(form).getByRole('columnheader', { name: 'Photos' })).toBeInTheDocument();
  // The photos are in the rows now: nothing asks for the room a second time.
  expect(screen.queryByRole('group', { name: /Photos of your/ })).not.toBeInTheDocument();
  expect(screen.queryByLabelText(/Which room is it in/)).not.toBeInTheDocument();
  // Maya owns her home, so nobody asks her for a lease.
  expect(screen.queryByRole('group', { name: /A valid document/ })).not.toBeInTheDocument();

  const add = within(form).getByRole('button', { name: 'Add photos for Kitchen' });
  expect(add).toHaveAttribute('aria-expanded', 'false');
  await user.click(add);
  const kinds = within(form).getByRole('group', { name: 'Kitchen: what does the photo show?' });
  const outlet = within(kinds).getByRole('button', { name: /^A wall outlet/ });
  expect(outlet).toHaveFocus();
  expect(outlet).toHaveTextContent("Only take photos from the outside. Don't open or unscrew anything.");
  expect(within(kinds).getByRole('button', { name: /^A light socket/ })).toHaveTextContent('Switch the light off first, and let a hot bulb cool down.');

  // Escape closes the choices, and the keyboard is back on the button.
  await user.keyboard('{Escape}');
  expect(within(form).queryByRole('group', { name: 'Kitchen: what does the photo show?' })).not.toBeInTheDocument();
  expect(add).toHaveFocus();

  await user.click(add);
  await user.click(within(form).getByRole('button', { name: /^A wall outlet/ }));
  const file = new File([new Uint8Array([137, 80, 78, 71])], 'kitchen-outlet.png', { type: 'image/png' });
  await user.upload(within(form).getByLabelText('Kitchen: photo files'), file);

  expect(await within(form).findByText('Saved: kitchen-outlet.png.')).toBeInTheDocument();
  const sent = pretend.mock.calls.find(([path, init]) => path === '/api/my/requests/1/photos' && init?.method === 'POST')![1]!.body as FormData;
  expect(sent.get('kind')).toBe('Outlet');
  expect(sent.get('roomId')).toBe('8');
  expect((sent.getAll('files') as File[]).map((each) => each.name)).toEqual(['kitchen-outlet.png']);

  const list = within(form).getByRole('list', { name: 'Kitchen: photos' });
  expect(within(list).getByRole('img', { name: 'Outlet, Kitchen: kitchen-outlet.png' })).toHaveAttribute('src', '/api/photos/1');

  await user.click(within(list).getByRole('button', { name: 'Remove kitchen-outlet.png' }));
  expect(await within(form).findByText('Removed: kitchen-outlet.png.')).toBeInTheDocument();
  expect(within(form).queryByRole('list', { name: 'Kitchen: photos' })).not.toBeInTheDocument();
});

test('a photo above 5 MB is not sent, and a photo the backend refuses says why', async () => {
  const pretend = page(her(), {
    'POST /api/my/requests/1/photos': answer(400, { message: '"notes.txt" is not a photo. Send a JPEG, PNG or WebP photo.' }),
  });
  const user = userEvent.setup({ applyAccept: false });
  const form = await screen.findByRole('form', { name: 'Your list and photos' });
  await user.click(within(form).getByRole('button', { name: 'Add photos for Living room' }));
  await user.click(within(form).getByRole('button', { name: /^A light socket/ }));
  const input = within(form).getByLabelText('Living room: photo files');

  const big = new File([new Uint8Array(5 * 1024 * 1024 + 1)], 'huge.jpg', { type: 'image/jpeg' });
  await user.upload(input, big);
  expect(within(form).getByRole('alert')).toHaveTextContent('"huge.jpg" is too big. A photo or a document can be 5 MB at most.');
  expect(pretend.mock.calls.some(([path]) => path === '/api/my/requests/1/photos')).toBe(false);

  await user.upload(input, new File(['hello'], 'notes.txt', { type: 'text/plain' }));
  expect(await within(form).findByRole('alert')).toHaveTextContent('"notes.txt" is not a photo. Send a JPEG, PNG or WebP photo.');
  const sent = pretend.mock.calls.find(([path]) => path === '/api/my/requests/1/photos')![1]!.body as FormData;
  expect(sent.get('kind')).toBe('Light socket');
});

/** Adds the room "Laundry room" to the list, and chooses a photo for it. */
async function photoOfANewRoom(user: ReturnType<typeof userEvent.setup>, form: HTMLElement) {
  await user.type(within(form).getByLabelText('Name of the room'), 'Laundry room');
  await user.click(within(form).getByRole('button', { name: 'Add this room' }));
  await user.click(within(form).getByRole('button', { name: 'Add photos for Laundry room' }));
  await user.click(within(form).getByRole('button', { name: /^A wall outlet/ }));
  await user.upload(within(form).getByLabelText('Laundry room: photo files'), new File(['x'], 'laundry.png', { type: 'image/png' }));
}

const WITH_A_LAUNDRY_ROOM = her({ homeCheck: homeCheck({ rooms: [...homeCheck().rooms, { ...homeCheck().rooms[0], id: 15, name: 'Laundry room', added: true }] }) });

test('a photo of a new room that is refused says why, beside that room', async () => {
  page(her(), {
    'POST /api/my/requests/1/rooms': [WITH_A_LAUNDRY_ROOM],
    'POST /api/my/requests/1/photos': answer(400, { message: 'This photo cannot be read.' }),
  });
  const user = userEvent.setup();
  const form = await screen.findByRole('form', { name: 'Your list and photos' });
  await photoOfANewRoom(user, form);
  expect(await within(form).findByRole('alert')).toHaveTextContent('This photo cannot be read.');
});

test('while a photo is on its way the list cannot be sent, and what she types stays', async () => {
  let arrive: (value: unknown) => void = () => {};
  const sent = vi.fn(() => [RECEIVED]);
  const pretend = page(her(), {
    'POST /api/my/requests/1/rooms': () => new Promise((resolve) => (arrive = resolve)),
    'POST /api/my/requests/1/photos': [WITH_A_LAUNDRY_ROOM],
    'POST /api/my/requests/1/send-list': sent,
  });
  const user = userEvent.setup();
  const form = await screen.findByRole('form', { name: 'Your list and photos' });
  await photoOfANewRoom(user, form);
  await waitFor(() => expect(within(form).getByText('Sending…')).toBeInTheDocument());

  // Sending the list now would close it, and the photo would be lost.
  expect(within(form).getByRole('button', { name: 'Send my list and photos' })).toBeDisabled();
  expect(within(form).getByRole('button', { name: 'Save my list for later' })).toBeDisabled();
  expect(within(form).getByRole('button', { name: 'Add photos for Kitchen' })).toBeDisabled();
  await user.type(within(form).getByLabelText('Kitchen: outlets'), '6');

  arrive([WITH_A_LAUNDRY_ROOM]);
  expect(await within(form).findByText('Saved: laundry.png.')).toBeInTheDocument();
  expect(within(form).getByLabelText('Kitchen: outlets')).toHaveValue('6');
  const photo = pretend.mock.calls.find(([path]) => path === '/api/my/requests/1/photos')![1]!.body as FormData;
  expect(photo.get('roomId')).toBe('15');
  expect(within(form).getByRole('button', { name: 'Send my list and photos' })).toBeEnabled();
  expect(sent).not.toHaveBeenCalled();
});

test('"Load sample data" also attaches her three photos, each in its own room', async () => {
  const pictures = Object.fromEntries(MAYAS_PHOTOS.map((each) => [`GET ${each.address}`, new Response(new Blob([new Uint8Array([137, 80, 78, 71])]))]));
  const pretend = page(her(), {
    ...pictures,
    'POST /api/my/requests/1/photos': [her({ homeCheck: homeCheck({ photos: [photo()] }) })],
  });
  const user = userEvent.setup();
  const form = await screen.findByRole('form', { name: 'Your list and photos' });
  await user.click(within(form).getByRole('button', { name: 'Load sample data' }));

  const list = await within(form).findByRole('list', { name: 'Kitchen: photos' });
  expect(within(list).getByRole('img', { name: 'Outlet, Kitchen: kitchen-outlet.png' })).toBeInTheDocument();
  await waitFor(() => expect(within(form).getByRole('button', { name: 'Send my list and photos' })).toBeEnabled());
  const sent = pretend.mock.calls
    .filter(([path, init]) => path === '/api/my/requests/1/photos' && init?.method === 'POST')
    .map(([, init]) => init!.body as FormData)
    .map((body) => [body.get('kind'), body.get('roomId'), (body.getAll('files') as File[])[0].name]);
  // The kitchen's photo is there after the first answer, so it is not sent a second time.
  expect(sent).toEqual([
    ['Outlet', '8', 'kitchen-outlet.png'],
    ['Outlet', '11', 'storage-room-outlet.png'],
    ['Light socket', '7', 'living-room-light.png'],
  ]);
  expect(within(form).queryByRole('alert')).not.toBeInTheDocument();
  expect(within(form).getByLabelText('Kitchen: outlets')).toHaveValue('6');
});

test('someone who rents is asked for a valid document, such as the lease', async () => {
  const pretend = page(her({ homeCheck: homeCheck({ rents: true }) }), {
    'POST /api/my/requests/1/photos': [
      her({ homeCheck: homeCheck({ rents: true, photos: [photo({ id: 3, kind: 'Document', roomId: null, room: null, fileName: 'lease.pdf', contentType: 'application/pdf', address: '/api/photos/3' })] }) }),
    ],
  });
  const user = userEvent.setup();
  const group = await screen.findByRole('group', { name: 'A valid document, such as your lease' });
  await user.upload(within(group).getByLabelText(/Choose the document/), new File(['%PDF'], 'lease.pdf', { type: 'application/pdf' }));
  expect(await within(group).findByText('Saved: lease.pdf.')).toBeInTheDocument();
  const sent = pretend.mock.calls.find(([path]) => path === '/api/my/requests/1/photos')![1]!.body as FormData;
  expect(sent.get('kind')).toBe('Document');
  expect(sent.has('roomId')).toBe(false);
  expect(within(group).getByRole('link', { name: 'Open the document' })).toHaveAttribute('href', '/api/photos/3');
});

test('when we ask for one photo again, her page says which one, and everything else is still there', async () => {
  const rooms = [...homeCheck().rooms];
  rooms[7] = { ...rooms[7], outlets: 6, lights: 5 };
  page(her({ homeCheck: homeCheck({ rooms, photos: [photo({ askedAgain: 'The photo is blurry. Please take it again.' })] }) }));
  const note = await screen.findByRole('note', { name: 'What we asked for again' });
  expect(note).toHaveTextContent('We need only this again. Everything else is saved.');
  expect(note).toHaveTextContent('We asked again for: kitchen-outlet.png: The photo is blurry. Please take it again.');
  expect(screen.getByLabelText('Kitchen: outlets')).toHaveValue('6');
});

// ------------------------------------------------------------------ the visit

test('she asks for a visit instead, picks a day, and pays the $199 with the pretend payment', async () => {
  let asked = 0;
  let sent: unknown;
  page(her(), {
    'POST /api/my/requests/1/want-visit': () => {
      asked++;
      return [ASKED_FOR_A_VISIT];
    },
    'POST /api/my/requests/1/visit': (body: unknown) => {
      sent = body;
      return [
        her({
          status: 'Visit booked',
          forYou: 'Your visit is booked.',
          homeCheck: null,
          visit: { feeCents: 19900, times: [], booked: { day: '2027-01-19', part: 'Morning', whoGoes: null } },
        }),
      ];
    },
  });
  const user = userEvent.setup();
  expect(await screen.findByRole('heading', { name: 'Too much work?' })).toBeInTheDocument();
  expect(screen.getByText(/The visit costs \$199, and we take it off the price if you go ahead/)).toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: "I'd like a visit instead" }));
  expect(asked).toBe(1);

  const form = await screen.findByRole('form', { name: 'Pick a day for our visit' });
  expect(within(form).getByText('No card is needed.', { exact: false })).toHaveTextContent('This is a pretend payment.');
  expect(within(form).queryByLabelText(/card/i)).not.toBeInTheDocument();
  // The calendar shows the two days with room. The halves of a day show once the day is picked.
  expect(within(form).getAllByRole('radio').map((radio) => radio.getAttribute('aria-label'))).toEqual(['Tuesday, January 19', 'Wednesday, January 20']);
  expect(within(form).getByText('January 2027')).toBeInTheDocument();
  expect(within(form).getByText('No day picked yet.')).toBeInTheDocument();

  // Without a day nothing is sent.
  await user.click(within(form).getByRole('button', { name: 'Book and pay $199' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Pick a day first.');
  expect(sent).toBeUndefined();

  // A day with two free halves also asks which half.
  await user.click(within(form).getByRole('radio', { name: 'Tuesday, January 19' }));
  expect(within(form).getByText('You picked Tuesday, January 19.')).toBeInTheDocument();
  await user.click(within(form).getByRole('button', { name: 'Book and pay $199' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Pick the morning or the afternoon.');
  expect(sent).toBeUndefined();
  expect(within(form).getByRole('radio', { name: 'Tuesday, January 19, afternoon' })).toBeInTheDocument();
  await user.click(within(form).getByRole('radio', { name: 'Tuesday, January 19, morning' }));
  await user.click(within(form).getByRole('button', { name: 'Book and pay $199' }));
  expect(await screen.findByRole('heading', { name: 'Your visit' })).toBeInTheDocument();
  expect(sent).toEqual({ day: '2027-01-19', part: 'Morning', paymentWorks: true });
  expect(screen.getByText('Day').nextElementSibling).toHaveTextContent('Tuesday, January 19, in the morning');
  expect(screen.getByText('Who comes').nextElementSibling).toHaveTextContent('We tell you here as soon as we have chosen');
  expect(screen.getByText('Paid').nextElementSibling).toHaveTextContent('$199. We take it off the price if you go ahead.');
});

test('a payment that fails books nothing, and she can try again', async () => {
  const sent: unknown[] = [];
  page(ASKED_FOR_A_VISIT, {
    'POST /api/my/requests/1/visit': (body: unknown) => {
      sent.push(body);
      return answer(400, { message: 'The payment did not go through, so nothing is booked. Please try again.' });
    },
  });
  const user = userEvent.setup();
  const form = await screen.findByRole('form', { name: 'Pick a day for our visit' });
  // Wednesday has only its morning free, so picking the day is enough.
  await user.click(within(form).getByRole('radio', { name: 'Wednesday, January 20' }));
  expect(within(form).getByRole('radio', { name: 'Wednesday, January 20, morning' })).toBeChecked();
  await user.click(within(form).getByRole('button', { name: 'Try a payment that fails' }));
  expect(await within(form).findByRole('alert')).toHaveTextContent('The payment did not go through, so nothing is booked. Please try again.');
  expect(sent).toEqual([{ day: '2027-01-20', part: 'Morning', paymentWorks: false }]);
  expect(within(form).getByRole('button', { name: 'Book and pay $199' })).toBeEnabled();
});

test('a double click on "Book and pay" pays once', async () => {
  let calls = 0;
  let finish: (value: Response) => void = () => {};
  page(ASKED_FOR_A_VISIT, {
    'POST /api/my/requests/1/visit': () => {
      calls++;
      return new Promise<Response>((resolve) => (finish = resolve));
    },
  });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('radio', { name: 'Tuesday, January 19' }));
  await user.click(screen.getByRole('radio', { name: 'Tuesday, January 19, afternoon' }));
  const button = screen.getByRole('button', { name: 'Book and pay $199' });
  await user.dblClick(button);
  await waitFor(() => expect(button).toBeDisabled());
  expect(calls).toBe(1);
  finish(answer(200, [ASKED_FOR_A_VISIT]));
});

test('with no free day her page says so, and she can still check her home herself', async () => {
  let asked = 0;
  page({ ...ASKED_FOR_A_VISIT, visit: { feeCents: 19900, times: [], booked: null } }, {
    'POST /api/my/requests/1/own-check': () => {
      asked++;
      return [her()];
    },
  });
  const user = userEvent.setup();
  expect(await screen.findByText('We have no free day right now. Please look again tomorrow, or call us.')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Book and pay $199' })).not.toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: "I'll check my home myself" }));
  expect(await screen.findByRole('form', { name: 'Your list and photos' })).toBeInTheDocument();
  expect(asked).toBe(1);
});

test('once Operations has chosen, her page says who comes', async () => {
  page(
    her({
      status: 'Visit booked',
      homeCheck: null,
      visit: { feeCents: 19900, times: [], booked: { day: '2027-01-20', part: 'Afternoon', whoGoes: 'Dana Brooks, Installation specialist' } },
    }),
  );
  expect(await screen.findByText('Who comes')).toBeInTheDocument();
  expect(screen.getByText('Who comes').nextElementSibling).toHaveTextContent('Dana Brooks, Installation specialist');
  expect(screen.getByText('Day').nextElementSibling).toHaveTextContent('Wednesday, January 20, in the afternoon');
});

// ------------------------------------------------------------------ the price

test("Maya's price is $3,000, with its six smart devices, how long it is valid, and when she pays", async () => {
  page(WITH_A_PRICE);
  expect(await screen.findByRole('heading', { name: 'Your price' })).toBeInTheDocument();
  const table = screen.getByRole('table', { name: 'Your price, for each smart device' });
  const rows = within(table).getAllByRole('row').map((row) => Array.from(row.querySelectorAll('th, td')).map((cell) => cell.textContent));
  expect(rows).toEqual([
    ['What you get', 'How many', 'Price for each', 'Total'],
    ['Smart plugs, inside', '20', '$25', '$500'],
    ['Smart plugs, outside (weatherproof)', '2', '$50', '$100'],
    ['Smart bulbs', '40', '$20', '$800'],
    ['Sensors that turn off the lights', '12 rooms', '$50', '$600'],
    ['Hub', '1', '$200', '$200'],
    ['Installation, app, set-up and switch covers', '1', '$800', '$800'],
    ['Total', '$3,000'],
  ]);
  expect(screen.getByText('This price is valid until February 17, 2027. It stays the same even if our prices change.')).toBeInTheDocument();
  expect(screen.getByText(/You pay/)).toHaveTextContent('You pay $1,500 when you sign, and $1,500 after you have tested everything yourself.');
  expect(screen.queryByText('Already paid for our visit')).not.toBeInTheDocument();
});

test('a price after our visit shows the $199 taken off, and what an electrician must do first', async () => {
  page(
    her({
      status: 'Quote sent',
      homeCheck: null,
      quote: {
        ...MAYAS_QUOTE,
        visitCreditCents: 19900,
        atSigningCents: 130100,
        electrician: 'Two outlets in the garage have only two holes. A licensed electrician has to change them first. That is not in our price.',
      },
    }),
  );
  const table = await screen.findByRole('table', { name: 'Your price, for each smart device' });
  expect(within(table).getByRole('row', { name: /Already paid for our visit/ })).toHaveTextContent('−$199');
  expect(screen.getByText(/Two outlets in the garage have only two holes/)).toBeInTheDocument();
  expect(screen.getByText(/You pay/)).toHaveTextContent('You pay $1,301 when you sign, and $1,500 after you have tested everything yourself. We have taken off the $199 you paid for our visit.');
});

test('she asks a question about her price, and her page keeps it until we answer', async () => {
  let sent: unknown;
  page(WITH_A_PRICE, {
    'POST /api/my/requests/1/question': (body: unknown) => {
      sent = body;
      return [{ ...WITH_A_PRICE, yourQuestion: 'Do the bulbs fit my ceiling fan?' }];
    },
  });
  const user = userEvent.setup();
  const form = await screen.findByRole('form', { name: 'Ask a question about your price' });
  await user.type(within(form).getByLabelText('Your question'), 'Do the bulbs fit my ceiling fan?');
  await user.click(within(form).getByRole('button', { name: 'Send my question' }));
  expect(await within(form).findByRole('status')).toHaveTextContent('You asked: "Do the bulbs fit my ceiling fan?" A sales specialist will answer you.');
  expect(sent).toEqual({ text: 'Do the bulbs fit my ceiling fan?' });
  expect(within(form).getByLabelText('Another question')).toHaveValue('');
});

test('an empty question is refused by the backend, and the page says so', async () => {
  page(WITH_A_PRICE, { 'POST /api/my/requests/1/question': answer(400, { message: 'Type your question first.' }) });
  const user = userEvent.setup();
  const form = await screen.findByRole('form', { name: 'Ask a question about your price' });
  await user.click(within(form).getByRole('button', { name: 'Send my question' }));
  expect(await within(form).findByRole('alert')).toHaveTextContent('Type your question first.');
});

test('"No, thank you" asks for a reason and then asks once more before it closes her request', async () => {
  const sent: unknown[] = [];
  page(WITH_A_PRICE, {
    'POST /api/my/requests/1/say-no': (body: unknown) => {
      sent.push(body);
      return [her({ status: 'Closed', reason: 'said no to the quote', forYou: 'Your request is closed. Thank you for looking at our price.', homeCheck: null })];
    },
  });
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'No, thank you' }));
  const form = screen.getByRole('form', { name: 'No, thank you' });
  await user.type(within(form).getByLabelText('Your reason'), 'It is more than I planned for.');
  await user.click(within(form).getByRole('button', { name: 'Say no to this price' }));
  expect(sent).toEqual([]);

  const sure = within(form).getByRole('group', { name: 'Are you sure?' });
  await user.click(within(sure).getByRole('button', { name: 'Go back' }));
  expect(within(form).queryByRole('group', { name: 'Are you sure?' })).not.toBeInTheDocument();
  await user.click(within(form).getByRole('button', { name: 'Say no to this price' }));
  await user.dblClick(within(form).getByRole('button', { name: 'Yes, close my request' }));

  expect(await screen.findByText('Your request is closed. Thank you for looking at our price.')).toBeInTheDocument();
  expect(sent).toEqual([{ reason: 'It is more than I planned for.' }]);
  expect(screen.queryByRole('heading', { name: 'Your price' })).not.toBeInTheDocument();
});

test('a request from before step 4, with no list, visit or price, still shows', async () => {
  const old = { id: 1, picked: 'I want to automate my home', arrived: '2027-01-13T00:42:00Z', zipCode: '17011', status: 'Waiting for photos', forYou: 'Please send us your photos.' };
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/requests': [old] });
  open('/portal/customer');
  expect(await screen.findByRole('link', { name: 'Read the guide: Check your home yourself' })).toHaveAttribute('href', '/check-your-home');
  expect(screen.queryByRole('form', { name: 'Your list and photos' })).not.toBeInTheDocument();
});

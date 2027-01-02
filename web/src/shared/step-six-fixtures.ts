import type { Candidate, Extra, InstalledPiece, JobView, OrderLine, ProjectPerson, ProjectView } from './api';

// What the page tests of step 6 share: Maya's order, her team, her project and her job.

export const MAYAS_ORDER: OrderLine[] = [
  { id: 1, pieceKey: 'plug-inside', piece: 'Smart plugs, inside', howMany: 20, arrived: 0 },
  { id: 2, pieceKey: 'plug-outside', piece: 'Smart plugs, outside (weatherproof)', howMany: 2, arrived: 0 },
  { id: 3, pieceKey: 'bulb', piece: 'Smart bulbs', howMany: 40, arrived: 0 },
  { id: 4, pieceKey: 'sensor', piece: 'Sensors that turn off the lights', howMany: 12, arrived: 0 },
  { id: 5, pieceKey: 'switch-cover', piece: 'Switch covers with a button', howMany: 12, arrived: 0 },
  { id: 6, pieceKey: 'hub', piece: 'Hub', howMany: 1, arrived: 0 },
];

export const ALL_HERE: OrderLine[] = MAYAS_ORDER.map((line) => ({ ...line, arrived: line.howMany }));

export const ELENA_ON_IT: ProjectPerson = { id: 4, name: 'Elena Petrova', role: 'Project specialist', avatar: '1:2:3' };
export const DANA_COMES: ProjectPerson = { id: 6, name: 'Dana Brooks', role: 'Installation specialist', avatar: '2:3:4' };
export const BIRCH_COMES: ProjectPerson = { id: 18, name: 'Birch Dunmore', role: 'Installer', avatar: '3:4:5' };

export const CREW: Candidate[] = [
  { id: 6, name: 'Dana Brooks', role: 'Installation specialist', crew: 'North crew', leads: true, free: true, whyNot: null, thatWeek: 0 },
  { id: 15, name: 'Alder Ashdown', role: 'Installation specialist', crew: 'North crew', leads: false, free: false, whyNot: 'Away: Sick', thatWeek: 1 },
  { id: 18, name: 'Birch Dunmore', role: 'Installation associate', crew: 'North crew', leads: false, free: true, whyNot: null, thatWeek: 0 },
  { id: 19, name: 'Cedar Fairweather', role: 'Installation associate', crew: 'North crew', leads: false, free: false, whyNot: 'In another home that day', thatWeek: 2 },
];

export function project(more: Partial<ProjectView> = {}): ProjectView {
  return {
    requestId: 1,
    customerId: 5,
    customer: 'Maya Okafor',
    address: '123 Example Street, 17011',
    phone: '717-555-0142',
    status: 'Signed and paid',
    waitingFor: 'Project Management',
    day: '2027-01-26',
    mayMove: false,
    moveWhy: null,
    runBy: 'Elena Petrova',
    yours: true,
    startedAt: '2027-01-18T13:45:00Z',
    closedAt: null,
    due: 'Order smart devices',
    late: false,
    plan: [
      { what: 'The order', state: 'Not asked for yet', done: false },
      { what: 'The arrival', state: 'Nothing is ordered yet', done: false },
      { what: 'The team', state: 'Not chosen yet', done: false },
      { what: 'The day', state: 'Tuesday, January 26', done: false },
      { what: 'The email to the customer', state: 'Goes out the working day before, once the team is chosen', done: false },
    ],
    people: [ELENA_ON_IT],
    issues: [],
    orderAskedAt: null,
    order: null,
    pieces: [],
    extras: [],
    lastPaymentCents: 150000,
    coming: null,
    actions: ['ask-for-order', 'issues'],
    seen: { statusId: 9, calls: 2 },
    teamAskedAt: null,
    ...more,
  };
}

export function piece(more: Partial<InstalledPiece> = {}): InstalledPiece {
  return {
    id: 1,
    roomId: 7,
    room: 'Living room',
    pieceKey: 'hub',
    piece: 'Hub',
    howMany: 1,
    controls: 'Every smart device in the home',
    installedBy: 'Dana Brooks',
    installedAt: '2027-01-26T14:15:00Z',
    removedAt: null,
    removedWhy: null,
    ...more,
  };
}

export function extra(more: Partial<Extra> = {}): Extra {
  return {
    id: 1,
    kind: 'Added',
    pieceKey: 'sensor',
    piece: 'Sensors that turn off the lights',
    howMany: 1,
    priceCents: 5000,
    totalCents: 5000,
    why: null,
    offeredBy: 'Dana Brooks',
    offeredAt: '2027-01-26T15:00:00Z',
    answer: null,
    signedName: null,
    signatureImage: null,
    answeredAt: null,
    ...more,
  };
}

export const WANTS = [
  { what: 'Lights go off when a room is empty', howToTry: 'Leave a room for five minutes. The lights go off' },
  { what: 'One "Goodnight" button', howToTry: 'Press Goodnight. Everything goes off, except the fridge and the Wi-Fi router' },
];

export function job(more: Partial<JobView> = {}): JobView {
  return {
    requestId: 1,
    customerId: 5,
    customer: 'Maya Okafor',
    address: '123 Example Street, 17011',
    phone: '717-555-0142',
    day: '2027-01-26',
    status: 'Installing',
    yours: true,
    today: true,
    team: [DANA_COMES, BIRCH_COMES],
    requirements: null,
    bought: [
      { pieceKey: 'plug-inside', piece: 'Smart plugs, inside', howMany: 2, installed: 0 },
      { pieceKey: 'bulb', piece: 'Smart bulbs', howMany: 5, installed: 0 },
      { pieceKey: 'hub', piece: 'Hub', howMany: 1, installed: 1 },
    ],
    rooms: [
      { id: 7, name: 'Living room', outside: false, suggested: [], installed: [piece()] },
      {
        id: 8,
        name: 'Kitchen',
        outside: false,
        suggested: [
          { pieceKey: 'plug-inside', piece: 'Smart plugs, inside', howMany: 1, controls: 'Coffee machine' },
          { pieceKey: 'plug-inside', piece: 'Smart plugs, inside', howMany: 1, controls: 'Radio' },
          { pieceKey: 'bulb', piece: 'Smart bulbs', howMany: 5, controls: 'The lights' },
        ],
        installed: [],
      },
    ],
    hubRoomId: 7,
    extras: [],
    canAdd: [
      { id: 3, key: 'bulb', name: 'Smart bulbs', unit: 'each', priceCents: 2000, sold: true },
      { id: 4, key: 'sensor', name: 'Sensors that turn off the lights', unit: 'a room', priceCents: 5000, sold: true },
    ],
    toTry: WANTS,
    never: [
      'We never do electrical wiring. Smart plugs go into the outlets the home has, and smart bulbs into its light sockets.',
      'We never ask the customer for their password. They type it themselves.',
      'Sensors only notice movement. They are not cameras, and they record nothing.',
    ],
    lastPaymentCents: 150000,
    actions: ['pieces', 'extra', 'unsafe-outlet', 'hub-moved', 'note', 'finish'],
    seen: { statusId: 12, changes: 1 },
    whyNotFinish: 'Not every smart device is marked yet: 2 x Smart plugs, inside, 5 x Smart bulbs.',
    ...more,
  };
}

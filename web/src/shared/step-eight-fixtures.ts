import type { Conversation, HelpHome, Lesson, MyHelp, MyPackage, PackageOffer, PackageSold, Refund, TicketMessage, TicketPage, TicketStatus } from './api';
import { piece } from './step-six-fixtures';
import { DONE } from './step-seven-fixtures';

// What the page tests of steps 8 and 9 share: Maya's ticket as the journey tells it, the packages
// and her answer to "Are you happy with your home?".

export const MAYAS_TICKET = "The living room light goes off while I'm reading.";
export const SAMS_ANSWER =
  "Hi Maya. Your sensor looks for movement, and when you read, you hardly move. So it thinks the room is empty. In the app, open Living room, then Sensor, and change 10 minutes to 30. If that doesn't help, write back, and I'll call you.";
export const SAFETY = 'If you smell burning, or an outlet is hot: leave it alone. If there is smoke or fire, call the emergency services now. Then call a licensed electrician.';

export const SHE_WROTE: TicketMessage = { id: 1, ours: false, by: 'Maya Okafor', role: null, text: MAYAS_TICKET, at: '2027-02-10T01:40:00Z' };
export const SAM_WROTE: TicketMessage = { id: 2, ours: true, by: 'Sam Carter', role: 'Customer support specialist', text: SAMS_ANSWER, at: '2027-02-10T14:05:00Z' };
export const IT_WORKS: TicketMessage = { id: 3, ours: false, by: 'Maya Okafor', role: null, text: 'It works. Thank you.', at: '2027-02-11T02:00:00Z' };

export const OFFERS: PackageOffer[] = [
  { id: 1, key: 'plus', name: 'Plus', priceCents: 1200, whatIsInIt: 'Personal help from a team member, by message or by phone.', answeredFirst: false, yearlyReview: false },
  { id: 2, key: 'care', name: 'Care', priceCents: 2500, whatIsInIt: 'Everything in Plus. You are answered first, and we call once a year to review your home.', answeredFirst: true, yearlyReview: true },
];

export function home(more: Partial<HelpHome> = {}): HelpHome {
  return {
    requestId: 1,
    address: '123 Example Street, 17011',
    freeHelpUntil: '2027-02-27',
    warrantyUntil: '2028-01-28',
    freeHelpNow: true,
    warrantyNow: true,
    personalHelp: true,
    happy: { asked: false, askedAt: null, happy: null, words: null, answeredAt: null },
    ...more,
  };
}

export function myHelp(more: Partial<MyHelp> = {}): MyHelp {
  return { homes: [home()], yourPackage: null, offers: OFFERS, tickets: [], safety: SAFETY, says: null, ...more };
}

export const PLUS: MyPackage = {
  id: 1,
  key: 'plus',
  name: 'Plus',
  priceCents: 1200,
  startedAt: '2027-03-02T15:00:00Z',
  paidUntil: '2027-04-01',
  paidNow: true,
  nextReviewOn: null,
  months: [{ from: '2027-03-02', until: '2027-04-01', amountCents: 1200, paidAt: '2027-03-02T15:00:00Z' }],
};

export function conversation(more: Partial<Conversation> = {}): Conversation {
  return {
    id: 4,
    kind: 'Question',
    status: 'Answered',
    reason: null,
    opened: '2027-02-10T01:40:00Z',
    since: '2027-02-10T14:05:00Z',
    messages: [SHE_WROTE, SAM_WROTE],
    visits: [],
    canSolve: true,
    writeLabel: 'Write back',
    seen: { statusId: 2, changes: 2 },
    says: null,
    ...more,
  };
}

export const NEW: TicketStatus = { id: 1, status: 'New', since: '2027-02-10T01:40:00Z', whoHasIt: 'Nobody yet', waitingFor: 'Customer Service', reason: null, lastedSeconds: 44700 };
export const ANSWERED: TicketStatus = { id: 2, status: 'Answered', since: '2027-02-10T14:05:00Z', whoHasIt: 'Sam Carter', waitingFor: 'Maya', reason: null, lastedSeconds: 42900 };
export const SOLVED: TicketStatus = { id: 3, status: 'Solved', since: '2027-02-11T02:00:00Z', whoHasIt: 'Sam Carter', waitingFor: null, reason: null, lastedSeconds: null };

export const SENSOR = piece({ id: 2, roomId: 7, room: 'Living room', pieceKey: 'sensor', piece: 'Sensors that turn off the lights', howMany: 1, controls: 'The lights' });

export function refund(more: Partial<Refund> = {}): Refund {
  return {
    id: 1,
    requestId: 1,
    customerId: 5,
    customer: 'Maya Okafor',
    amountCents: 5000,
    mostCents: 300000,
    why: 'The sensor was set up wrong, and she lost an evening.',
    askedBy: 'Sam Carter',
    askedAt: '2027-02-10T15:00:00Z',
    state: 'Approved',
    byPolicy: false,
    decidedBy: null,
    decidedAt: '2027-02-10T15:00:00Z',
    decidedWhy: 'The sensor was set up wrong, and she lost an evening.',
    approvedCents: 5000,
    paidAt: null,
    paidBy: null,
    youMayDecide: false,
    youMayPay: false,
    ticketId: 4,
    withinLimit: true,
    ...more,
  };
}

export const LESSON: Lesson = {
  id: 1,
  ticketId: 4,
  about: MAYAS_TICKET,
  whatHappened: 'A customer read in her living room, and the light went off every ten minutes.',
  whatWeDo: 'From now on, Dana asks every customer: "Where do you sit still?" Those rooms get 30 minutes from the first day.',
  toldBy: 'Sam Carter',
  toldAt: '2027-02-11T14:00:00Z',
  takenUp: [],
  youMayTakeUp: false,
};

/** Maya's ticket on Customer Service's page: new, and nobody has it yet. */
export function ticket(more: Partial<TicketPage> = {}): TicketPage {
  return {
    ticketId: 4,
    fromContactForm: false,
    customerId: 5,
    requestId: 1,
    name: 'Maya Okafor',
    email: 'maya.okafor@example.com',
    kind: 'Question',
    opened: '2027-02-10T01:40:00Z',
    status: 'New',
    whoHasIt: 'Nobody yet',
    waitingFor: 'Customer Service',
    yours: false,
    statuses: [{ ...NEW, lastedSeconds: 44400 }],
    messages: [SHE_WROTE],
    calls: [],
    visits: [],
    refunds: [],
    refundRoom: { limitCents: 10000, hadCents: 0, aloneCents: 10000, mostCents: 300000 },
    lesson: null,
    beside: {
      phone: '717-555-0101',
      address: '123 Example Street, 17011',
      freeHelpUntil: '2027-02-27',
      warrantyUntil: '2028-01-28',
      freeHelpNow: true,
      warrantyNow: true,
      packageName: null,
      pieces: [piece(), SENSOR],
      fixed: [DONE],
      setUp: ['Lights off when nobody is in the room. To try it: Leave each room, and wait ten minutes'],
      otherTickets: [],
    },
    readyAnswers: [
      { title: 'A burning smell, or a hot outlet', text: "Please leave it alone: don't touch the outlet." },
      { title: 'The internet at home is down', text: "We'll say it honestly: this is not something we can fix." },
    ],
    rule: null,
    actions: ['take', 'lesson'],
    seen: { statusId: 1, changes: 1 },
    ...more,
  };
}

/** The same ticket once Sam has it: every button is there. */
export const SAMS = ticket({ whoHasIt: 'Sam Carter', yours: true, actions: ['answer', 'call', 'to-operations', 'refund', 'lesson'] });

export const SOLD: PackageSold = {
  id: 1,
  customerId: 5,
  customer: 'Maya Okafor',
  phone: '717-555-0101',
  name: 'Care',
  priceCents: 2500,
  startedAt: '2027-03-02T15:00:00Z',
  paidUntil: '2028-04-01',
  paidNow: true,
  nextReviewOn: '2028-03-02',
  reviewDue: true,
  endedAt: null,
  monthsPaid: 13,
  youMayCall: true,
};

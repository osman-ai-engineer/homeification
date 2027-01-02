import type { Fix, LastPaymentMoney, MyTesting, SignedTestList, TestLine, TestRound, TestingOnRecord } from './api';

// What the page tests of step 7 share: Maya's list, her two rounds, the fix and her signature.

export const LINES: TestLine[] = [
  { wantId: 1, what: 'Switch things on and off from her phone', howToTry: 'Turn each plug and light on and off in the app', takenOut: false },
  { wantId: 2, what: 'Lights off when nobody is in the room', howToTry: 'Leave each room, and wait ten minutes', takenOut: false },
  { wantId: 3, what: 'The fridge and the Wi-Fi router never go off', howToTry: 'Press Goodnight, and check them', takenOut: false },
];

export const TUESDAY: TestRound = {
  round: 1,
  answeredAt: '2027-01-27T03:00:00Z',
  enteredBy: null,
  answers: [
    { wantId: 1, works: true, comment: null },
    { wantId: 2, works: false, comment: "Not in one of the kids' rooms." },
    { wantId: 3, works: true, comment: null },
  ],
};

export const THURSDAY: TestRound = {
  round: 2,
  answeredAt: '2027-01-29T02:20:00Z',
  enteredBy: null,
  answers: LINES.map((line) => ({ wantId: line.wantId, works: true, comment: null })),
};

export function fix(more: Partial<Fix> = {}): Fix {
  return {
    ticketId: null,
    id: 1,
    requestId: 1,
    answerId: 2,
    why: "Lights off when nobody is in the room: Not in one of the kids' rooms.",
    createdAt: '2027-01-27T03:00:00Z',
    day: null,
    time: null,
    whoGoesId: null,
    whoGoes: null,
    whatWeDid: null,
    outcome: null,
    wantId: null,
    doneBy: null,
    doneAt: null,
    ...more,
  };
}

export const PLANNED = fix({ day: '2027-01-28', time: '17:30', whoGoesId: 6, whoGoes: 'Dana Brooks' });
export const DONE = fix({ ...PLANNED, whatWeDid: 'Put the sensor on another wall, away from the curtain.', outcome: 'Fixed', doneBy: 'Dana Brooks', doneAt: '2027-01-28T22:30:00Z' });

export const SIGNED: SignedTestList = {
  round: 2,
  signedName: 'Maya Okafor',
  signatureImage: null,
  signedAt: '2027-01-29T02:30:00Z',
  lastPaymentCents: 150000,
  freeHelpUntil: '2027-02-27',
  warrantyUntil: '2028-01-28',
};

export const PAID: LastPaymentMoney = { lastPaymentCents: 150000, paidCents: 150000, openCents: 0, nextCents: 0, plan: null };
export const OPEN: LastPaymentMoney = { lastPaymentCents: 150000, paidCents: 0, openCents: 150000, nextCents: 150000, plan: null };

export function myTesting(more: Partial<MyTesting> = {}): MyTesting {
  return {
    lines: LINES,
    rounds: [],
    fixes: [],
    canAnswer: true,
    nextRound: 1,
    canSign: false,
    lastPaymentCents: 150000,
    signed: null,
    money: null,
    askedForSomethingNew: false,
    ...more,
  };
}

export function onRecord(more: Partial<TestingOnRecord> = {}): TestingOnRecord {
  return { lines: LINES, rounds: [], fixes: [], signed: null, money: null, ...more };
}

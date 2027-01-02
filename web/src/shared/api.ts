// Every call to the backend goes through here.

export type Role = {
  key: string;
  title: string;
  genericRole: string;
  team: string | null;
  department: string;
  departmentKey: string;
};

export type PortalLink = { key: string; name: string };

export type Session = {
  signedIn: boolean;
  kind: 'staff' | 'customer' | null;
  name: string | null;
  email: string | null;
  roles: Role[];
  portals: PortalLink[];
  permissions: string[];
};

/** One run of the tests: which tests, of which version, when, and how many passed and failed. */
export type TestResult = { id: number; suite: string; version: string; ranAt: string; passed: number; failed: number };

/** One button of the "Follow Maya's journey" page. The customer has no department. */
export type DemoAccount = {
  key: string;
  label: string;
  opens: string;
  department: string | null;
  departmentKey: string | null;
};

/** Where Maya's journey is now: its step, 0 to 9, what happens next, and the demo account that does it. */
export type JourneyNow = {
  step: number;
  status: string;
  waits: string;
  action: 'role' | 'clock' | 'ask';
  next: string | null;
};

export type Team = { name: string; roles: string[] };

export type Portal = { key: string; name: string; ledBy: string | null; teams: Team[] };

export type AccountSummary = {
  id: number;
  email: string;
  name: string;
  kind: 'staff' | 'customer';
  roles: string | null;
  open: boolean;
  shownOnSignIn: boolean;
  /** Until when sign-in is paused after five wrong passwords, or nothing. */
  pausedUntil: string | null;
  /** How many times this account is signed in at this moment. */
  signedIn: number;
};

/** What the chatbot says first, and the only choices it offers. */
export type ChatbotStart = { greeting: string; choices: string[] };

/** What the chatbot says next. `chatId` comes when a chat opens, `served` when a zip code was checked. */
export type ChatbotAnswer = { says: string; chatId: number | null; served: boolean | null };

export type Details = {
  chatId: number | null;
  picked: string;
  zipCode: string;
  firstName: string;
  lastName: string;
  phone: string;
  email: string;
};

export type ArticleSummary = { slug: string; title: string; category: string; summary: string };

export type Article = ArticleSummary & { body: string[]; updatedOn: string };

export type Said = { says: string };

/** One row of Sales and Marketing's lists. Times are ISO strings. `toDo` says what happens next. */
export type WaitingRequest = {
  requestId: number;
  customerId: number;
  customer: string;
  status: string;
  picked: string;
  zipCode: string;
  phone: string;
  email: string;
  arrived: string;
  waitingFor: string;
  waitingSince: string;
  whoHasIt: string;
  toDo: string;
  late: boolean;
};

export type StatusRow = {
  id: number;
  status: string;
  since: string;
  whoHasIt: string;
  waitingFor: string | null;
  reason: string | null;
  /** How long it lasted, or how long so far. Empty once the request is finished or closed. */
  lastedSeconds: number | null;
};

export type Call = { id: number; requestId: number; at: string; by: string; answered: boolean; about: string };

/** One thing the customer asked for, and how they try it at the end. */
export type Want = { what: string; howToTry: string };

/** The answers to the twelve questions of the first call. */
export type Answers = {
  ownsOrRents: string;
  address: string;
  ownWords: string;
  whatElse: string;
  plugsOff: string;
  neverOff: string;
  kind: string;
  roomsInside: string[];
  outside: string[];
  counts: string;
  firstCheck: string;
  heardFrom: string;
  wants: Want[];
};

/** What the customer confirmed, by whom it was written down, and when. */
export type Requirements = {
  ownsOrRents: string | null;
  address: string | null;
  ownWords: string;
  whatElse: string | null;
  plugsOff: string | null;
  neverOff: string | null;
  kind: string | null;
  roomsInside: string[];
  outside: string[];
  counts: string | null;
  firstCheck: string;
  heardFrom: string | null;
  wants: Want[];
  confirmedBy: string;
  confirmedAt: string;
};

/** What the page showed when a button was pressed. The backend refuses if the request changed since. */
export type Seen = { statusId: number; calls: number };

/** What Sales and Marketing may do with a request now. The backend decides, and checks again. */
export type SalesAction =
  | 'take'
  | 'take-over'
  | 'no-answer'
  | 'agree-time'
  | 'requirements'
  | 'send-link'
  | 'close'
  // Step 4: the list and photos, and the quote.
  | 'call'
  | 'ask-again'
  | 'unsafe-outlet'
  | 'electrician'
  | 'list-complete'
  | 'product-question'
  | 'quote'
  | 'quote-done'
  | 'quote-take-back'
  | 'answer-question';

// ------------------------------------------------------------------ step 4: the home check and the quote

/** One step of "Check your home yourself", which Product and Services keeps up to date. */
export type HomeCheckStep = { id: number; position: number; whatToDo: string; whatToPhotograph: string | null };
export type HomeCheckGuide = { steps: HomeCheckStep[] };

/** A smart device in the price guide. Money is whole cents. A smart device we stopped selling stays, with `sold` false. */
export type Piece = { id: number; key: string; name: string; unit: string; priceCents: number; sold: boolean };
export type PriceGuide = { pieces: Piece[] };

/** A sales specialist's question to Product and Services about something that isn't in the price guide. */
export type PriceQuestion = {
  id: number;
  requestId: number;
  customerId: number;
  customer: string;
  question: string;
  askedBy: string;
  askedAt: string;
  answer: string | null;
  answeredBy: string | null;
  answeredAt: string | null;
};

/** A room on the customer's list. The counts stay empty until someone has counted. */
export type CheckRoom = {
  id: number;
  name: string;
  outside: boolean;
  outlets: number | null;
  lights: number | null;
  pluggedIn: string | null;
  toControl: string | null;
  /** True for a room added after the first call. Only such a room can be taken off the list. */
  added: boolean;
  /** What a sales specialist asked for again about this room, or nothing. */
  askedAgain: string | null;
  /** How many of its outlets need a licensed electrician first, and why. */
  forElectrician: number;
  forElectricianWhy: string | null;
};

export type PhotoKind = 'Outlet' | 'Light socket' | 'Document';

/** A photo, or a document such as a lease. `address` is where its file is served to this reader. */
export type CheckPhoto = {
  id: number;
  kind: PhotoKind;
  roomId: number | null;
  room: string | null;
  fileName: string;
  contentType: string;
  sizeBytes: number;
  sentAt: string;
  /** "The customer", or the name of the person of ours who took it on a visit. */
  sentBy: string;
  askedAgain: string | null;
  /** A sales specialist marked it: it shows a burnt or broken outlet. */
  unsafe: boolean;
  address: string;
};

/** The customer's list and photos. The four numbers are counted from the rooms. */
export type HomeCheck = {
  rooms: CheckRoom[];
  photos: CheckPhoto[];
  /** A renter also sends a valid document, such as a lease. */
  rents: boolean;
  outletsInside: number;
  outletsOutside: number;
  lights: number;
  toControl: number;
  /** For staff: who said the list and photos are complete, and when. */
  listCheckedBy: string | null;
  listCheckedAt: string | null;
};

/** A room as a form sends it. `id` is empty for a room that is new. */
export type RoomEntry = {
  id: number | null;
  name: string;
  outside: boolean;
  outlets: number | null;
  lights: number | null;
  pluggedIn: string;
  toControl: string;
};

export type VisitPart = 'Morning' | 'Afternoon';

/** The $199 visit as the customer sees it: the free times, and the visit once it is booked. */
export type MyVisit = {
  feeCents: number;
  times: { day: string; part: VisitPart }[];
  booked: { day: string; part: VisitPart; whoGoes: string | null } | null;
};

export type QuoteLine = { piece: string; unit: string; howMany: number; priceCents: number; totalCents: number };

/** The price as the customer sees it. `visitCreditCents` is the $199 already paid for a visit. */
export type MyQuote = {
  id: number;
  lines: QuoteLine[];
  totalCents: number;
  visitCreditCents: number;
  atSigningCents: number;
  afterTestingCents: number;
  electrician: string | null;
  sentAt: string;
  validUntil: string;
  valid: boolean;
};

export type QuoteState = 'Sent' | 'Waiting for the check' | 'Sent back' | 'Taken back';

/** A quote on the customer's record. A sent quote never changes; `current` is the newest one sent. */
export type Quote = {
  id: number;
  state: QuoteState;
  current: boolean;
  lines: QuoteLine[];
  totalCents: number;
  visitCreditCents: number;
  electrician: string | null;
  writtenBy: string;
  writtenAt: string;
  checkedBy: string | null;
  checkedAt: string | null;
  sentAt: string | null;
  validUntil: string | null;
  /** Why the sales manager sent it back, or that its writer took it back. */
  sentBackWhy: string | null;
  /** True when the reader may check this quote now: it waits, and someone else wrote it. */
  youMayCheck: boolean;
};

/** What the quote form starts from: the smart devices we sell, and what the customer's list suggests. */
export type QuoteDraft = {
  pieces: Piece[];
  suggested: { pieceId: number; howMany: number }[];
  electrician: string;
  visitCreditCents: number;
  /** A quote above this is checked by the sales manager before it is sent. */
  checkAboveCents: number;
};

export type StaffVisit = {
  id: number;
  day: string;
  part: VisitPart;
  state: 'Booked' | 'Done';
  whoGoes: string | null;
  bookedAt: string;
  doneAt: string | null;
};

/** A quote above $5,000 that waits for the sales manager. `yours` is true for the person who wrote it. */
export type QuoteToCheck = {
  quoteId: number;
  requestId: number;
  customerId: number;
  customer: string;
  totalCents: number;
  writtenBy: string;
  writtenAt: string;
  yours: boolean;
};

/**
 * A working day, and how much room Operations has on it. `visits` is the room in each half of the day.
 * `installationsTaken` counts the days customers picked, or that we keep for them after a failed payment.
 */
export type OpenDay = {
  day: string;
  installations: number;
  visits: number;
  morningBooked: number;
  afternoonBooked: number;
  installationsTaken: number;
};

/** A paid home check on Operations' page. `candidates` is filled only for who may choose who goes. */
export type VisitRow = {
  id: number;
  requestId: number;
  customerId: number;
  customer: string;
  address: string | null;
  zipCode: string;
  phone: string;
  day: string;
  part: VisitPart;
  state: 'Booked' | 'Done';
  whoGoes: string | null;
  whoGoesId: number | null;
  /** True when the reader is the one who goes. `canEnter` is true once the day has come. */
  yours: boolean;
  canEnter: boolean;
  candidates: { personId: number; name: string; free: boolean }[];
};

/** What the person who went needs to enter the counts and photos on the customer's behalf. */
export type VisitCheck = { visit: VisitRow; homeCheck: HomeCheck };

export type Payment = {
  id: number;
  requestId: number;
  customerId: number;
  customer: string;
  whatFor: string;
  amountCents: number;
  worked: boolean;
  paidAt: string;
};

/**
 * A refund someone asked for. `amountCents` is empty when the policy leaves the amount open, and a
 * refund is never more than `mostCents`. `byPolicy` is true when our refund policy approved it by itself.
 */
export type Refund = {
  id: number;
  requestId: number;
  customerId: number;
  customer: string;
  amountCents: number | null;
  mostCents: number;
  why: string;
  askedBy: string | null;
  askedAt: string;
  state: 'Waiting' | 'Approved' | 'Refused';
  byPolicy: boolean;
  decidedBy: string | null;
  decidedAt: string | null;
  decidedWhy: string | null;
  approvedCents: number | null;
  paidAt: string | null;
  paidBy: string | null;
  /** What the reader may do now. The backend checks again. */
  youMayDecide: boolean;
  youMayPay: boolean;
  /** The ticket it was asked in. Empty for a refund after a cancellation. */
  ticketId: number | null;
  /** True when a customer support role approved it alone: at most $100 for one customer in all. */
  withinLimit: boolean;
};

/** A refund as its customer sees it. */
export type MyRefund = { state: 'Waiting' | 'Approved' | 'Refused'; approvedCents: number | null; decidedWhy: string | null; paidAt: string | null };

/** The signed agreement, word for word. The signature is a typed name, a small picture, or both. */
export type SignedAgreement = {
  requestId: number;
  customer: string;
  termsVersion: number;
  text: string;
  signedName: string | null;
  /** The drawn signature, as a picture the page can show. */
  signatureImage: string | null;
  signedAt: string;
};

export type ReceiptLine = { what: string; amountCents: number; at: string };

/** The customer's receipt: what they paid, and what we paid back. */
export type Receipt = { requestId: number; customer: string; paid: ReceiptLine[]; paidBack: ReceiptLine[] };

/** The day of the installation on the record. */
export type InstallationDay = {
  day: string;
  state: 'Kept until the payment works' | 'Booked' | 'Given back';
  mayMove: boolean;
  /** Why the customer may pick a new day, while they may. */
  moveWhy?: string | null;
  takenAt: string;
  heldUntil: string | null;
  freedAt: string | null;
};

/** What a customer needs to say yes: the days, the agreement, and what they pay now. */
export type Signing = {
  quoteId: number;
  days: string[];
  /** A day we keep for them after a payment that failed, and until when. */
  keptDay: string | null;
  keptUntil: string | null;
  text: string;
  addressNeeded: boolean;
  payNowCents: number;
  /** Why they can't sign right now, in plain words. Empty when they can. */
  whyNot: string | null;
};

/** After signing, on the customer's own page. `fullRefund` is what cancelling gives back today. */
export type Signed = {
  day: string;
  signedAt: string;
  paidCents: number;
  canCancel: boolean;
  fullRefund: boolean;
  freeUntil: string;
  refunds: MyRefund[];
};

/** A request that is signed and paid, and waits for a project specialist. */
export type NewProject = {
  requestId: number;
  customerId: number;
  customer: string;
  address: string | null;
  zipCode: string;
  since: string;
  day: string;
  totalCents: number;
  paidCents: number;
};

export type TermsVersion = {
  id: number;
  version: number;
  text: string;
  validFrom: string;
  writtenBy: string | null;
  writtenAt: string;
  /** The version a customer signs today. */
  current: boolean;
};

export type AgreementTermsPage = { versions: TermsVersion[]; youMayWrite: boolean; today: string };

export type RequestRecord = {
  id: number;
  homeId: number;
  picked: string;
  arrived: string;
  heardFrom: string | null;
  status: string;
  whoHasIt: string;
  waitingFor: string | null;
  statuses: StatusRow[];
  callAt: string | null;
  callWords: string | null;
  toDo: string | null;
  late: boolean;
  /** The customer's answer to "When is a good time?", while we still have to agree a time. */
  answered: string | null;
  calls: Call[];
  requirements: Requirements | null;
  actions: SalesAction[];
  seen: Seen;
  /** The list and photos, from the moment the private link was emailed. */
  homeCheck: HomeCheck | null;
  visit: StaffVisit | null;
  /** Every quote written for this request, oldest first. */
  quotes: Quote[];
  /** Filled when the reader may write a quote now. */
  quoteDraft: QuoteDraft | null;
  priceQuestions: PriceQuestion[];
  /** The customer's question about the price that nobody has answered yet. */
  customerQuestion: string | null;
  /** What the customer wrote when the price was too much, until a new quote is sent. */
  fewerRooms?: string | null;
  /** From step 5: the day, the signed agreement, every payment and every refund. */
  installation?: InstallationDay | null;
  agreement?: SignedAgreement | null;
  payments?: Payment[];
  refunds?: Refund[];
  /** From step 6: the project with its order, team, installed smart devices and extras. */
  project?: ProjectView | null;
  /** From "Testing" on: every round of the test list, the fixes, the signed list and the last payment. */
  testing?: TestingOnRecord | null;
};

/** An email we "sent". Nothing leaves the computer: the pages show them instead. */
export type Email = {
  id: number;
  requestId: number | null;
  kind: string;
  address: string;
  subject: string;
  body: string;
  link: string | null;
  sentAt: string;
  /** Whose drawn picture the email shows, such as the installation specialist who is coming. */
  picture?: { name: string; avatar: string | null } | null;
};

export type CustomerRecord = {
  customer: { id: number; firstName: string; lastName: string; phone: string; email: string };
  homes: { id: number; address: string | null; zipCode: string; ownsOrRents: string | null; kind: string | null }[];
  requests: RequestRecord[];
  notes: { id: number; note: string; writtenBy: string; writtenAt: string; fromCustomer: boolean }[];
  emails: Email[];
  timeline: { at: string; what: string; who: string; lastedSeconds: number | null }[];
  /** Customer Service's part: the tickets, the packages and the answers to "Are you happy with your home?". */
  help?: { tickets: TicketPage[]; packages: PackageSold[]; answers: { requestId: number; happy: Happy }[] };
  /** For each finished request: how long it took, split by who we waited for. */
  waits?: { requestId: number; waits: Waits }[];
};

/** A request as its own customer sees it. */
export type MyRequest = {
  id: number;
  picked: string;
  arrived: string;
  zipCode: string;
  status: string;
  reason: string | null;
  forYou: string;
  callAt: string | null;
  callWords: string | null;
  /** True while we wait for a good time to call. `yourAnswer` is what they told us. */
  asksForATime: boolean;
  yourAnswer: string | null;
  requirements: Requirements | null;
  /** Their rooms and photos, while we wait for them or for our visit. */
  homeCheck: HomeCheck | null;
  /** While the status is "Visit requested" or "Visit booked". */
  visit: MyVisit | null;
  /** While the status is "Quote sent". */
  quote: MyQuote | null;
  /** Their question about the price, until we have answered it. */
  yourQuestion: string | null;
  /** True while we write them a price with fewer rooms. */
  askedForFewerRooms?: boolean;
  /** While the status is "Quote sent": what they need to say yes. */
  signing?: Signing | null;
  /** From the moment they signed: their day, what they paid, and what cancelling gives back. */
  signed?: Signed | null;
  /** From "Signed and paid" on: the day, who is coming, what arrived, extras and the list of things to try. */
  installing?: MyInstalling | null;
  /** From "Testing" on: the test list, the fixes, the signature and the last payment. */
  testing?: MyTesting | null;
};

// ---------------------------------------------------------------- Step 6: the project, the order, the installation

/** Someone on a project or a job. `avatar` is three numbers a drawing is made from: never a real photo. */
export type ProjectPerson = { id: number; name: string; role: string; avatar: string | null };

export type ProjectIssue = {
  id: number;
  kind: 'Risk' | 'Problem';
  what: string;
  whatWeDo: string;
  state: 'Open' | 'Solved';
  addedBy: string;
  addedAt: string;
  solvedBy: string | null;
  solvedAt: string | null;
};

/** One line of a project's plan: the order, the arrival, the team, the day, the email. */
export type PlanStep = { what: string; state: string; done: boolean };

/** A row of "My projects". `due` is what has to be done next. */
export type ProjectListed = {
  requestId: number;
  customerId: number;
  customer: string;
  address: string | null;
  status: string;
  waitingFor: string | null;
  day: string | null;
  runBy: string;
  yours: boolean;
  due: string | null;
  late: boolean;
};

/** Someone who can be chosen for an installation. `thatWeek` is in how many other homes they install that week. */
export type Candidate = {
  id: number;
  name: string;
  role: string;
  crew: string;
  leads: boolean;
  free: boolean;
  whyNot: string | null;
  thatWeek: number;
};

export type OrderLine = { id: number | null; pieceKey: string; piece: string; howMany: number; arrived: number };

export type OrderOnRecord = {
  id: number;
  orderedAt: string;
  placedBy: string;
  arrivedAt: string | null;
  lines: OrderLine[];
  billCents: number | null;
  billPaidAt: string | null;
};

/** A smart device we installed: in which room, and what it controls. */
export type InstalledPiece = {
  id: number;
  roomId: number;
  room: string;
  pieceKey: string;
  piece: string;
  howMany: number;
  controls: string;
  installedBy: string;
  installedAt: string;
  removedAt: string | null;
  removedWhy: string | null;
};

/** An extra ("Added": only with the customer's written yes), or a smart device we couldn't install ("Taken out"). */
export type Extra = {
  id: number;
  kind: 'Added' | 'Taken out';
  pieceKey: string;
  piece: string;
  howMany: number;
  priceCents: number;
  totalCents: number;
  why: string | null;
  offeredBy: string;
  offeredAt: string;
  answer: 'Yes' | 'No' | null;
  signedName: string | null;
  signatureImage: string | null;
  answeredAt: string | null;
};

/** The email "… will be with you tomorrow": its words, the day it goes out, and when it went. */
export type Coming = { text: string; sendsOn: string; sentAt: string | null };

export type ProjectAction = 'take-over' | 'ask-for-order' | 'order-late' | 'issues' | 'schedule-installation' | 'close';

/** The project page. `actions` are what the reader may do now. */
export type ProjectView = {
  requestId: number;
  customerId: number;
  customer: string;
  address: string | null;
  phone: string;
  status: string;
  waitingFor: string | null;
  day: string | null;
  mayMove: boolean;
  moveWhy: string | null;
  runBy: string;
  yours: boolean;
  startedAt: string;
  closedAt: string | null;
  due: string | null;
  late: boolean;
  plan: PlanStep[];
  people: ProjectPerson[];
  issues: ProjectIssue[];
  orderAskedAt: string | null;
  order: OrderOnRecord | null;
  pieces: InstalledPiece[];
  extras: Extra[];
  lastPaymentCents: number;
  coming: Coming | null;
  actions: ProjectAction[];
  seen: Seen;
  teamAskedAt: string | null;
};

/** A row of Supply Chain's "Orders": to place, waiting for the supplier, or arrived. */
export type OrderRow = {
  requestId: number;
  customerId: number;
  customer: string;
  day: string | null;
  state: 'To place' | 'Waiting for the supplier' | 'Arrived';
  askedAt: string | null;
  askedBy: string | null;
  orderId: number | null;
  orderedAt: string | null;
  arrivedAt: string | null;
  lines: OrderLine[];
  billCents: number | null;
  billPaidAt: string | null;
  seen: Seen;
  youMayWork: boolean;
};

export type DayAway = { id: number; personId: number; name: string; day: string; reason: string };

export type DaysAwayPage = { away: DayAway[]; people: { id: number; name: string; crew: string | null }[]; youMayEnter: boolean };

export type CalendarInstallation = {
  requestId: number;
  customerId: number;
  customer: string;
  address: string | null;
  status: string;
  team: ProjectPerson[];
  needsSomeone: boolean;
  mayMove: boolean;
  moveWhy: string | null;
  youMayChoose: boolean;
  youMayTellTheCustomer: boolean;
  candidates: Candidate[];
};

/** An installation that waits for its team. `askedAt` is empty when it is late and nobody scheduled it yet. */
export type InstallationToSchedule = {
  day: string;
  askedAt: string | null;
  askedBy: string | null;
  late: boolean;
  installation: CalendarInstallation;
};

export type CalendarDay = {
  day: string;
  installations: CalendarInstallation[];
  visits: { id: number; customerId: number; customer: string; part: string; whoGoes: string | null }[];
  away: DayAway[];
};

export type InstallationCalendar = { today: string; days: CalendarDay[] };

export type JobRow = {
  requestId: number;
  customerId: number;
  customer: string;
  address: string | null;
  phone: string;
  day: string;
  status: string;
  yourRole: string;
  yours: boolean;
  today: boolean;
  team: ProjectPerson[];
  /** What is due while the customer tests, and while something is to fix. */
  toDo?: string | null;
  late?: boolean;
};

/** What the Job page saw: it goes back with every action, so nothing is installed twice. */
export type JobSeen = { statusId: number; changes: number };

export type Bought = { pieceKey: string; piece: string; howMany: number; installed: number };

export type SuggestedPiece = { pieceKey: string; piece: string; howMany: number; controls: string };

export type JobRoom = { id: number; name: string; outside: boolean; suggested: SuggestedPiece[]; installed: InstalledPiece[] };

export type JobAction = 'start' | 'nobody-home' | 'pieces' | 'extra' | 'unsafe-outlet' | 'hub-moved' | 'note' | 'finish' | 'call' | 'answers' | 'plan-fix' | 'do-fix';

/** The Job page of an installation. */
export type JobView = {
  requestId: number;
  customerId: number;
  customer: string;
  address: string | null;
  phone: string;
  day: string | null;
  status: string;
  yours: boolean;
  today: boolean;
  team: ProjectPerson[];
  requirements: Requirements | null;
  bought: Bought[];
  rooms: JobRoom[];
  hubRoomId: number | null;
  extras: Extra[];
  canAdd: Piece[];
  toTry: Requirements['wants'];
  never: string[];
  lastPaymentCents: number;
  actions: JobAction[];
  seen: JobSeen;
  whyNotFinish: string | null;
  /** From "Testing" on: the test list with every round and the fixes, and what is due. */
  testing?: TestingOnRecord | null;
  toDo?: string | null;
};

/** The installation on the customer's own page, from "Signed and paid" on. */
export type MyInstalling = {
  day: string | null;
  mayMove: boolean;
  moveWhy: string | null;
  /** True when cancelling gives everything back, because we couldn't come. */
  moneyBack: boolean;
  days: string[];
  whoComes: ProjectPerson[];
  orderedAt: string | null;
  arrivedAt: string | null;
  order: OrderLine[];
  extras: Extra[];
  pieces: InstalledPiece[];
  toTry: Requirements['wants'];
  lastPaymentCents: number;
};

// ---------------------------------------------------------------- Step 7: the test list, the fixes and the last payment

/** One line of the test list. `takenOut` is something we couldn't make work: it is not charged, and needs no Yes. */
export type TestLine = { wantId: number; what: string; howToTry: string; takenOut: boolean };

export type TestAnswer = { wantId: number; works: boolean; comment: string | null };

/** One time the list was sent. `enteredBy` is the installation specialist who typed it with the customer on the phone. */
export type TestRound = { round: number; answeredAt: string; enteredBy: string | null; answers: TestAnswer[] };

export type FixOutcome = 'Fixed' | 'Replaced a smart device' | 'Took it out';

/** A fix: why, when we go back and who goes, and what we did. `time` is a time of day, such as "17:30". */
export type Fix = {
  id: number;
  requestId: number;
  answerId: number | null;
  why: string;
  createdAt: string;
  day: string | null;
  time: string | null;
  whoGoesId: number | null;
  whoGoes: string | null;
  whatWeDid: string | null;
  outcome: FixOutcome | null;
  wantId: number | null;
  doneBy: string | null;
  doneAt: string | null;
  /** The ticket Customer Service handed to Operations, after the home was finished. */
  ticketId: number | null;
};

export type SignedTestList = {
  round: number;
  signedName: string | null;
  signatureImage: string | null;
  signedAt: string;
  lastPaymentCents: number;
  freeHelpUntil: string;
  warrantyUntil: string;
};

export type PaymentPart = { position: number; dueDay: string; amountCents: number; paidAt: string | null };

export type PaymentPlan = { wholeCents: number; agreedBy: string; agreedAt: string; parts: PaymentPart[] };

/** The last payment. `nextCents` is what the pretend button pays now: all that is open, or the next part. */
export type LastPaymentMoney = {
  lastPaymentCents: number;
  paidCents: number;
  openCents: number;
  nextCents: number;
  plan: PaymentPlan | null;
};

/** Step 7 on the customer's own page. `nextRound` goes back with the answers, so a double click sends them once. */
export type MyTesting = {
  lines: TestLine[];
  rounds: TestRound[];
  fixes: Fix[];
  canAnswer: boolean;
  nextRound: number;
  canSign: boolean;
  lastPaymentCents: number;
  signed: SignedTestList | null;
  money: LastPaymentMoney | null;
  askedForSomethingNew: boolean;
};

/** Step 7 on the customer's record and on the job page. */
export type TestingOnRecord = {
  lines: TestLine[];
  rounds: TestRound[];
  fixes: Fix[];
  signed: SignedTestList | null;
  money: LastPaymentMoney | null;
};

/** The signed list as the customer opens and prints it. */
export type SignedListPage = {
  requestId: number;
  customer: string;
  address: string | null;
  lines: TestLine[];
  rounds: TestRound[];
  signed: SignedTestList;
};

/** A row of Finance's "Last payments". `toDo` is empty while nothing is due. */
export type LastPaymentRow = {
  requestId: number;
  customerId: number;
  customer: string;
  phone: string;
  signedAt: string;
  daysOpen: number;
  money: LastPaymentMoney;
  calls: number;
  lastCallAt: string | null;
  toDo: string | null;
  late: boolean;
  mayCall: boolean;
  mayAgreeParts: boolean;
};

/** A customer Operations handed over to Customer Service. */
export type HandedCustomer = {
  requestId: number;
  customerId: number;
  customer: string;
  address: string | null;
  phone: string;
  email: string;
  finishedAt: string;
  freeHelpUntil: string;
  warrantyUntil: string;
  freeHelpNow: boolean;
  warrantyNow: boolean;
  pieces: number;
  rooms: number;
  openCents: number;
};

export type SupplierBill = {
  id: number;
  orderId: number;
  requestId: number;
  customerId: number;
  customer: string;
  amountCents: number;
  createdAt: string;
  paidAt: string | null;
  paidBy: string | null;
  youMayPay: boolean;
};

/** The outlet guide: three columns, each with its machines and the one rule we follow for them. */
export type OutletGuide = { columns: { behaviour: string; rule: string; machines: { id: number; name: string }[] }[] };

export type DemoState = {
  key: string;
  /** The step of Maya's journey, 0 to 9, as the strip counts them. `null` for the busy week. */
  step: number | null;
  name: string;
  /** "Jan 26, 3:00 pm" */
  day: string;
};

export type Question = {
  ticketId: number;
  name: string;
  email: string;
  text: string;
  arrived: string;
  status: string;
  whoHasIt: string;
  waitingFor: string | null;
};

export type ChatWeek = {
  weekStarts: string;
  opened: number;
  leftDetails: number;
  leftWithoutDetails: number;
  outsideArea: number;
};

export type CompanyClock = {
  now: string;
  today: string;
  workingDay: boolean;
  startedAs: string | null;
  /** The next day with an installation after today, or null when none is planned. */
  nextInstallationDay: string | null;
  /** The first working day after a finished home's free help ends, the nearest one after today, or null. */
  afterFreeHelp: string | null;
  /** The same for a finished home's warranty. */
  afterWarranty: string | null;
};

// Steps 8 and 9: tickets, support packages, and "Are you happy with your home?"

/** What a ticket's page showed when a button was pressed, so a double click never answers twice. */
export type TicketSeen = { statusId: number; changes: number };

export type TicketKind = 'Question' | 'Something we installed' | 'Not happy';

export type TicketStatus = {
  id: number;
  status: string;
  since: string;
  whoHasIt: string;
  waitingFor: string | null;
  reason: string | null;
  /** Empty for the last row of a ticket that is over. */
  lastedSeconds: number | null;
};

/** One message. `ours` is true when one of our people wrote it. */
export type TicketMessage = { id: number; ours: boolean; by: string; role: string | null; text: string; at: string };

/** A row of Customer Service's "Tickets". */
export type TicketRow = {
  ticketId: number;
  customerId: number | null;
  from: string;
  fromContactForm: boolean;
  /** The ticket's kind, or "From the contact form". */
  kind: string;
  firstWords: string;
  opened: string;
  status: string;
  since: string;
  whoHasIt: string;
  waitingFor: string | null;
  packageName: string | null;
  care: boolean;
  yours: boolean;
};

export type ReadyAnswer = { title: string; text: string };

export type RefundRoom = { limitCents: number; hadCents: number; aloneCents: number; mostCents: number };

export type Lesson = {
  id: number;
  /** The ticket and the customer's first words: only for readers who may see tickets. */
  ticketId: number | null;
  about: string | null;
  whatHappened: string;
  whatWeDo: string;
  toldBy: string;
  toldAt: string;
  takenUp: { department: string; by: string; at: string }[];
  youMayTakeUp: boolean;
};

/** The rest of the customer's record, beside the ticket. */
export type TicketBeside = {
  phone: string;
  address: string | null;
  freeHelpUntil: string | null;
  warrantyUntil: string | null;
  freeHelpNow: boolean;
  warrantyNow: boolean;
  packageName: string | null;
  pieces: InstalledPiece[];
  fixed: Fix[];
  setUp: string[];
  otherTickets: { ticketId: number; firstWords: string; status: string; opened: string }[];
};

export type TicketAction = 'take' | 'take-over' | 'answer' | 'call' | 'to-operations' | 'refund' | 'lesson';

/** A ticket's page for Customer Service. A ticket from the contact form has no customer and nothing beside it. */
export type TicketPage = {
  ticketId: number;
  fromContactForm: boolean;
  customerId: number | null;
  requestId: number | null;
  name: string;
  email: string;
  /** The ticket's kind, or "From the contact form". */
  kind: string;
  opened: string;
  status: string;
  whoHasIt: string;
  waitingFor: string | null;
  yours: boolean;
  statuses: TicketStatus[];
  messages: TicketMessage[];
  calls: Call[];
  visits: Fix[];
  refunds: Refund[];
  refundRoom: RefundRoom | null;
  lesson: Lesson | null;
  beside: TicketBeside | null;
  readyAnswers: ReadyAnswer[];
  rule: string | null;
  actions: TicketAction[];
  seen: TicketSeen;
};

/** A ticket in the list on the customer's own page. */
export type MyTicket = {
  id: number;
  requestId: number;
  kind: TicketKind;
  status: string;
  opened: string;
  since: string;
  firstWords: string;
  waitingFor: string | null;
};

export type TicketVisit = {
  why: string;
  day: string | null;
  time: string | null;
  whoGoes: string | null;
  whatWeDid: string | null;
  doneAt: string | null;
};

/** A ticket's own page for whoever asked: the customer, or the asker of a contact-form question. */
export type Conversation = {
  id: number;
  kind: TicketKind;
  status: string;
  reason: string | null;
  opened: string;
  since: string;
  messages: TicketMessage[];
  visits: TicketVisit[];
  /** True only when we answered: only the asker says it is solved. */
  canSolve: boolean;
  writeLabel: string;
  seen: TicketSeen;
  says: string | null;
};

export type PackageOffer = {
  id: number;
  key: string;
  name: string;
  priceCents: number;
  whatIsInIt: string;
  answeredFirst: boolean;
  yearlyReview: boolean;
};

export type MyPackage = {
  id: number;
  key: string;
  name: string;
  priceCents: number;
  startedAt: string;
  paidUntil: string;
  /** False when the month that was paid is over. */
  paidNow: boolean;
  nextReviewOn: string | null;
  months: { from: string; until: string; amountCents: number; paidAt: string }[];
};

/** "Are you happy with your home?": whether we asked, and what the customer answered. */
export type Happy = { asked: boolean; askedAt: string | null; happy: boolean | null; words: string | null; answeredAt: string | null };

export type HelpHome = {
  requestId: number;
  address: string | null;
  freeHelpUntil: string;
  warrantyUntil: string;
  freeHelpNow: boolean;
  warrantyNow: boolean;
  /** Whether a team member answers a question now: in the first 30 days, or with a package. */
  personalHelp: boolean;
  happy: Happy;
};

/** Everything the Help part of the customer's page shows. `says` is what the page answers after a change. */
export type MyHelp = {
  homes: HelpHome[];
  yourPackage: MyPackage | null;
  offers: PackageOffer[];
  tickets: MyTicket[];
  safety: string;
  says: string | null;
};

/** A package on Customer Service's list. */
export type PackageSold = {
  id: number;
  customerId: number;
  customer: string;
  phone: string;
  name: string;
  priceCents: number;
  startedAt: string;
  paidUntil: string;
  paidNow: boolean;
  nextReviewOn: string | null;
  reviewDue: boolean;
  endedAt: string | null;
  monthsPaid: number;
  youMayCall: boolean;
};

/** One answer on "What customers say". `customerId` is filled only for a reader who may open records. */
export type CustomerSaid = {
  firstName: string;
  happy: boolean;
  words: string | null;
  answeredAt: string;
  journeyDays: number;
  customerId: number | null;
};

export type AnswersOfTheWeek = {
  weekStarts: string;
  weekEnds: string;
  thisWeek: CustomerSaid[];
  earlier: CustomerSaid[];
  asked: number;
  notAnswered: number;
};

/** A help article as its editor sees it: paragraphs of `body` are separated by an empty line. */
export type ArticleToEdit = {
  id: number;
  slug: string;
  title: string;
  category: string;
  summary: string;
  body: string;
  keywords: string;
  updatedOn: string;
};

export type ArticleText = { title: string; category: string; summary: string; body: string; keywords: string };

// ---------------------------------------------------------------- Part 8: People, Security and the weekly results

/** One line of "Who is who": what everyone in the company may see about a person. */
export type PersonCard = { id: number; name: string; workEmail: string; roles: string | null; departments: string | null; avatar: string | null };

export type CompanySeat = { title: string; genericRole: string; people: { id: number; name: string }[] };

/** "The company": every department with its teams and roles, and who fills each role today. */
export type Company = {
  people: number;
  departments: { key: string; name: string; people: number; leaders: CompanySeat[]; teams: { name: string; roles: CompanySeat[] }[] }[];
};

/** One step of a person's roles. A promotion is a new step. `to` is the day it ended. */
export type RoleStep = {
  assignmentId: number;
  roleId: number;
  title: string;
  department: string;
  from: string;
  to: string | null;
  approvedBy: string | null;
  now: boolean;
  promotedTo: string | null;
};

/** A role, a promotion, the end of a role or a raise that one person proposed and another decides. */
export type PeopleChange = {
  id: number;
  kind: 'Role' | 'Promotion' | 'End of a role' | 'Raise';
  personId: number;
  person: string;
  what: string;
  pay: string | null;
  why: string;
  proposedBy: string;
  proposedAt: string;
  state: 'Waiting' | 'Approved' | 'Refused';
  decidedBy: string | null;
  decidedAt: string | null;
  whoDecides: string;
  youMayDecide: boolean;
};

export type PeopleChanges = { waiting: PeopleChange[]; decided: PeopleChange[] };

/** A person's page: the part everyone sees, and what this reader may open besides it. */
export type PersonPage = {
  id: number;
  name: string;
  workEmail: string;
  avatar: string | null;
  you: boolean;
  roles: RoleStep[];
  training: { skill: string; learnedOn: string }[];
  may: { privateData: boolean; pay: boolean; daysAway: boolean; changeRoles: boolean; changePay: boolean };
  rolesToGive: { id: number; title: string; department: string }[];
  waiting: PeopleChange[];
};

export type PrivateData = { address: string | null; phone: string | null; emergencyContact: string | null };

export type EmploymentPeriod = {
  id: number;
  type: 'Full-time' | 'Part-time' | 'Contract';
  hourlyPayCents: number;
  hoursAWeek: number;
  from: string;
  to: string | null;
  approvedBy: string | null;
  now: boolean;
};

export type PersonPay = { employment: EmploymentPeriod[]; roleFromCents: number | null; roleToCents: number | null; lowestCents: number };

export type DayAwayRow = { id: number; personId: number; name: string; day: string; reason: string };

/** "My page": a person's whole own record, their team's days away, and the changes that wait for them. */
export type MyPage = {
  page: PersonPage;
  privateData: PrivateData;
  pay: PersonPay;
  daysAway: DayAwayRow[];
  team: { name: string; away: DayAwayRow[] } | null;
  toDecide: PeopleChange[];
};

export type ProposeChange = {
  kind: PeopleChange['kind'];
  personId: number;
  roleId?: number;
  assignmentId?: number;
  employmentType?: string;
  hourlyPayCents?: number;
  hoursAWeek?: number;
  toDay?: string;
  why: string;
};

export type RoleAccess = { title: string; department: string; team: string | null; permissions: string[] };

export type SignedInRow = { id: number; accountId: number; name: string; email: string; roles: string | null; since: string; until: string; you: boolean };

export type HistoryLine = { id: number; at: string; who: string; role: string | null; what: string; record: string | null; refused: boolean };

export type HistoryPage = { lines: HistoryLine[]; page: number; pages: number; found: number };

export type HistoryFilters = { who: string; role: string; what: string; day: string; refused: boolean; page: number };

export type Incident = {
  id: number;
  whatHappened: string;
  happenedAt: string;
  whatWeDid: string | null;
  enteredBy: string;
  enteredAt: string;
  closedBy: string | null;
  closedAt: string | null;
};

/** One week of the results, from its Monday. */
export type ResultsWeek = { from: string; to: string; asked: number; gotAPrice: number; signed: number; finished: number; closed: number };

export type ResultsMoney = { salesSignedCents: number; paymentsCents: number; refundsCents: number; supplierBillsCents: number };

/** How long customers waited, split by who we waited for. For several homes each number is their average. */
export type Waits = {
  homes: number;
  seconds: number;
  inWords: string;
  by: { who: string; seconds: number; inWords: string }[];
  longest: { status: string; seconds: number; from: string; to: string; overAWeekend: boolean } | null;
};

export type Goal = { id: number; measure: string; what: string; today: number; howMuch: number; byWhen: string; thisWeek: number; setBy: string | null };

export type Results = {
  week: ResultsWeek;
  weekBefore: ResultsWeek;
  closedWhy: { reason: string; howMany: number }[];
  closedWhyBefore: { reason: string; howMany: number }[];
  money: ResultsMoney;
  moneyBefore: ResultsMoney;
  waits: Waits | null;
  goals: Goal[];
  weeks: ResultsWeek[];
  thisWeek: string;
  youMaySetGoals: boolean;
};

/** The backend said no, or couldn't be reached. `status` 0 means it couldn't be reached. */
export class ApiError extends Error {
  constructor(
    public status: number,
    message: string,
  ) {
    super(message);
  }
}

function cookie(name: string): string | null {
  const found = document.cookie.split('; ').find((part) => part.startsWith(name + '='));
  return found ? decodeURIComponent(found.slice(name.length + 1)) : null;
}

// The sign-in can run out, or be ended by Security, while a page is open. `SessionProvider` listens here.
let sessionEnded: () => void = () => {};

/** Calls `listener` when a page can't be read because nobody is signed in anymore. Gives back how to stop. */
export function onSessionEnded(listener: () => void): () => void {
  sessionEnded = listener;
  return () => {
    if (sessionEnded === listener) sessionEnded = () => {};
  };
}

async function send<T>(method: 'GET' | 'POST' | 'DELETE', path: string, headers: Record<string, string>, body?: BodyInit): Promise<T> {
  headers.Accept = 'application/json';
  if (method !== 'GET') {
    // The backend gives the website a token in a cookie. Sending it back proves the request is ours.
    const token = cookie('XSRF-TOKEN');
    if (token) headers['X-XSRF-TOKEN'] = token;
  }
  let response: Response;
  let text: string;
  try {
    response = await fetch(path, { method, headers, credentials: 'same-origin', body });
    text = await response.text();
  } catch {
    throw new ApiError(0, "We can't reach Homeification right now. Please try again in a moment.");
  }
  let data: unknown = null;
  let readable = true;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    readable = false;
  }
  if (!response.ok || !readable) {
    // Only for reading: what someone typed in a form stays on the page, with the reason beside it.
    if (response.status === 401 && method === 'GET') sessionEnded();
    const message =
      data && typeof data === 'object' && 'message' in data && typeof data.message === 'string'
        ? data.message
        : 'Something went wrong. Please try again.';
    throw new ApiError(response.status, message);
  }
  return data as T;
}

function request<T>(method: 'GET' | 'POST' | 'DELETE', path: string, body?: unknown): Promise<T> {
  return body === undefined
    ? send(method, path, {})
    : send(method, path, { 'Content-Type': 'application/json' }, JSON.stringify(body));
}

/** Sends files, with a few plain fields beside them. The browser writes the multipart header itself. */
function upload<T>(path: string, fields: Record<string, string>, files: File[]): Promise<T> {
  const form = new FormData();
  for (const [name, value] of Object.entries(fields)) form.append(name, value);
  for (const file of files) form.append('files', file, file.name);
  return send('POST', path, {}, form);
}

function photoFields(kind: PhotoKind, roomId: number | null): Record<string, string> {
  return roomId === null ? { kind } : { kind, roomId: String(roomId) };
}

export const api = {
  session: () => request<Session>('GET', '/api/session'),
  signIn: (email: string, password: string) => request<Session>('POST', '/api/session', { email, password }),
  signInAsDemo: (key: string) => request<Session>('POST', '/api/session/demo', { key }),
  signOut: () => request<Session>('DELETE', '/api/session'),
  journeyNow: () => request<JourneyNow>('GET', '/api/demo-journey'),
  demoAccounts: () => request<DemoAccount[]>('GET', '/api/demo-accounts'),
  portal: (key: string) => request<Portal>('GET', `/api/portals/${encodeURIComponent(key)}`),
  accounts: () => request<AccountSummary[]>('GET', '/api/security/accounts'),
  testResults: () => request<TestResult[]>('GET', '/api/technology/test-results'),

  // The public pages
  chatbot: () => request<ChatbotStart>('GET', '/api/chatbot'),
  openChat: (picked: string) => request<ChatbotAnswer>('POST', '/api/chatbot/chats', { picked }),
  checkZipCode: (zipCode: string) => request<ChatbotAnswer>('POST', '/api/chatbot/zip-code', { zipCode }),
  leaveDetails: (details: Details) => request<ChatbotAnswer>('POST', '/api/chatbot/details', details),
  helpArticles: (query: string) =>
    request<ArticleSummary[]>('GET', '/api/help/articles' + (query ? '?q=' + encodeURIComponent(query) : '')),
  helpArticle: (slug: string) => request<Article>('GET', `/api/help/articles/${encodeURIComponent(slug)}`),
  contact: (name: string, email: string, text: string) => request<Said>('POST', '/api/contact', { name, email, text }),

  // The customer's own page
  myRequests: () => request<MyRequest[]>('GET', '/api/my/requests'),
  myEmails: () => request<Email[]>('GET', '/api/my/emails'),
  goodTime: (requestId: number, text: string) =>
    request<MyRequest[]>('POST', `/api/my/requests/${requestId}/good-time`, { text }),

  // Step 4 on the customer's own page. Each one answers with their requests as they are afterwards.
  homeCheckGuide: () => request<HomeCheckGuide>('GET', '/api/home-check-guide'),
  saveMyRooms: (requestId: number, rooms: RoomEntry[]) =>
    request<MyRequest[]>('POST', `/api/my/requests/${requestId}/rooms`, { rooms }),
  uploadMyPhotos: (requestId: number, kind: PhotoKind, roomId: number | null, files: File[]) =>
    upload<MyRequest[]>(`/api/my/requests/${requestId}/photos`, photoFields(kind, roomId), files),
  removeMyPhoto: (requestId: number, photoId: number) =>
    request<MyRequest[]>('DELETE', `/api/my/requests/${requestId}/photos/${photoId}`),
  sendMyList: (requestId: number, rooms: RoomEntry[]) =>
    request<MyRequest[]>('POST', `/api/my/requests/${requestId}/send-list`, { rooms }),
  wantAVisit: (requestId: number) => request<MyRequest[]>('POST', `/api/my/requests/${requestId}/want-visit`),
  checkMyself: (requestId: number) => request<MyRequest[]>('POST', `/api/my/requests/${requestId}/own-check`),
  /** Books the visit and pays the $199 with the pretend payment. `paymentWorks` false tries a payment that fails. */
  bookMyVisit: (requestId: number, day: string, part: VisitPart, paymentWorks: boolean) =>
    request<MyRequest[]>('POST', `/api/my/requests/${requestId}/visit`, { day, part, paymentWorks }),
  askAboutMyPrice: (requestId: number, text: string) =>
    request<MyRequest[]>('POST', `/api/my/requests/${requestId}/question`, { text }),
  sayNo: (requestId: number, reason: string) =>
    request<MyRequest[]>('POST', `/api/my/requests/${requestId}/say-no`, { reason }),

  // Step 5 on the customer's own page
  askForFewerRooms: (requestId: number, text: string) =>
    request<MyRequest[]>('POST', `/api/my/requests/${requestId}/fewer-rooms`, { text }),
  /** "Yes, go ahead": the day, the signature and the pretend first payment, all at once. */
  sign: (
    requestId: number,
    said: {
      quoteId: number;
      day: string;
      agreed: boolean;
      typedName: string | null;
      drawn: string | null;
      address: string | null;
      paymentWorks: boolean;
    },
  ) => request<MyRequest[]>('POST', `/api/my/requests/${requestId}/sign`, said),
  /** `fullRefund` is what the page told the customer they get back. */
  cancelMyInstallation: (requestId: number, fullRefund: boolean) =>
    request<MyRequest[]>('POST', `/api/my/requests/${requestId}/cancel`, { fullRefund }),
  myAgreement: (requestId: string) =>
    request<SignedAgreement>('GET', `/api/my/requests/${encodeURIComponent(requestId)}/agreement`),
  myReceipt: (requestId: string) => request<Receipt>('GET', `/api/my/requests/${encodeURIComponent(requestId)}/receipt`),

  // The private link from an email. It goes in the body, never in an address, so it stays out of logs.
  linkWorks: (token: string) => request<{ valid: boolean }>('POST', '/api/account-links/check', { token }),
  choosePassword: (token: string, password: string) =>
    request<Session>('POST', '/api/account-links/use', { token, password }),
  newLink: (email: string) => request<Said>('POST', '/api/account-links/again', { email }),

  // The admin portal
  customersWaiting: () => request<WaitingRequest[]>('GET', '/api/sales/requests'),
  withTheCustomer: () => request<WaitingRequest[]>('GET', '/api/sales/requests/with-the-customer'),
  waitingTooLong: () => request<WaitingRequest[]>('GET', '/api/sales/requests/late'),
  customerRecord: (id: string) => request<CustomerRecord>('GET', `/api/customers/${encodeURIComponent(id)}/record`),
  /** One of Sales and Marketing's buttons on a request. It answers with the record as it is afterwards. */
  salesAction: (requestId: number, action: string, seen: Seen, more: Record<string, unknown> = {}) =>
    request<CustomerRecord>('POST', `/api/sales/requests/${requestId}/${action}`, { seen, ...more }),
  outletGuide: () => request<OutletGuide>('GET', '/api/product/outlet-guide'),
  addMachine: (name: string, behaviour: string) =>
    request<OutletGuide>('POST', '/api/product/outlet-guide', { name, behaviour }),
  changeMachine: (id: number, name: string, behaviour: string) =>
    request<OutletGuide>('POST', `/api/product/outlet-guide/${id}`, { name, behaviour }),
  removeMachine: (id: number) => request<OutletGuide>('DELETE', `/api/product/outlet-guide/${id}`),
  // Step 4 in the admin portal
  addHomeCheckStep: (whatToDo: string, whatToPhotograph: string) =>
    request<HomeCheckGuide>('POST', '/api/product/home-check-guide', { whatToDo, whatToPhotograph }),
  /** `position` is the step's new place in the order, from 1. */
  changeHomeCheckStep: (id: number, whatToDo: string, whatToPhotograph: string, position: number) =>
    request<HomeCheckGuide>('POST', `/api/product/home-check-guide/${id}`, { whatToDo, whatToPhotograph, position }),
  removeHomeCheckStep: (id: number) => request<HomeCheckGuide>('DELETE', `/api/product/home-check-guide/${id}`),
  priceGuide: () => request<PriceGuide>('GET', '/api/product/price-guide'),
  addPiece: (name: string, unit: string, priceCents: number) =>
    request<PriceGuide>('POST', '/api/product/price-guide', { name, unit, priceCents }),
  changePiece: (id: number, name: string, unit: string, priceCents: number, sold: boolean) =>
    request<PriceGuide>('POST', `/api/product/price-guide/${id}`, { name, unit, priceCents, sold }),
  priceQuestions: () => request<PriceQuestion[]>('GET', '/api/product/questions'),
  answerPriceQuestion: (id: number, answer: string) =>
    request<PriceQuestion[]>('POST', `/api/product/questions/${id}/answer`, { answer }),
  quotesToCheck: () => request<QuoteToCheck[]>('GET', '/api/sales/quotes/to-check'),
  quotesLate: () => request<WaitingRequest[]>('GET', '/api/sales/quotes/late'),
  /** The sales manager's check of a quote above $5,000: it is sent. It answers with the customer's record. */
  checkQuote: (quoteId: number) => request<CustomerRecord>('POST', `/api/sales/quotes/${quoteId}/check`),
  sendQuoteBack: (quoteId: number, why: string) =>
    request<CustomerRecord>('POST', `/api/sales/quotes/${quoteId}/send-back`, { why }),
  openDays: () => request<OpenDay[]>('GET', '/api/operations/open-days'),
  changeOpenDay: (day: string, installations: number, visits: number) =>
    request<OpenDay[]>('POST', `/api/operations/open-days/${day}`, { installations, visits }),
  visits: () => request<VisitRow[]>('GET', '/api/operations/visits'),
  chooseWhoGoes: (visitId: number, personId: number) =>
    request<VisitRow[]>('POST', `/api/operations/visits/${visitId}/who-goes`, { personId }),
  visitCheck: (visitId: number) => request<VisitCheck>('GET', `/api/operations/visits/${visitId}`),
  saveVisitRooms: (visitId: number, rooms: RoomEntry[]) =>
    request<VisitCheck>('POST', `/api/operations/visits/${visitId}/rooms`, { rooms }),
  uploadVisitPhotos: (visitId: number, kind: PhotoKind, roomId: number | null, files: File[]) =>
    upload<VisitCheck>(`/api/operations/visits/${visitId}/photos`, photoFields(kind, roomId), files),
  removeVisitPhoto: (visitId: number, photoId: number) =>
    request<VisitCheck>('DELETE', `/api/operations/visits/${visitId}/photos/${photoId}`),
  /** The visit is done: the list and photos are saved, and the request goes on as "Photos received". */
  finishVisit: (visitId: number, rooms: RoomEntry[]) =>
    request<VisitRow[]>('POST', `/api/operations/visits/${visitId}/done`, { rooms }),
  payments: () => request<Payment[]>('GET', '/api/finance/payments'),
  // Step 5 in the admin portal
  refundsForFinance: () => request<Refund[]>('GET', '/api/finance/refunds'),
  payRefund: (refundId: number) => request<Refund[]>('POST', `/api/finance/refunds/${refundId}/pay`),
  refundsToDecide: () => request<Refund[]>('GET', '/api/service/refunds'),
  decideRefund: (refundId: number, approve: boolean, amountCents: number | null, why: string) =>
    request<Refund[]>('POST', `/api/service/refunds/${refundId}/decide`, { approve, amountCents, why }),
  newProjects: () => request<NewProject[]>('GET', '/api/projects/new'),
  agreementTerms: () => request<AgreementTermsPage>('GET', '/api/legal/agreement-terms'),
  addAgreementTerms: (text: string, validFrom: string) =>
    request<AgreementTermsPage>('POST', '/api/legal/agreement-terms', { text, validFrom }),
  // Step 6: the project, the order and the installation
  projects: () => request<ProjectListed[]>('GET', '/api/projects'),
  project: (requestId: string) => request<ProjectView>('GET', `/api/projects/${encodeURIComponent(requestId)}`),
  /** One of the project page's buttons. It answers with the project as it is afterwards. */
  projectAction: (requestId: number, action: string, more: Record<string, unknown> = {}) =>
    request<ProjectView>('POST', `/api/projects/${requestId}/${action}`, more),
  orders: () => request<OrderRow[]>('GET', '/api/operations/orders'),
  placeOrder: (requestId: number, seen: Seen, billCents: number) =>
    request<OrderRow[]>('POST', `/api/operations/orders/${requestId}/place`, { seen, billCents }),
  orderArrived: (orderId: number, lines: { lineId: number; arrived: number }[]) =>
    request<OrderRow[]>('POST', `/api/operations/orders/${orderId}/arrived`, { lines }),
  calendar: () => request<InstallationCalendar>('GET', '/api/operations/calendar'),
  installationsToSchedule: () => request<InstallationToSchedule[]>('GET', '/api/operations/installations/to-schedule'),
  sendToInstallation: (requestId: number, installationSpecialistId: number, installerId: number) =>
    request<InstallationCalendar>('POST', `/api/operations/installations/${requestId}/team`, {
      installationSpecialistId,
      installerId,
    }),
  nobodyIsFree: (requestId: number) =>
    request<InstallationCalendar>('POST', `/api/operations/installations/${requestId}/cannot-come`, {}),
  daysAway: () => request<DaysAwayPage>('GET', '/api/people/days-away'),
  enterDayAway: (personId: number, day: string, reason: string) =>
    request<DaysAwayPage>('POST', '/api/people/days-away', { personId, day, reason }),
  removeDayAway: (id: number) => request<DaysAwayPage>('DELETE', `/api/people/days-away/${id}`),
  jobs: () => request<JobRow[]>('GET', '/api/operations/jobs'),
  job: (requestId: string) => request<JobView>('GET', `/api/operations/jobs/${encodeURIComponent(requestId)}`),
  /** One of the Job page's buttons. `seen` is what the page showed, so a second click installs nothing twice. */
  jobAction: (requestId: number, action: string, seen: JobSeen, more: Record<string, unknown> = {}) =>
    request<JobView>('POST', `/api/operations/jobs/${requestId}/${action}`, { seen, ...more }),
  supplierBills: () => request<SupplierBill[]>('GET', '/api/finance/supplier-bills'),
  paySupplierBill: (id: number) => request<SupplierBill[]>('POST', `/api/finance/supplier-bills/${id}/pay`),
  pickNewDay: (requestId: number, day: string) =>
    request<MyRequest[]>('POST', `/api/my/requests/${requestId}/new-day`, { day }),
  /** Yes or no to an extra. A yes is signed: a typed name, a drawn signature, or both. */
  answerExtra: (requestId: number, extraId: number, yes: boolean, typedName: string | null, drawn: string | null) =>
    request<MyRequest[]>('POST', `/api/my/requests/${requestId}/extras/${extraId}/answer`, { yes, typedName, drawn }),
  // Step 7: the test list, the fixes and the last payment
  /** `round` is the round the page showed, so a double click sends the answers once. */
  sendTestList: (requestId: number, round: number, answers: TestAnswer[]) =>
    request<MyRequest[]>('POST', `/api/my/requests/${requestId}/test-list`, { round, answers }),
  /** Signs the list and pays the last payment, with the pretend button. `paymentWorks` false tries a payment that fails. */
  signTestList: (requestId: number, round: number, typedName: string | null, drawn: string | null, paymentWorks: boolean) =>
    request<MyRequest[]>('POST', `/api/my/requests/${requestId}/sign-test-list`, { round, typedName, drawn, paymentWorks }),
  /** `openCents` is what the page showed as open, so a double click never pays twice. */
  payLastPayment: (requestId: number, openCents: number, paymentWorks: boolean) =>
    request<MyRequest[]>('POST', `/api/my/requests/${requestId}/last-payment`, { openCents, paymentWorks }),
  somethingNew: (requestId: number, text: string) =>
    request<MyRequest[]>('POST', `/api/my/requests/${requestId}/something-new`, { text }),
  mySignedList: (requestId: string) =>
    request<SignedListPage>('GET', `/api/my/requests/${encodeURIComponent(requestId)}/test-list`),
  lastPayments: () => request<LastPaymentRow[]>('GET', '/api/finance/last-payments'),
  /** `calls` is how many calls the page showed, so a double click saves one call. */
  callAboutLastPayment: (requestId: number, calls: number, answered: boolean, about: string) =>
    request<LastPaymentRow[]>('POST', `/api/finance/last-payments/${requestId}/call`, { calls, answered, about }),
  agreeParts: (requestId: number, parts: number, firstDay: string) =>
    request<LastPaymentRow[]>('POST', `/api/finance/last-payments/${requestId}/parts`, { parts, firstDay }),
  handedCustomers: () => request<HandedCustomer[]>('GET', '/api/service/customers'),
  emailsSent: () => request<Email[]>('GET', '/api/technology/emails'),
  questions: () => request<Question[]>('GET', '/api/service/questions'),
  chatCounts: () => request<ChatWeek[]>('GET', '/api/service/chats'),
  clock: () => request<CompanyClock>('GET', '/api/technology/clock'),
  nextWorkingDay: () => request<CompanyClock>('POST', '/api/technology/clock/next-working-day'),
  moveToInstallationDay: (day: string) =>
    request<CompanyClock>('POST', '/api/technology/clock/installation-day', { day }),
  moveToEndOfFreeHelp: (day: string) =>
    request<CompanyClock>('POST', '/api/technology/clock/end-of-free-help', { day }),
  moveToEndOfWarranty: (day: string) =>
    request<CompanyClock>('POST', '/api/technology/clock/end-of-warranty', { day }),
  demoStates: () => request<DemoState[]>('GET', '/api/technology/demo/states'),
  startOver: (state: string) => request<CompanyClock>('POST', '/api/technology/demo/start-over', { state }),
  // Steps 8 and 9 on the customer's own page: Help, the package, and "Are you happy with your home?"
  myHelp: () => request<MyHelp>('GET', '/api/my/help'),
  /** `tickets` is how many tickets the page showed, so a double click opens one. */
  openTicket: (requestId: number, kind: TicketKind, text: string, tickets: number) =>
    request<MyHelp>('POST', '/api/my/tickets', { requestId, kind, text, tickets }),
  myTicket: (id: string) => request<Conversation>('GET', `/api/my/tickets/${encodeURIComponent(id)}`),
  writeInMyTicket: (id: number, seen: TicketSeen, text: string) =>
    request<Conversation>('POST', `/api/my/tickets/${id}/messages`, { seen, text }),
  myTicketIsSolved: (id: number, seen: TicketSeen, text: string) =>
    request<Conversation>('POST', `/api/my/tickets/${id}/solved`, { seen, text }),
  takePackage: (requestId: number, packageKey: string, paymentWorks: boolean) =>
    request<MyHelp>('POST', '/api/my/package', { requestId, packageKey, paymentWorks }),
  /** `paidUntil` is what the page showed, so a double click pays one month. */
  payPackageMonth: (paidUntil: string, paymentWorks: boolean) =>
    request<MyHelp>('POST', '/api/my/package/pay', { paidUntil, paymentWorks }),
  stopPackage: () => request<MyHelp>('POST', '/api/my/package/stop', {}),
  answerHappy: (requestId: number, happy: boolean, words: string) =>
    request<MyHelp>('POST', `/api/my/requests/${requestId}/happy`, { happy, words }),

  // A question from the contact form, opened with the secret link from our email
  question: (link: string) => request<Conversation>('POST', '/api/contact/question', { link }),
  writeInQuestion: (link: string, seen: TicketSeen, text: string) =>
    request<Conversation>('POST', '/api/contact/question/messages', { link, seen, text }),
  questionIsSolved: (link: string, seen: TicketSeen, text: string) =>
    request<Conversation>('POST', '/api/contact/question/solved', { link, seen, text }),

  // Customer Service's tickets
  tickets: () => request<TicketRow[]>('GET', '/api/service/tickets'),
  ticket: (id: string) => request<TicketPage>('GET', `/api/service/tickets/${encodeURIComponent(id)}`),
  /** One of the ticket page's buttons. `seen` is what the page showed. */
  ticketAction: (id: number, action: string, seen: TicketSeen, more: Record<string, unknown> = {}) =>
    request<TicketPage>('POST', `/api/service/tickets/${id}/${action}`, { seen, ...more }),
  packagesSold: () => request<PackageSold[]>('GET', '/api/service/packages'),
  reviewCall: (id: number, nextReviewOn: string, answered: boolean, about: string) =>
    request<PackageSold[]>('POST', `/api/service/packages/${id}/review-call`, { nextReviewOn, answered, about }),
  happyAnswers: () => request<AnswersOfTheWeek>('GET', '/api/service/happy-answers'),
  articlesToEdit: () => request<ArticleToEdit[]>('GET', '/api/service/articles'),
  addArticle: (article: ArticleText) => request<ArticleToEdit[]>('POST', '/api/service/articles', article),
  changeArticle: (id: number, article: ArticleText) => request<ArticleToEdit[]>('POST', `/api/service/articles/${id}`, article),
  removeArticle: (id: number) => request<ArticleToEdit[]>('DELETE', `/api/service/articles/${id}`),

  // What the other departments read
  lessons: () => request<Lesson[]>('GET', '/api/lessons'),
  lessonTakenUp: (id: number) => request<Lesson[]>('POST', `/api/lessons/${id}/taken-up`, {}),
  packageGuide: () => request<PackageOffer[]>('GET', '/api/product/package-guide'),
  whatCustomersSay: () => request<AnswersOfTheWeek>('GET', '/api/executive/what-customers-say'),
  // Part 8: People
  company: () => request<Company>('GET', '/api/people/company'),
  whoIsWho: () => request<PersonCard[]>('GET', '/api/people/directory'),
  myPage: () => request<MyPage>('GET', '/api/people/me'),
  person: (id: number | string) => request<PersonPage>('GET', `/api/people/${encodeURIComponent(id)}`),
  personPrivate: (id: number | string) => request<PrivateData>('GET', `/api/people/${encodeURIComponent(id)}/private`),
  personPay: (id: number | string) => request<PersonPay>('GET', `/api/people/${encodeURIComponent(id)}/pay`),
  personDaysAway: (id: number | string) => request<DayAwayRow[]>('GET', `/api/people/${encodeURIComponent(id)}/days-away`),
  peopleChanges: () => request<PeopleChanges>('GET', '/api/people/changes'),
  proposeChange: (change: ProposeChange) => request<PersonPage>('POST', '/api/people/changes', change),
  decideChange: (id: number, approve: boolean) => request<MyPage>('POST', `/api/people/changes/${id}/decide`, { approve }),

  // Part 8: Security
  closeAccount: (id: number) => request<AccountSummary[]>('POST', `/api/security/accounts/${id}/close`, {}),
  reopenAccount: (id: number) => request<AccountSummary[]>('POST', `/api/security/accounts/${id}/reopen`, {}),
  sendNewLink: (id: number) => request<AccountSummary[]>('POST', `/api/security/accounts/${id}/new-link`, {}),
  roleAccess: () => request<RoleAccess[]>('GET', '/api/security/role-access'),
  signedIn: () => request<SignedInRow[]>('GET', '/api/security/sessions'),
  signSomeoneOut: (sessionId: number) => request<SignedInRow[]>('POST', `/api/security/sessions/${sessionId}/end`, {}),
  history: (filters: HistoryFilters) => {
    const query = new URLSearchParams();
    if (filters.who.trim()) query.set('who', filters.who.trim());
    if (filters.role.trim()) query.set('role', filters.role.trim());
    if (filters.what.trim()) query.set('what', filters.what.trim());
    if (filters.day) query.set('day', filters.day);
    if (filters.refused) query.set('refused', 'true');
    if (filters.page > 1) query.set('page', String(filters.page));
    const asked = query.toString();
    return request<HistoryPage>('GET', '/api/security/history' + (asked ? '?' + asked : ''));
  },
  incidents: () => request<Incident[]>('GET', '/api/security/incidents'),
  /** `incidents` is how many incidents the page showed, so a double click enters one. */
  enterIncident: (whatHappened: string, happenedAt: string, whatWeDid: string, incidents: number) =>
    request<Incident[]>('POST', '/api/security/incidents', { whatHappened, happenedAt, whatWeDid, incidents }),
  closeIncident: (id: number, whatWeDid: string) => request<Incident[]>('POST', `/api/security/incidents/${id}/close`, { whatWeDid }),

  // Part 8: the weekly results
  results: (week: string) => request<Results>('GET', '/api/executive/results' + (week ? '?week=' + encodeURIComponent(week) : '')),
  setGoal: (week: string, measure: string, today: number, howMuch: number, byWhen: string) =>
    request<Results>('POST', '/api/executive/goals' + (week ? '?week=' + encodeURIComponent(week) : ''), { measure, today, howMuch, byWhen }),
};

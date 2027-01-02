import type { ReactNode } from 'react';
import type { Session } from '../shared/api';
import { LastPayments } from './finance/LastPayments';
import { PaymentsPage } from './finance/Payments';
import { SupplierBills } from './finance/SupplierBills';
import { CalendarPage } from './operations/Calendar';
import { ToSchedulePage } from './operations/ToSchedule';
import { JobPage } from './operations/JobPage';
import { JobsPage } from './operations/Jobs';
import { OrdersPage } from './operations/Orders';
import { Results } from './executive/Results';
import { Changes } from './people/Changes';
import { DaysAway } from './people/DaysAway';
import { MyPage } from './people/MyPage';
import { PersonPage } from './people/PersonPage';
import { TheCompany } from './people/TheCompany';
import { WhoIsWho } from './people/WhoIsWho';
import { History } from './security/History';
import { Incidents } from './security/Incidents';
import { SignedIn } from './security/SignedIn';
import { WhoMayDoWhat } from './security/WhoMayDoWhat';
import { MyProjects } from './projects/MyProjects';
import { ProjectPage } from './projects/ProjectPage';
import { Refunds } from './finance/Refunds';
import { AgreementTermsView } from './legal/AgreementTerms';
import { NewProjects } from './projects/NewProjects';
import { RefundsToDecide } from './service/RefundsToDecide';
import { OpenDaysPage } from './operations/OpenDays';
import { VisitsPage } from './operations/Visits';
import { HomeCheckGuidePage } from './product/HomeCheckGuide';
import { OutletGuidePage } from './product/OutletGuide';
import { PriceGuidePage } from './product/PriceGuide';
import { PriceQuestionsPage } from './product/PriceQuestions';
import { Accounts } from './security/Accounts';
import { CustomersWaiting, WaitingTooLong } from './sales/CustomersWaiting';
import { QuotesToCheck } from './sales/QuotesToCheck';
import { Customers } from './service/Customers';
import { ChatCounts } from './service/ChatCounts';
import { CustomersSay } from './service/CustomersSay';
import { HelpArticles } from './service/HelpArticles';
import { PackageGuide, Packages } from './service/Packages';
import { Questions } from './service/Questions';
import { TicketPage } from './service/TicketPage';
import { Tickets } from './service/Tickets';
import { Lessons } from './Lessons';
import { DemoControls } from './technology/DemoControls';
import { EmailsSent } from './technology/EmailsSent';
import { TestResults } from './technology/TestResults';

/**
 * One working page of a department's portal.
 * `path` is its address after /portal/<department>/. `permission` is what a role needs to see it in
 * the menu: the backend checks the same permission again on every request.
 */
export type WorkingPage = {
  path: string;
  label: string;
  permission: string;
  render: (portalKey: string, session: Session) => ReactNode;
};

const OUTLET_GUIDE: WorkingPage = {
  path: 'outlet-guide',
  label: 'Outlet guide',
  permission: 'product.outlet-guide.read',
  render: (_portalKey, session) => <OutletGuidePage session={session} />,
};

const PRICE_GUIDE: WorkingPage = {
  path: 'price-guide',
  label: 'Price guide',
  permission: 'product.price-guide.read',
  render: (_portalKey, session) => <PriceGuidePage session={session} />,
};

const EMAILS_SENT: WorkingPage = {
  path: 'emails',
  label: 'Emails sent',
  permission: 'technology.emails.read',
  render: () => <EmailsSent />,
};

// Step 8: what Customer Service's tickets taught us, on the portals of the departments that act on it.
const LESSONS: WorkingPage = {
  path: 'what-we-learned',
  label: 'What we learned',
  permission: 'lessons.read',
  render: (portalKey) => <Lessons portalKey={portalKey} />,
};

const DEMO_CONTROLS: WorkingPage = {
  path: 'demo',
  label: 'Demo controls',
  permission: 'technology.demo.run',
  render: () => <DemoControls />,
};

// Part 9: the runs of the tests, for Technology and for the admin.
const TEST_RESULTS: WorkingPage = {
  path: 'test-results',
  label: 'Test results',
  permission: 'technology.test-results.read',
  render: () => <TestResults />,
};

// Part 8: everyone who works here finds a colleague from their own portal. Nothing private is on it.
const WHO_IS_WHO: WorkingPage = {
  path: 'who-is-who',
  label: 'Who is who',
  permission: 'people.directory.read',
  render: (portalKey) => <WhoIsWho portalKey={portalKey} />,
};

/**
 * The working pages of each department, in the order of its menu. The first one a role may see opens
 * at /portal/<department>. Each step of the customer's journey adds its pages here.
 */
export const WORKING_PAGES: Record<string, WorkingPage[]> = {
  sales: [
    // The sales manager's portal opens here: the quotes above $5,000, and the quotes that are late.
    {
      path: 'quotes-to-check',
      label: 'Quotes to check',
      permission: 'sales.quotes.check',
      render: (portalKey) => <QuotesToCheck portalKey={portalKey} />,
    },
    {
      path: 'customers-waiting',
      label: 'Customers waiting',
      permission: 'sales.requests.work',
      render: (portalKey) => <CustomersWaiting portalKey={portalKey} />,
    },
    {
      path: 'waiting-too-long',
      label: 'Waiting too long',
      permission: 'sales.requests.oversee',
      render: (portalKey) => <WaitingTooLong portalKey={portalKey} />,
    },
    OUTLET_GUIDE,
    PRICE_GUIDE,
  ],
  product: [
    OUTLET_GUIDE,
    {
      path: 'home-check-guide',
      label: 'Home-check guide',
      permission: 'product.home-check-guide.read',
      render: (_portalKey, session) => <HomeCheckGuidePage session={session} />,
    },
    PRICE_GUIDE,
    {
      path: 'questions',
      label: 'Questions from Sales',
      permission: 'product.questions.see',
      render: (_portalKey, session) => <PriceQuestionsPage session={session} />,
    },
    { path: 'support-packages', label: 'Support packages', permission: 'product.package-guide.read', render: () => <PackageGuide /> },
    LESSONS,
  ],
  operations: [
    { path: 'visits', label: 'Visits', permission: 'operations.visits.see', render: (portalKey) => <VisitsPage portalKey={portalKey} /> },
    {
      path: 'open-days',
      label: 'Open days',
      permission: 'operations.visits.see',
      render: (_portalKey, session) => <OpenDaysPage session={session} />,
    },
    // Step 6: the jobs of the people who install, the installation manager's calendar, and Supply Chain's orders.
    { path: 'jobs', label: 'Jobs', permission: 'operations.jobs.see', render: (portalKey) => <JobsPage portalKey={portalKey} /> },
    { path: 'orders', label: 'Orders', permission: 'operations.orders.see', render: (portalKey) => <OrdersPage portalKey={portalKey} /> },
    {
      path: 'to-schedule',
      label: 'Installations to schedule',
      permission: 'operations.installations.plan',
      render: (portalKey) => <ToSchedulePage portalKey={portalKey} />,
    },
    {
      path: 'calendar',
      label: 'Calendar',
      permission: 'operations.calendar.see',
      render: (portalKey, session) => <CalendarPage portalKey={portalKey} session={session} />,
    },
    LESSONS,
  ],
  finance: [
    {
      path: 'payments',
      label: 'Payments',
      permission: 'finance.payments.see',
      // What customers paid us, and below it what we pay back.
      render: (portalKey) => (
        <>
          <PaymentsPage portalKey={portalKey} />
          <LastPayments portalKey={portalKey} />
          <Refunds portalKey={portalKey} />
        </>
      ),
    },
    {
      path: 'supplier-bills',
      label: 'Supplier bills',
      permission: 'finance.payments.see',
      render: (portalKey) => <SupplierBills portalKey={portalKey} />,
    },
  ],
  legal: [
    { path: 'agreement-terms', label: "The agreement's terms", permission: 'legal.terms.read', render: () => <AgreementTermsView /> },
  ],
  projects: [
    // Project Management's portal opens here: the requests that are signed and paid.
    {
      path: 'new-projects',
      label: 'New projects',
      permission: 'projects.new.see',
      render: (portalKey, session) => <NewProjects portalKey={portalKey} session={session} />,
    },
    { path: 'my-projects', label: 'My projects', permission: 'projects.see', render: (portalKey) => <MyProjects portalKey={portalKey} /> },
  ],
  people: [
    // Part 8: People's portal opens on the company: every role, and who fills it today.
    { path: 'the-company', label: 'The company', permission: 'people.company.read', render: (portalKey) => <TheCompany portalKey={portalKey} /> },
    { path: 'changes', label: 'Changes to roles and pay', permission: 'people.changes.read', render: (portalKey) => <Changes portalKey={portalKey} /> },
    { path: 'days-away', label: 'Days away', permission: 'people.days-away.see', render: () => <DaysAway /> },
  ],
  service: [
    // Step 8: Customer Service's portal opens on the tickets, from customers' pages and from the contact form.
    { path: 'tickets', label: 'Tickets', permission: 'service.tickets.see', render: (portalKey) => <Tickets portalKey={portalKey} /> },
    { path: 'questions', label: 'Questions', permission: 'service.tickets.see', render: (portalKey) => <Questions portalKey={portalKey} /> },
    { path: 'chatbot', label: 'Chatbot', permission: 'service.chats.see', render: () => <ChatCounts /> },
    // Step 7: the customers whose home is finished, handed over by Operations.
    { path: 'customers', label: 'Customers', permission: 'service.customers.see', render: (portalKey) => <Customers portalKey={portalKey} /> },
    {
      path: 'refunds',
      label: 'Refunds to decide',
      permission: 'service.refunds.see',
      render: (portalKey, session) => <RefundsToDecide portalKey={portalKey} you={session.name} />,
    },
    { path: 'packages', label: 'Packages', permission: 'service.customers.see', render: (portalKey) => <Packages portalKey={portalKey} /> },
    {
      path: 'what-customers-say',
      label: 'What customers say',
      permission: 'service.answers.see',
      render: (portalKey) => <CustomersSay portalKey={portalKey} forLeadership={false} />,
    },
    { path: 'help-articles', label: 'Help articles', permission: 'service.articles.edit', render: () => <HelpArticles /> },
    LESSONS,
  ],
  executive: [
    // Part 8: the founder and the chief executive officer open on the results of the week.
    { path: 'results', label: "The week's results", permission: 'executive.results.read', render: () => <Results /> },
    // Step 9: "Every week, Nora, who started the company, reads what the customers say."
    {
      path: 'what-customers-say',
      label: 'What customers say',
      permission: 'executive.answers.read',
      render: (portalKey) => <CustomersSay portalKey={portalKey} forLeadership />,
    },
  ],
  technology: [DEMO_CONTROLS, EMAILS_SENT, TEST_RESULTS],
  security: [
    { path: 'accounts', label: 'Accounts', permission: 'security.accounts.manage', render: () => <Accounts /> },
    { path: 'who-may-do-what', label: 'Who may do what', permission: 'security.access.read', render: () => <WhoMayDoWhat /> },
    { path: 'signed-in', label: 'Who is signed in', permission: 'security.sessions.manage', render: () => <SignedIn /> },
    { path: 'history', label: 'History', permission: 'security.history.read', render: () => <History /> },
    { path: 'incidents', label: 'Incidents', permission: 'security.incidents.manage', render: () => <Incidents /> },
    DEMO_CONTROLS,
    EMAILS_SENT,
    TEST_RESULTS,
  ],
};

// "Who is who" is the last page of every department's menu.
for (const key of ['executive', 'legal', 'people', 'finance', 'product', 'sales', 'operations', 'service', 'technology', 'projects', 'security']) {
  WORKING_PAGES[key] = [...(WORKING_PAGES[key] ?? []), WHO_IS_WHO];
}

/** A page about one thing. `address` finds its number in the address after /portal/<department>/. */
export type DetailPage = {
  address: RegExp;
  permission: string;
  render: (id: string, portalKey: string, session: Session) => ReactNode;
};

export const DETAIL_PAGES: Record<string, DetailPage[]> = {
  projects: [
    {
      address: /^projects\/(\d+)$/,
      permission: 'projects.see',
      render: (id, portalKey) => <ProjectPage requestId={id} portalKey={portalKey} />,
    },
  ],
  service: [
    {
      address: /^tickets\/(\d+)$/,
      permission: 'service.tickets.see',
      render: (id, portalKey, session) => <TicketPage ticketId={id} portalKey={portalKey} session={session} />,
    },
  ],
  operations: [
    {
      address: /^jobs\/(\d+)$/,
      permission: 'operations.jobs.see',
      render: (id, portalKey) => <JobPage requestId={id} portalKey={portalKey} />,
    },
  ],
};

/** Part 8: in every department's portal, one person's page, and the reader's own page. */
export const PERSON_PAGE: DetailPage = {
  address: /^people\/(\d+)$/,
  permission: 'people.directory.read',
  render: (id, portalKey) => <PersonPage personId={id} portalKey={portalKey} />,
};

export const MY_PAGE: DetailPage = {
  address: /^(me)$/,
  permission: 'people.directory.read',
  render: () => <MyPage />,
};

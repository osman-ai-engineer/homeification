import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { answer, backend, MAYA_SIGNED_IN, NOBODY, open, pretendBrowser } from '../shared/test-backend';

const ARTICLES = [
  { slug: 'what-homeification-does', title: 'What Homeification does, and what it does not', category: 'Getting started', summary: 'Without touching the wiring.' },
  { slug: 'refunds', title: 'Refunds', category: 'Prices and payment', summary: 'What we refund, and who approves it.' },
];

const GUIDE = {
  slug: 'check-your-home-yourself',
  title: 'Check your home yourself',
  category: 'Getting started',
  summary: "Count your outlets and lights, take a few photos, and send them to us. It's free.",
  body: ['1. Go from room to room. Count the outlets and the lights.', '2. Write down what is plugged into each outlet.'],
  updatedOn: '2027-01-04',
};

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

test('the home page says what the billboard says, with the chatbot beside it', async () => {
  backend(NOBODY);
  open('/');
  expect(await screen.findByRole('heading', { name: 'We turn the home you already have into a smart home.' })).toBeInTheDocument();
  expect(await screen.findByRole('button', { name: 'I want to automate my home' })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Make my home smart' })).toHaveAttribute('href', '#ask');
  expect(screen.getByRole('heading', { level: 1, name: 'We make your home smart, starting with the home you have.' })).toBeInTheDocument();
});

test('below the story, the home page makes each promise once and leads to the journey', async () => {
  backend(NOBODY);
  open('/');
  const part = await screen.findByRole('region', { name: 'What we do' });
  expect(within(part).getAllByRole('listitem').map((item) => item.textContent)).toEqual([
    'No wiringYour outlets and lights stay as they are.',
    'One fixed priceEvery smart device is listed.',
    'You say when it worksOnly then do you pay the second half.',
  ]);
  expect(within(part).getByRole('heading', { name: 'One customer, from her first question to her last test' })).toBeInTheDocument();
  expect(within(part).getByRole('link', { name: "Follow Maya's journey" })).toHaveAttribute('href', '/sign-in');
});

test('every public page has the same menu, the way into the portals, and says the company is fictional', async () => {
  backend(NOBODY, { 'GET /api/help/articles': ARTICLES });
  for (const path of ['/', '/how-it-works', '/pricing', '/help', '/contact']) {
    const page = open(path);
    const menu = await screen.findByRole('navigation', { name: 'Homeification' });
    expect(within(menu).getAllByRole('link').map((a) => a.textContent)).toEqual(['Home', 'How it works', 'Pricing', 'Help', 'Contact']);
    expect(screen.getAllByRole('link', { name: "Follow Maya's journey" })[0]).toHaveAttribute('href', '/sign-in');
    expect(screen.getByText(/Homeification is a fictional company, made for training/)).toBeInTheDocument();
    page.unmount();
  }
});

test('someone who is signed in gets a link to their own pages', async () => {
  backend(MAYA_SIGNED_IN);
  open('/pricing');
  expect(await screen.findByRole('link', { name: 'Your pages' })).toHaveAttribute('href', '/portal');
});

test('on a small screen the menu opens and closes with a button', async () => {
  backend(NOBODY);
  const user = userEvent.setup();
  open('/how-it-works');
  const button = await screen.findByRole('button', { name: 'Menu' });
  expect(button).toHaveAttribute('aria-expanded', 'false');
  await user.click(button);
  expect(button).toHaveAttribute('aria-expanded', 'true');
  await user.click(within(screen.getByRole('navigation', { name: 'Homeification' })).getByRole('link', { name: 'Pricing' }));
  expect(await screen.findByRole('heading', { level: 1, name: 'Pricing' })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Menu' })).toHaveAttribute('aria-expanded', 'false');
});

test('How it works tells the nine steps and what each one costs', async () => {
  backend(NOBODY);
  open('/how-it-works');
  expect(await screen.findByRole('heading', { level: 1, name: 'How it works' })).toBeInTheDocument();
  const steps = screen.getAllByRole('list').find((list) => list.className === 'steps')!;
  expect(within(steps).getAllByRole('heading').map((h) => h.textContent)).toEqual([
    'Find us', 'Ask for help', 'Get a call', 'Get a price', 'Say yes', 'Get the installation', 'Test everything', 'Get help', 'Live with it',
  ]);
  expect(steps).toHaveTextContent('A sales specialist calls you, usually within two working days');
  expect(steps).toHaveTextContent('Free with our guide, or $199 for a visit, taken off the price');
  expect(steps).toHaveTextContent('The other half, when every answer is Yes');
  expect(within(screen.getByRole('main')).getByText(/We do no electrical wiring/)).toBeInTheDocument();
  expect(screen.getByText('Do electrical wiring, or explain how to do it')).toBeInTheDocument();
  expect(document.title).toBe('How it works | Homeification');
});

test('Pricing shows a typical home, when you pay, and what comes after', async () => {
  backend(NOBODY);
  open('/pricing');
  expect(await screen.findByRole('heading', { level: 1, name: 'Pricing' })).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'A typical home: $3,000' })).toBeInTheDocument();

  const quote = screen.getAllByRole('table')[0];
  for (const line of [
    'Smart plugs, inside20$25$500',
    'Smart plugs, outside (weatherproof)2$50$100',
    'Smart bulbs40$20$800',
    'Sensors that turn off the lights12 rooms$50$600',
    'Hub1$200$200',
    'Installation, app, set-up and switch covers1$800$800',
    'Total$3,000',
  ]) {
    expect(quote).toHaveTextContent(line);
  }
  expect(screen.getByText(/You pay half when you sign, and half after you have tested everything/)).toBeInTheDocument();
  expect(screen.getByText('$199, taken off the price')).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'Check your home yourself' })).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: '30 days of free help' })).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'A 12-month warranty' })).toBeInTheDocument();
  expect(screen.getByRole('columnheader', { name: 'Plus, $12 a month' })).toBeInTheDocument();
  expect(screen.getByRole('columnheader', { name: 'Care, $25 a month' })).toBeInTheDocument();
  expect(screen.getByText('The customer support manager decides')).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'We start after the outlet' })).toBeInTheDocument();
  expect(document.body).not.toHaveTextContent(/socket/i);
});

test('Help lists the articles and searches them', async () => {
  const pretend = backend(NOBODY, {
    'GET /api/help/articles': ARTICLES,
    'GET /api/help/articles?q=refund': [ARTICLES[1]],
    'GET /api/help/articles?q=xylophone': [],
  });
  const user = userEvent.setup();
  open('/help');
  expect(screen.getByRole('status')).toHaveTextContent('Loading the articles');
  expect(await screen.findByRole('link', { name: /What Homeification does/ })).toHaveAttribute('href', '/help/what-homeification-does');
  expect(screen.getByRole('status')).toHaveTextContent('2 articles');

  await user.type(screen.getByRole('searchbox', { name: 'Search the help articles' }), 'refund{Enter}');
  expect(await screen.findByText('1 article matching “refund”')).toBeInTheDocument();
  expect(screen.queryByRole('link', { name: /What Homeification does/ })).not.toBeInTheDocument();
  expect(pretend).toHaveBeenCalledWith('/api/help/articles?q=refund', expect.anything());

  await user.clear(screen.getByRole('searchbox'));
  await user.type(screen.getByRole('searchbox'), 'xylophone');
  await user.click(screen.getByRole('button', { name: 'Search' }));
  expect(await screen.findByText(/Not in our articles/)).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'ask our team' })).toHaveAttribute('href', '/contact');
});

test('Help says when the articles cannot be loaded, and tries again', async () => {
  let works = false;
  backend(NOBODY, { 'GET /api/help/articles': () => (works ? ARTICLES : answer(500, {})) });
  const user = userEvent.setup();
  open('/help');
  expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong');
  works = true;
  await user.click(screen.getByRole('button', { name: 'Try again' }));
  expect(await screen.findByRole('link', { name: /Refunds/ })).toBeInTheDocument();
});

test('an article has its own page', async () => {
  backend(NOBODY, { 'GET /api/help/articles/check-your-home-yourself': GUIDE });
  open('/help/check-your-home-yourself');
  expect(await screen.findByRole('heading', { level: 1, name: 'Check your home yourself' })).toBeInTheDocument();
  expect(screen.getByText('2. Write down what is plugged into each outlet.')).toBeInTheDocument();
  expect(screen.getByText('Updated January 4, 2027.')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'All help articles' })).toHaveAttribute('href', '/help');
});

test('an article that does not exist says so', async () => {
  backend(NOBODY, { 'GET /api/help/articles/no-such': answer(404, { message: "We couldn't find that article." }) });
  open('/help/no-such');
  expect(await screen.findByRole('heading', { level: 1, name: "We couldn't find that article" })).toBeInTheDocument();
  expect(screen.getByRole('alert')).toHaveTextContent("We couldn't find that article.");
});

test('the contact form sends a question and shows the answer', async () => {
  const sent: unknown[] = [];
  backend(NOBODY, {
    'POST /api/contact': (body: unknown) => (sent.push(body), { says: 'Thank you, Maya. A team member will answer you on the next working day.' }),
  });
  const user = userEvent.setup();
  open('/contact');
  expect(await screen.findByRole('heading', { level: 1, name: 'Ask our team' })).toBeInTheDocument();
  expect(screen.getByRole('note')).toHaveTextContent(/This is a demo/);
  expect(screen.getByText(/call 911/)).toBeInTheDocument();

  await user.type(screen.getByLabelText('Your name'), 'Maya Okafor');
  await user.type(screen.getByLabelText('Email address'), 'maya.okafor@example.com');
  await user.type(screen.getByLabelText('Your question'), 'Do you work in old homes?');
  await user.click(screen.getByRole('button', { name: 'Send' }));

  const thanks = await screen.findByText('Thank you, Maya. A team member will answer you on the next working day.');
  expect(thanks.closest('[role="status"]')).toHaveFocus();
  expect(sent).toEqual([{ name: 'Maya Okafor', email: 'maya.okafor@example.com', text: 'Do you work in old homes?' }]);
  expect(screen.queryByLabelText('Your question')).not.toBeInTheDocument();

  await user.click(screen.getByRole('button', { name: 'Ask another question' }));
  expect(screen.getByLabelText('Your question')).toHaveValue('');
  expect(screen.getByLabelText('Your name')).toHaveValue('Maya Okafor');
});

test('the contact form says what is wrong, and keeps what was typed', async () => {
  backend(NOBODY, { 'POST /api/contact': answer(400, { message: 'Please write your question.' }) });
  const user = userEvent.setup();
  open('/contact');
  await user.type(await screen.findByLabelText('Your name'), 'Maya');
  await user.click(screen.getByRole('button', { name: 'Send' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Please write your question.');
  expect(screen.getByLabelText('Your name')).toHaveValue('Maya');
});

test('the chatbot opens from the other public pages, and Escape closes it', async () => {
  backend(NOBODY);
  const user = userEvent.setup();
  open('/pricing');
  const opener = await screen.findByRole('button', { name: 'Make my home smart' });
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

  await user.click(opener);
  const dialog = screen.getByRole('dialog', { name: 'Make my home smart' });
  expect(dialog).toHaveFocus();
  expect(await within(dialog).findByRole('button', { name: 'I want to automate my home' })).toBeInTheDocument();

  await user.keyboard('{Escape}');
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Make my home smart' })).toHaveFocus();

  await user.click(screen.getByRole('button', { name: 'Make my home smart' }));
  await user.click(screen.getByRole('button', { name: 'Close' }));
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
});

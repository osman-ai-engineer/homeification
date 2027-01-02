import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { answer, backend, NOBODY, pretendBrowser } from '../shared/test-backend';
import { Chatbot } from './Chatbot';

const ASKS_ZIP = { says: "Great! First, what's your zip code?", chatId: 7, served: null };
const IN_AREA = {
  says: 'Good news, we work in your area. Please leave your details, and our sales team will call you.',
  chatId: null,
  served: true,
};
const THANKS = {
  says: "Thank you, Maya. Our sales team will call you, usually within two working days. If it takes longer, we'll email you.",
  chatId: null,
  served: null,
};

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

test('the chatbot greets with the words of the journey, and offers three choices and no box to type in', async () => {
  backend(NOBODY);
  render(<Chatbot />);
  const log = await screen.findByRole('log');
  expect(log).toHaveTextContent("Hi! I'm Homeification's Customer Support ChatBot. What can we help you with?");
  const choices = within(screen.getByRole('list', { name: 'Pick one' })).getAllByRole('button');
  expect(choices.map((c) => c.textContent)).toEqual([
    'I want to automate my home',
    'I want to lower my energy bills',
    'I want to explore my options',
  ]);
  expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
});

test('Maya picks a choice, types her zip code, leaves her details, and is thanked', async () => {
  const sent: unknown[] = [];
  backend(NOBODY, {
    'POST /api/chatbot/chats': (body: unknown) => (sent.push(body), ASKS_ZIP),
    'POST /api/chatbot/zip-code': (body: unknown) => (sent.push(body), IN_AREA),
    'POST /api/chatbot/details': (body: unknown) => (sent.push(body), THANKS),
  });
  const user = userEvent.setup();
  render(<Chatbot />);

  await user.click(await screen.findByRole('button', { name: 'I want to automate my home' }));
  expect(await screen.findByText("Great! First, what's your zip code?")).toBeInTheDocument();
  expect(screen.queryByRole('note')).not.toBeInTheDocument();

  // Maya's zip code is already in the box.
  expect(screen.getByLabelText('Your zip code')).toHaveValue('17011');
  await user.click(screen.getByRole('button', { name: 'Send' }));
  expect(await screen.findByText(IN_AREA.says)).toBeInTheDocument();

  // Wherever details are typed, the demo warning shows.
  expect(screen.getByRole('note')).toHaveTextContent("This is a demo. Everything here is made up. Please don't enter real personal details.");
  await user.click(screen.getByRole('button', { name: 'Load sample data' }));
  expect(screen.getByLabelText('First name')).toHaveValue('Maya');
  expect(screen.getByLabelText('Last name')).toHaveValue('Okafor');
  expect(screen.getByLabelText('Phone number')).toHaveValue('717-555-0101');
  expect(screen.getByLabelText('Email address')).toHaveValue('maya.okafor@example.com');

  await user.click(screen.getByRole('button', { name: 'Send my details' }));
  expect(await screen.findByText(THANKS.says)).toBeInTheDocument();
  expect(sent).toEqual([
    { picked: 'I want to automate my home' },
    { zipCode: '17011' },
    {
      chatId: 7,
      picked: 'I want to automate my home',
      zipCode: '17011',
      firstName: 'Maya',
      lastName: 'Okafor',
      phone: '717-555-0101',
      email: 'maya.okafor@example.com',
    },
  ]);
  // The form is gone, so the details can't be sent twice by mistake.
  expect(screen.queryByRole('button', { name: 'Send my details' })).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Start again' })).toHaveFocus();
});

test('the whole conversation works with the keyboard alone', async () => {
  backend(NOBODY, {
    'POST /api/chatbot/chats': ASKS_ZIP,
    'POST /api/chatbot/zip-code': IN_AREA,
    'POST /api/chatbot/details': THANKS,
  });
  const user = userEvent.setup();
  render(<Chatbot />);
  await screen.findByRole('log');

  await user.tab();
  expect(screen.getByRole('log')).toHaveFocus();
  await user.tab();
  expect(screen.getByRole('button', { name: 'I want to automate my home' })).toHaveFocus();
  await user.keyboard('{Enter}');

  // After each answer, the keyboard is where the next thing is typed.
  expect(await screen.findByLabelText('Your zip code')).toHaveFocus();
  await user.keyboard('17011{Enter}');
  expect(await screen.findByLabelText('First name')).toHaveFocus();
  await user.keyboard('Maya');
  await user.tab();
  await user.keyboard('Okafor');
  await user.tab();
  await user.keyboard('717-555-0101');
  await user.tab();
  await user.keyboard('maya.okafor@example.com{Enter}');
  expect(await screen.findByText(THANKS.says)).toBeInTheDocument();

  await user.keyboard('{Enter}');
  expect(await screen.findByRole('button', { name: 'I want to automate my home' })).toHaveFocus();
  expect(screen.getByRole('log').children).toHaveLength(1);
});

test('outside our area, the chatbot says so at once and asks for no details', async () => {
  backend(NOBODY, {
    'POST /api/chatbot/chats': ASKS_ZIP,
    'POST /api/chatbot/zip-code': { says: "Sorry, we don't work in your area yet.", chatId: null, served: false },
  });
  const user = userEvent.setup();
  render(<Chatbot />);
  await user.click(await screen.findByRole('button', { name: 'I want to explore my options' }));
  await user.clear(await screen.findByLabelText('Your zip code'));
  await user.type(screen.getByLabelText('Your zip code'), '90210');
  await user.click(screen.getByRole('button', { name: 'Send' }));

  expect(await screen.findByText("Sorry, we don't work in your area yet.")).toBeInTheDocument();
  expect(screen.queryByLabelText('First name')).not.toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: 'Try another zip code' }));
  expect(screen.getByLabelText('Your zip code')).toHaveValue('');
});

test('what the backend refuses is said beside the form, and what was typed stays', async () => {
  backend(NOBODY, {
    'POST /api/chatbot/chats': ASKS_ZIP,
    'POST /api/chatbot/zip-code': (body: unknown) =>
      (body as { zipCode: string }).zipCode === '17011'
        ? IN_AREA
        : answer(400, { message: 'A zip code has five numbers, such as 17011.' }),
    'POST /api/chatbot/details': answer(400, { message: "That doesn't look like an email address." }),
  });
  const user = userEvent.setup();
  render(<Chatbot />);
  await user.click(await screen.findByRole('button', { name: 'I want to lower my energy bills' }));
  await user.clear(await screen.findByLabelText('Your zip code'));
  await user.type(screen.getByLabelText('Your zip code'), '1701');
  await user.click(screen.getByRole('button', { name: 'Send' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('A zip code has five numbers, such as 17011.');
  expect(screen.getByLabelText('Your zip code')).toHaveValue('1701');

  await user.type(screen.getByLabelText('Your zip code'), '1');
  await user.click(screen.getByRole('button', { name: 'Send' }));
  await user.type(await screen.findByLabelText('First name'), 'Maya');
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: 'Send my details' }));
  expect(await screen.findByRole('alert')).toHaveTextContent("That doesn't look like an email address.");
  expect(screen.getByLabelText('First name')).toHaveValue('Maya');
});

test('when the chatbot cannot start, it says so and can be tried again', async () => {
  let works = false;
  backend(NOBODY, {
    'GET /api/chatbot': () => (works ? { greeting: 'Hi!', choices: ['I want to automate my home'] } : answer(500, {})),
  });
  const user = userEvent.setup();
  render(<Chatbot />);
  expect(screen.getByRole('status')).toHaveTextContent('The chatbot is starting');
  expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong. Please try again.');
  works = true;
  await user.click(screen.getByRole('button', { name: 'Try again' }));
  expect(await screen.findByRole('button', { name: 'I want to automate my home' })).toBeInTheDocument();
  // The old problem is gone with it.
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
});

test('the sample details keep the zip code the visitor typed and we checked', async () => {
  const sent = vi.fn(() => THANKS);
  backend(NOBODY, { 'POST /api/chatbot/chats': ASKS_ZIP, 'POST /api/chatbot/zip-code': IN_AREA, 'POST /api/chatbot/details': sent });
  const user = userEvent.setup();
  render(<Chatbot />);
  await user.click(await screen.findByRole('button', { name: 'I want to automate my home' }));
  await user.clear(await screen.findByLabelText('Your zip code'));
  await user.type(screen.getByLabelText('Your zip code'), '17101');
  await user.click(screen.getByRole('button', { name: 'Send' }));
  await user.click(await screen.findByRole('button', { name: 'Load sample data' }));
  await user.click(screen.getByRole('button', { name: 'Send my details' }));
  await screen.findByText(THANKS.says);
  expect(sent).toHaveBeenCalledWith(expect.objectContaining({ firstName: 'Maya', zipCode: '17101', chatId: 7 }));
});

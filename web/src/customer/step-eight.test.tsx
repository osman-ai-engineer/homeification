import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { MyHelp } from '../shared/api';
import { conversation, home, IT_WORKS, MAYAS_TICKET, myHelp, PLUS, SAFETY, SOLVED } from '../shared/step-eight-fixtures';
import { answer, backend, foldOf, MAYA_SIGNED_IN, NOBODY, open, openFold, openTab, pretendBrowser } from '../shared/test-backend';

// Steps 8 and 9 of the journey on the customer's own page: Help in her own words, the ticket with
// "This solved it", her support package, and "Are you happy with your home?".

const HER_PORTAL = { 'GET /api/portals/customer': { key: 'customer', name: 'Your home', ledBy: null, teams: [] }, 'GET /api/my/requests': [] as unknown };
const THANKS = 'Thank you, Maya. A team member will answer you on the next working day.';
const HER_TICKET = { id: 4, requestId: 1, kind: 'Question' as const, status: 'New', opened: '2027-02-10T01:40:00Z', since: '2027-02-10T01:40:00Z', firstWords: MAYAS_TICKET, waitingFor: 'Us' };

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

test('a customer whose home is not finished has no Help part', async () => {
  backend(MAYA_SIGNED_IN, HER_PORTAL);
  open('/portal/customer');
  await openTab('Emails');
  expect(await screen.findByRole('heading', { name: 'Emails from us' })).toBeInTheDocument();
  expect(screen.getAllByRole('tab').map((tab) => tab.textContent)).toEqual(['Your home', 'Emails']);
  expect(screen.queryByRole('heading', { name: 'Help' })).not.toBeInTheDocument();
  expect(screen.queryByRole('heading', { name: 'Your support package' })).not.toBeInTheDocument();
  expect(screen.queryByText("What you'll also find here")).not.toBeInTheDocument();
});

test('Help: she writes in her own words, the ticket is opened once, and the new email shows without loading the page again', async () => {
  let emails: unknown[] = [];
  const opened = vi.fn(() => {
    emails = [{ id: 30, requestId: 1, kind: 'ticket-answer', address: 'maya.okafor@example.com', subject: 'We answered you', body: 'Hi Maya. We wrote to you.', link: '/portal/customer/tickets/4', sentAt: '2027-02-10T14:05:00Z' }];
    return myHelp({ tickets: [HER_TICKET], says: THANKS });
  });
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/help': myHelp(), 'POST /api/my/tickets': opened, 'GET /api/my/emails': () => emails });
  open('/portal/customer');
  const user = userEvent.setup();
  await openTab('Emails');
  expect(screen.getByText("We haven't emailed you yet.")).toBeInTheDocument();
  await openTab('Help');
  const help = await screen.findByRole('region', { name: 'Help' });
  expect(help).toHaveTextContent(SAFETY);
  expect(help).toHaveTextContent('Free help untilFebruary 27, 2027 Free now');
  expect(help).toHaveTextContent('Warranty untilJanuary 28, 2028 Under warranty');
  expect(help).toHaveTextContent('Your packageNo package');
  expect(within(help).getByText("You haven't asked us anything yet.")).toBeInTheDocument();

  const form = within(help).getByRole('form', { name: 'Ask for help' });
  expect(within(form).getByRole('radio', { name: 'I have a question' })).toBeChecked();
  await user.click(within(form).getByRole('button', { name: 'Send' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Please write what you need help with.');
  expect(opened).not.toHaveBeenCalled();

  await user.click(within(form).getByRole('button', { name: 'Load sample data' }));
  expect(within(form).getByRole('textbox', { name: /What do you need help with/ })).toHaveValue(MAYAS_TICKET);
  // A double click opens one ticket.
  await user.dblClick(within(form).getByRole('button', { name: 'Send' }));
  await waitFor(() => expect(opened).toHaveBeenCalledTimes(1));
  expect(opened).toHaveBeenCalledWith({ requestId: 1, kind: 'Question', text: MAYAS_TICKET, tickets: 0 });

  expect(await within(help).findByRole('status')).toHaveTextContent(THANKS);
  const row = within(within(help).getByRole('table', { name: 'Your questions, and our answers' })).getAllByRole('row')[1];
  expect(row).toHaveTextContent(`${MAYAS_TICKET}Tue, Feb 9, 8:40 pmNewUs`);
  expect(within(row).getByRole('link', { name: MAYAS_TICKET })).toHaveAttribute('href', '/portal/customer/tickets/4');
  expect(within(form).getByRole('textbox', { name: /What do you need help with/ })).toHaveValue('');

  // The email we sent is in her list at once, open, with a link to the ticket.
  await openTab('Emails');
  await screen.findByRole('heading', { name: 'We answered you' });
  const email = foldOf('We answered you');
  expect(email).toHaveAttribute('open');
  expect(within(email).getByRole('link', { name: 'Read our message, and answer' })).toHaveAttribute('href', '/portal/customer/tickets/4');
});

test('Help says what the backend refuses, in its own words', async () => {
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/help': myHelp(),
    'POST /api/my/tickets': answer(400, { message: 'Your page is out of date. Look at it again before you send this.' }),
  });
  open('/portal/customer');
  const user = userEvent.setup();
  await openTab('Help');
  const form = await screen.findByRole('form', { name: 'Ask for help' });
  await user.type(within(form).getByRole('textbox', { name: /What do you need help with/ }), 'A plug clicks.');
  await user.click(within(form).getByRole('button', { name: 'Send' }));
  expect(await within(form).findByRole('alert')).toHaveTextContent('Your page is out of date. Look at it again before you send this.');
  expect(within(form).getByRole('textbox', { name: /What do you need help with/ })).toHaveValue('A plug clicks.');
});

test('after the 30 days, without a package: a question shows the help articles and the packages, and a warranty problem still reaches us', async () => {
  const opened = vi.fn(() => myHelp({ homes: [home({ freeHelpNow: false, personalHelp: false })], says: THANKS }));
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/help': myHelp({ homes: [home({ freeHelpNow: false, personalHelp: false })] }),
    'POST /api/my/tickets': opened,
  });
  open('/portal/customer');
  const user = userEvent.setup();
  await openTab('Help');
  const form = await screen.findByRole('form', { name: 'Ask for help' });
  const note = within(form).getByRole('note');
  expect(note).toHaveTextContent('Your 30 days of free help ended on February 27, 2027');
  expect(note).toHaveTextContent("Our help articles are always free, and they answer most questions. For personal help from a team member, you can take a package under \"Support package\". You don't have to.");
  expect(note).toHaveTextContent("If something we installed doesn't work, choose that above instead: your warranty covers it until January 28, 2028.");
  expect(within(note).getByRole('link', { name: 'Read the help articles' })).toHaveAttribute('href', '/help');
  expect(within(form).queryByRole('button', { name: 'Send' })).not.toBeInTheDocument();

  await user.click(within(form).getByRole('radio', { name: "Something you installed doesn't work" }));
  await user.type(within(form).getByRole('textbox', { name: /What do you need help with/ }), 'The plug in the kitchen stopped working.');
  await user.click(within(form).getByRole('button', { name: 'Send' }));
  await waitFor(() => expect(opened).toHaveBeenCalledWith({ requestId: 1, kind: 'Something we installed', text: 'The plug in the kitchen stopped working.', tickets: 0 }));
});

test('after the warranty, a repair is a new quote', async () => {
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/help': myHelp({ homes: [home({ freeHelpNow: false, warrantyNow: false, personalHelp: true })], yourPackage: PLUS }),
  });
  open('/portal/customer');
  const user = userEvent.setup();
  await openTab('Help');
  const form = await screen.findByRole('form', { name: 'Ask for help' });
  // With a package a question still reaches a person.
  expect(within(form).getByRole('button', { name: 'Send' })).toBeInTheDocument();
  await user.click(within(form).getByRole('radio', { name: "Something you installed doesn't work" }));
  expect(within(form).getByRole('note')).toHaveTextContent('Your warranty ended on January 28, 2028A repair is now a new quote. Choose "I want something new" in your request under "Your home"');
  expect(within(form).queryByRole('button', { name: 'Send' })).not.toBeInTheDocument();
});

test('her ticket: she reads our answer, and only she says "This solved it", once', async () => {
  const solved = vi.fn(() =>
    conversation({ status: 'Solved', since: SOLVED.since, messages: [...conversation().messages, IT_WORKS], canSolve: false, writeLabel: 'Open it again', seen: { statusId: 3, changes: 3 }, says: "Thank you, Maya. We're glad it's solved." }),
  );
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/tickets/4': conversation(), 'POST /api/my/tickets/4/solved': solved });
  open('/portal/customer/tickets/4');
  const user = userEvent.setup();
  expect(await screen.findByRole('heading', { level: 1, name: 'Your question, and our answers' })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Back to your page' })).toHaveAttribute('href', '/portal/customer');
  expect(await screen.findByText('We answered. Did it solve it? Only you can say so.')).toBeInTheDocument();
  const messages = within(screen.getByRole('list', { name: 'Messages' })).getAllByRole('listitem');
  expect(messages[0]).toHaveTextContent(`You · Tue, Feb 9, 8:40 pm${MAYAS_TICKET}`);
  expect(messages[1]).toHaveTextContent('Sam Carter, Customer support specialist · Wed, Feb 10, 9:05 am');
  expect(messages[1]).toHaveTextContent('change 10 minutes to 30');

  await user.click(screen.getByRole('button', { name: 'Load sample data' }));
  await user.dblClick(screen.getByRole('button', { name: 'This solved it' }));
  await waitFor(() => expect(solved).toHaveBeenCalledTimes(1));
  expect(solved).toHaveBeenCalledWith({ seen: { statusId: 2, changes: 2 }, text: 'It works. Thank you.' });

  expect(await screen.findByRole('status')).toHaveTextContent("Thank you, Maya. We're glad it's solved.");
  expect(screen.getByText('Solved')).toBeInTheDocument();
  expect(screen.getByText('You said this is solved on Wed, Feb 10, 9:00 pm. If it comes back, write to us here.')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'This solved it' })).not.toBeInTheDocument();
  expect(screen.getByRole('textbox', { name: /Open it again/ })).toHaveValue('');
});

test('her ticket: she writes back, an empty message is not sent, a closed ticket says how to open it again, and a visit shows', async () => {
  const wrote = vi.fn(() => conversation({ status: 'New', canSolve: false, writeLabel: 'Add something', says: 'Thank you, Maya. A team member will answer you on the next working day.' }));
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/tickets/4': conversation({
      status: 'Closed',
      reason: 'no answer',
      canSolve: false,
      writeLabel: 'Open it again',
      visits: [
        { why: 'The plug in the kitchen stopped working.', day: '2027-02-18', time: '5:30 pm', whoGoes: 'Dana Brooks', whatWeDid: null, doneAt: null },
        { why: 'A sensor fell off.', day: null, time: null, whoGoes: null, whatWeDid: null, doneAt: null },
        { why: 'A bulb flickered.', day: '2027-02-12', time: '9:00 am', whoGoes: 'Dana Brooks', whatWeDid: 'We brought a new bulb.', doneAt: '2027-02-12T14:30:00Z' },
      ],
    }),
    'POST /api/my/tickets/4/messages': wrote,
  });
  open('/portal/customer/tickets/4');
  const user = userEvent.setup();
  expect(await screen.findByText('Closed: no answer')).toBeInTheDocument();
  expect(screen.getByText("We didn't hear back from you, so we closed this. Write to us here, and it opens again.")).toBeInTheDocument();
  expect(screen.getByText('We are coming to fix it').parentElement).toHaveTextContent('The plug in the kitchen stopped working.Thursday, February 18, 5:30 pm. Dana Brooks comes.');
  expect(screen.getByText('An installation specialist will call you').parentElement).toHaveTextContent('They call you to find a time that suits you.');
  expect(screen.getByText('We came to fix it').parentElement).toHaveTextContent('Fri, Feb 12, 9:30 am: We brought a new bulb.');
  expect(screen.queryByRole('button', { name: 'This solved it' })).not.toBeInTheDocument();

  await user.click(screen.getByRole('button', { name: 'Send my message' }));
  expect(screen.getByRole('alert')).toHaveTextContent('Please write your message.');
  expect(wrote).not.toHaveBeenCalled();
  await user.type(screen.getByRole('textbox', { name: /Open it again/ }), 'It came back.');
  await user.click(screen.getByRole('button', { name: 'Send my message' }));
  await waitFor(() => expect(wrote).toHaveBeenCalledWith({ seen: { statusId: 2, changes: 2 }, text: 'It came back.' }));
  expect(await screen.findByRole('status')).toHaveTextContent('A team member will answer you on the next working day.');
});

test("another customer's ticket is like one that doesn't exist, and a wrong address says so", async () => {
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/tickets/9': answer(404, { message: 'You have no ticket with this number.' }) });
  const other = open('/portal/customer/tickets/9');
  expect(await screen.findByRole('alert')).toHaveTextContent('You have no ticket with this number.');
  other.unmount();

  backend(MAYA_SIGNED_IN, HER_PORTAL);
  open('/portal/customer/tickets/abc');
  expect(await screen.findByRole('heading', { name: "This page doesn't exist" })).toBeInTheDocument();
});

test('her package: she takes Plus with the pretend payment, a failed payment changes nothing, and no card is asked for', async () => {
  const taken = vi.fn((sent: unknown) =>
    (sent as { paymentWorks: boolean }).paymentWorks
      ? myHelp({ yourPackage: PLUS, says: 'Thank you. Your package starts today.' })
      : answer(400, { message: "The payment didn't work, so nothing was paid and nothing changed. Please try again." }),
  );
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/help': myHelp(), 'POST /api/my/package': taken });
  open('/portal/customer');
  const user = userEvent.setup();
  await openTab('Support package');
  const card = await screen.findByRole('region', { name: 'Your support package' });
  expect(card).toHaveTextContent("You don't have to take one.");
  expect(card).toHaveTextContent('No package$0The help articles, and your warranty.What you have now');
  expect(card).toHaveTextContent('Plus$12 a monthPersonal help from a team member, by message or by phone.');
  expect(card).toHaveTextContent('Care$25 a month');
  expect(card).toHaveTextContent('This is a pretend payment. No card is needed, and no money moves.');
  expect(within(card).queryByRole('textbox')).not.toBeInTheDocument();

  await user.click(within(card).getByRole('button', { name: 'Try a payment that fails' }));
  expect(await within(card).findByRole('alert')).toHaveTextContent("The payment didn't work, so nothing was paid and nothing changed. Please try again.");
  expect(within(card).getByRole('button', { name: 'Take Plus and pay $12' })).toBeEnabled();

  await user.dblClick(within(card).getByRole('button', { name: 'Take Plus and pay $12' }));
  await waitFor(() => expect(taken).toHaveBeenCalledTimes(2));
  expect(taken).toHaveBeenLastCalledWith({ requestId: 1, packageKey: 'plus', paymentWorks: true });
  expect(await within(card).findByText('Plus', { selector: 'strong' })).toBeInTheDocument();
  expect(card).toHaveTextContent('You havePlus, $12 a monthPaid untilApril 1, 2027 Paid');
  // The thanks show where she is, and under "Help" too.
  expect(within(card).getByRole('status')).toHaveTextContent('Thank you. Your package starts today.');
  await openTab('Help');
  expect(screen.getByRole('region', { name: 'Help' })).toHaveTextContent('Thank you. Your package starts today.');
});

test('her package: she pays the next month once, sees the months she paid, and stops it after being asked', async () => {
  const twoMonths = { ...PLUS, paidUntil: '2027-05-01', months: [...PLUS.months, { from: '2027-04-01', until: '2027-05-01', amountCents: 1200, paidAt: '2027-03-20T15:00:00Z' }] };
  const paid = vi.fn(() => myHelp({ yourPackage: twoMonths, says: 'Thank you. The next month is paid.' }));
  const stopped = vi.fn(() => myHelp({ says: 'Your Plus package is stopped. You pay nothing more.' }));
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/help': myHelp({ yourPackage: { ...PLUS, paidNow: false } }),
    'POST /api/my/package/pay': paid,
    'POST /api/my/package/stop': stopped,
  });
  open('/portal/customer');
  const user = userEvent.setup();
  await openTab('Support package');
  const card = await screen.findByRole('region', { name: 'Your support package' });
  expect(card).toHaveTextContent('Paid untilApril 1, 2027 Not paid');
  expect(card).toHaveTextContent('The month you paid for is over, so your package is resting.');
  // A package that isn't paid gives no personal help, so Help says "No package".
  await openTab('Help');
  expect(screen.getByRole('region', { name: 'Help' })).toHaveTextContent('Your packageNo package');
  await openTab('Support package');

  await user.dblClick(within(card).getByRole('button', { name: 'Pay the next month: $12' }));
  await waitFor(() => expect(paid).toHaveBeenCalledTimes(1));
  expect(paid).toHaveBeenCalledWith({ paidUntil: '2027-04-01', paymentWorks: true });
  await waitFor(() => expect(card).toHaveTextContent('Paid untilMay 1, 2027 Paid'));
  expect(within(card).getByRole('button', { name: 'Paid' })).toBeDisabled();
  // The months are one closed line that says how many, and opens on click.
  expect(foldOf('The months you paid', card)).not.toHaveAttribute('open');
  expect(foldOf('The months you paid', card)).toHaveTextContent('2 months');
  await openFold('The months you paid', card);
  const months = within(within(card).getByRole('table', { name: 'The months you paid' })).getAllByRole('row');
  expect(months).toHaveLength(3);
  expect(months[1]).toHaveTextContent('March 2, 2027 to April 1, 2027$12Tue, Mar 2, 10:00 am');

  await user.click(within(card).getByRole('button', { name: 'Stop my package' }));
  const ask = within(card).getByRole('group', { name: 'Stop my package' });
  // The keyboard follows the question, and comes back to the button.
  expect(ask).toHaveFocus();
  expect(ask).toHaveTextContent("Stop your Plus package? You pay nothing more. What you paid for this month isn't paid back");
  expect(stopped).not.toHaveBeenCalled();
  await user.click(within(ask).getByRole('button', { name: 'Keep my package' }));
  expect(within(card).queryByRole('group', { name: 'Stop my package' })).not.toBeInTheDocument();
  expect(within(card).getByRole('button', { name: 'Stop my package' })).toHaveFocus();
  await user.click(within(card).getByRole('button', { name: 'Stop my package' }));
  await user.click(within(card).getByRole('button', { name: 'Yes, stop it' }));
  await waitFor(() => expect(stopped).toHaveBeenCalledTimes(1));
  expect(await within(card).findByRole('button', { name: 'Take Plus and pay $12' })).toBeInTheDocument();
  expect(within(card).getByRole('status')).toHaveTextContent('Your Plus package is stopped. You pay nothing more.');
  expect(within(card).getByRole('status')).toHaveFocus();
  await openTab('Help');
  expect(screen.getByRole('region', { name: 'Help' })).toHaveTextContent('Your Plus package is stopped. You pay nothing more.');
});

test('the thanks for her package go away before the next payment, so they never stand beside a payment that failed', async () => {
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/help': myHelp(),
    'POST /api/my/package': myHelp({ yourPackage: PLUS, says: 'Thank you. Your package starts today.' }),
    'POST /api/my/package/pay': answer(400, { message: "The payment didn't work." }),
  });
  open('/portal/customer');
  const user = userEvent.setup();
  await openTab('Support package');
  const card = await screen.findByRole('region', { name: 'Your support package' });
  await user.click(within(card).getByRole('button', { name: 'Take Plus and pay $12' }));
  expect(await within(card).findByText('Thank you. Your package starts today.')).toBeInTheDocument();
  await user.click(within(card).getByRole('button', { name: 'Try a payment that fails' }));
  expect(await within(card).findByRole('alert')).toHaveTextContent("The payment didn't work.");
  expect(within(card).queryByText('Thank you. Your package starts today.')).not.toBeInTheDocument();
});

test('"Are you happy with your home?": she answers yes or no in her own words, once', async () => {
  const asked: MyHelp = myHelp({ homes: [home({ freeHelpNow: false, personalHelp: false, happy: { asked: true, askedAt: '2027-03-01T14:00:00Z', happy: null, words: null, answeredAt: null } })] });
  const HER_ANSWER = "Yes. I don't walk around at night anymore.";
  const said = vi.fn(() =>
    myHelp({ homes: [home({ freeHelpNow: false, personalHelp: false, happy: { asked: true, askedAt: '2027-03-01T14:00:00Z', happy: true, words: HER_ANSWER, answeredAt: '2027-03-02T03:00:00Z' } })], says: 'Thank you, Maya.' }),
  );
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/help': asked, 'POST /api/my/requests/1/happy': said });
  open('/portal/customer');
  const user = userEvent.setup();
  const card = await screen.findByRole('region', { name: 'Are you happy with your home?' });
  expect(card).toHaveTextContent('Your 30 days of free help ended on February 27, 2027.');
  expect(card).toHaveTextContent('A "No" goes straight to a team member, who answers you on the next working day.');

  await user.click(within(card).getByRole('button', { name: 'Send my answer' }));
  expect(within(card).getByRole('alert')).toHaveTextContent('Choose yes or no.');
  expect(said).not.toHaveBeenCalled();

  await user.click(within(card).getByRole('button', { name: 'Load sample data' }));
  expect(within(card).getByRole('radio', { name: 'Yes' })).toBeChecked();
  await user.dblClick(within(card).getByRole('button', { name: 'Send my answer' }));
  await waitFor(() => expect(said).toHaveBeenCalledTimes(1));
  expect(said).toHaveBeenCalledWith({ happy: true, words: HER_ANSWER });

  const after = await screen.findByRole('region', { name: 'Are you happy with your home?' });
  expect(within(after).getByRole('status')).toHaveTextContent(`You answered Yes on Mon, Mar 1, 10:00 pm: "${HER_ANSWER}"`);
  expect(within(after).queryByRole('button', { name: 'Send my answer' })).not.toBeInTheDocument();
});

test('a "No" tells her that a ticket is open, and the question is not there before we ask', async () => {
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/help': myHelp({ homes: [home({ happy: { asked: true, askedAt: '2027-03-01T14:00:00Z', happy: false, words: null, answeredAt: '2027-03-02T03:00:00Z' } })] }),
  });
  const no = open('/portal/customer');
  const card = await screen.findByRole('region', { name: 'Are you happy with your home?' });
  expect(card).toHaveTextContent('You answered No on Mon, Mar 1, 10:00 pm.');
  expect(card).toHaveTextContent('Your answer opened a ticket under "Help", and a team member will answer you on the next working day.');
  no.unmount();

  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/help': myHelp() });
  open('/portal/customer');
  await openTab('Help');
  expect(await screen.findByRole('region', { name: 'Help' })).toBeInTheDocument();
  await openTab('Your home');
  expect(screen.queryByRole('region', { name: 'Are you happy with your home?' })).not.toBeInTheDocument();
});

test('the moment her home is finished, Help and her support package are there without loading the page again', async () => {
  let finished = false;
  const request = (status: string) => ({
    id: 1, picked: 'I want to automate my home', arrived: '2027-01-13T00:42:00Z', zipCode: '17011', status, reason: null, forYou: 'Thank you.',
    callAt: null, callWords: null, asksForATime: status !== 'Finished', yourAnswer: null, requirements: null, homeCheck: null, visit: null, quote: null, yourQuestion: null,
  });
  backend(MAYA_SIGNED_IN, {
    ...HER_PORTAL,
    'GET /api/my/requests': [request('Testing')],
    'GET /api/my/help': () => (finished ? myHelp() : { homes: [], yourPackage: null, offers: [], tickets: [], safety: '', says: null }),
    'POST /api/my/requests/1/good-time': () => ((finished = true), [request('Finished')]),
  });
  open('/portal/customer');
  const user = userEvent.setup();
  await user.type(await screen.findByLabelText(/When is a good time for our call/), 'Now');
  await user.click(screen.getByRole('button', { name: 'Send my answer' }));
  expect(await screen.findByRole('tab', { name: 'Help' })).toBeInTheDocument();
  expect(screen.getByRole('tab', { name: 'Support package' })).toBeInTheDocument();
});

test('Help says when it cannot be loaded, and tries again', async () => {
  let works = false;
  backend(MAYA_SIGNED_IN, { ...HER_PORTAL, 'GET /api/my/help': () => (works ? myHelp() : answer(500, { message: 'Something went wrong. Please try again.' })) });
  open('/portal/customer');
  const user = userEvent.setup();
  const alert = await screen.findByRole('alert');
  expect(alert).toHaveTextContent('Something went wrong. Please try again.');
  works = true;
  await user.click(within(alert).getByRole('button', { name: 'Try again' }));
  await openTab('Help');
  expect(await screen.findByRole('region', { name: 'Help' })).toBeInTheDocument();
});

test('the page of a contact-form question opens with its secret link, and never without', async () => {
  const solved = vi.fn(() => conversation({ id: 2, status: 'Solved', canSolve: false, writeLabel: 'Open it again', says: "Thank you, Jordan. We're glad it's solved." }));
  const asked = vi.fn(() => conversation({ id: 2 }));
  backend(NOBODY, { 'POST /api/contact/question': asked, 'POST /api/contact/question/solved': solved });
  const page = open('/contact/question#secret-link-1');
  const user = userEvent.setup();
  expect(await screen.findByRole('heading', { level: 1, name: 'Your question, and our answers' })).toBeInTheDocument();
  expect(await screen.findByRole('list', { name: 'Messages' })).toBeInTheDocument();
  expect(asked).toHaveBeenCalledWith({ link: 'secret-link-1' });
  // Only Maya's own page has the button that fills in her words.
  expect(screen.queryByRole('button', { name: 'Load sample data' })).not.toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: 'This solved it' }));
  await waitFor(() => expect(solved).toHaveBeenCalledWith({ link: 'secret-link-1', seen: { statusId: 2, changes: 2 }, text: '' }));
  expect(await screen.findByRole('status')).toHaveTextContent("Thank you, Jordan. We're glad it's solved.");
  page.unmount();

  backend(NOBODY, { 'POST /api/contact/question': answer(404, { message: "This link doesn't work. Please use the one in our email." }) });
  open('/contact/question');
  expect(await screen.findByRole('alert')).toHaveTextContent("This link doesn't work. Please use the one in our email.");
});

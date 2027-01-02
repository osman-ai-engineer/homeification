# Homeification

Homeification is a fictional smart-home company, made for training. Its people, prices and customers are invented.

This repository is the company's platform: the website customers use, the portals its people work in, and the database behind them. It is the hands-on project of Osman Academy's Claude Certifications program.

## How it is built

Three tiers, one folder each:

| Folder | Tier | Built with |
|---|---|---|
| `web` | Presentation: the public pages, the customer portal and the admin portal | React, TypeScript, Vite |
| `backend` | Application: the rules of the company | Java 17, Spring Boot |
| `database` | Data: the tables, and the made-up people of the demo | PostgreSQL 17, Flyway |
| `ops` | The scripts that back up the database, prove a restore, and watch the website | Shell |
| `docs` | The business plan, the company requirements, the API, and how it runs: backups, watching, speed, page lengths, and every setting | |

Inside `backend`, each request passes through three layers: `controller` (takes the request), `service` (applies the rules), `repository` (reads and writes the database). Each layer has one folder per department.

## Before you start

**To run Homeification**, you need:

| What | Minimum |
|---|---|
| Windows | Windows 10 version 22H2, or Windows 11 version 23H2 or later, 64-bit, with WSL 2.1.5 or later and virtualization turned on |
| or a Mac | The current macOS or one of the two before it, with Apple silicon or Intel |
| or Linux | 64-bit Ubuntu, Debian, Fedora or RHEL, in a version Docker supports |
| Memory | 8 GB |
| Free disk space | 10 GB |
| Docker Desktop | Installed and running. It is free for personal use and for education |
| Git | To download the project. Or use **Code**, then **Download ZIP**, on GitHub |
| Internet | For the first start, which downloads what it needs |
| Ports 8080 and 5432 | Not used by another program. A PostgreSQL of your own often uses 5432: stop it first |

You don't need to install Java, Node or PostgreSQL. Docker brings them.

**To change the platform's code or run its tests**, you also need:

| What | Minimum |
|---|---|
| Java | JDK 17 |
| Node | 24.15 |
| Google Chrome | For the browser tests |
| Memory | 16 GB is comfortable |

## Start it

1. Run:

   ```
   docker compose up -d --build
   ```

   The first time takes a few minutes. It starts four things: the database, the package (the website and the backend), the daily backup and the watcher.
2. Wait until `docker compose ps` shows `app` as `healthy`, about 20 seconds after the build.
3. Open http://localhost:8080 and choose **Follow Maya's journey**.

You need no password. Every role has a button on the sign-in page.

The sign-in page says "Try the site as…" once, and has 13 buttons under it: the customer, then one small group for each department, in the order of her journey, and Security last. A button starts with its role ("Supply chain specialist"), with what the role opens under it. Each group has its own picture and color. The last button, "Cyber security specialist", is the admin, who also has the demo controls. This is right on your own computer. On a public website it would give anyone the admin's powers: there, set `HOMEIFICATION_DEMO_ADMIN_BUTTON=off` and give the admin a password with `HOMEIFICATION_ADMIN_PASSWORD`.

See what it writes with `docker compose logs -f app`. Stop it with `docker compose down`. Add `-v` to throw the data away and start fresh. The backups in `backups/` and the alerts in `alerts/` are folders on your computer, and stay.

The demo starts over by itself every night at 3:00 (New York time). The admin does the same at any time under "Demo controls", and so does this command, which also throws away the history:

```
docker compose down -v && docker compose up -d
```

## Work on it

You also need Java and Node: see [Before you start](#before-you-start).

```
docker compose up -d db                  # the database
cd backend && ./mvnw spring-boot:run     # the backend, on port 8080
cd web && npm install && npm run dev     # the website, on port 5173
```

Open http://localhost:5173. The website passes every `/api` request to the backend.

## Test it

| What | Command | Needs |
|---|---|---|
| The backend, against a real PostgreSQL | `cd backend && ./mvnw test` | Docker running |
| The website's pages | `cd web && npm test` | |
| The whole thing, in a real browser | `cd web && npm run e2e` | Homeification running on port 8080, and Chrome |

The backend's tests take about 20 minutes, and the browser tests about 20. A whole run of the browser tests writes its result on Technology's "Test results" page. Among them:

- `whole-journey.spec.ts` walks Maya's entire journey in one test, from the chatbot to "Are you happy with your home?", and fails on any error in the browser.
- `every-page.spec.ts` opens every page of every account, and checks that each opens in under a second, passes an accessibility check at 1280 and 390 pixels, fits a phone's screen, and is not longer than its target. A page with tabs is opened once for each tab.
- `keyboard.spec.ts` asks through the chatbot, signs in, signs the agreement and pays with the keyboard only.

The browser tests start the demo over many times. Don't run them while someone is using the same Homeification.

## What is here so far

**Part 0, the foundation.** The company's departments, teams and roles; sign-in; a portal for each department that opens only for its own roles; a history of who signed in and who was refused; the health check at `/actuator/health`.

**Part 1, the public pages and the chatbot** (steps 1 and 2 of the customer's journey).

- The public pages: Home, How it works, Pricing, Help (with search, and a page for each article) and Contact.
- The chatbot: three choices, a zip code, then a name, a phone number and an email address. It has no AI. A zip code outside the service area gets one sentence and nothing else is saved.
- One customer, one record: someone who sends their details twice stays one customer with one request, and the second time becomes a note.
- A request has a status, and every status is kept with its time, who has it and who it is waiting for. Nothing is overwritten.
- Sales and Marketing: the list of customers waiting, longest wait first. A row opens the customer's record.
- Customer Service: the questions from the contact form, and the chatbot's counts for this week and last week.
- The customer's own page shows her request and what happens next.
- Technology, and the admin on the Security portal: the demo controls. Homeification keeps its own clock, which starts on Tuesday, January 12, 2027. "Move to the next working day" moves it, and "Start the demo over" empties what customers created. "Move to the installation day: Tuesday, January 26" goes to the next day with an installation in one click: it takes the same working-day steps one after the other, so everything that happens on the days between still happens. When no installation is planned after today, the page says so and shows no button. Once a home is finished, two more buttons work the same way: "Move to the end of the free help: Monday, March 1" goes to the first working day after the 30 days of free help, the day we ask "Are you happy with your home?", and "Move to the end of the warranty: Monday, January 31, 2028" goes to the first working day after the 12-month warranty, which takes about a quarter of a minute.


**Part 2, the first call and the requirements** (step 3 of the customer's journey).

- Taking a request: a sales specialist takes a row, so the others know not to call. Another sales specialist, or the sales manager, can take over.
- The calls: "Called, no answer" saves the call and emails "We tried to call you. When is a good time?". The customer answers on their own page. "Call agreed" saves the time in the customer's words and as a time.
- The requirements: the journey's twelve questions, with the outlet guide beside them and the rule about wiring. They are read back, and saved only when the customer said yes. Each thing the customer asks for has its own row, with how to try it at the end.
- The private link: the email makes an account for a customer who has none, with a link to choose a password. The link works once, for 7 days, and only its fingerprint is saved. Then the request waits for photos, or for the customer to pick a day for the $199 visit.
- Follow-ups, on the company's clock: a new request nobody called in two working days is shown to the sales manager, and the customer gets an email. After a call without an answer we call again the next working day and on day 7, and close the request on day 30. They run when the clock moves to the next working day, and every 15 minutes.
- Closing: a request is closed with its reason, such as "Closed: changed their mind".
- Sales and Marketing: what is due today, the requests that wait for the customer, and the sales manager's page of requests that have waited too long.
- Product and Services: the outlet guide. Sales and Marketing reads it; the tangible products manager and specialists and the chief product officer change it.
- Technology, and the admin: "Emails sent", the test inbox. No email ever leaves the computer.
- The customer's own page: the agreed time, the requirements they said yes to, and the emails we sent.

**Part 3, the home check, the photos and the quote** (the rest of step 3, and step 4 of the customer's journey).

- "Check your home yourself": the guide's six steps, on a public page (`/check-your-home`). The Services team and the chief product officer keep it up to date.
- The customer's list and photos: on their own page they count the outlets and lights room by room, write down what is plugged in and what to control, add a room, and send photos. A renter also sends a document, such as a lease. Files are kept in the database: JPEG, PNG, WebP or PDF, told by their first bytes, 5 MB each at most. Only that customer, and staff who may read the record, can open one. "Send my list and photos" makes the request "Photos received".
- The $199 visit: a customer who finds the check too much work picks a working day, morning or afternoon, and pays. The payment is pretend. A payment that fails books nothing. The installation manager chooses who goes; on the day, that person enters the counts and photos, and the request goes on as "Photos received". The $199 comes off what the customer pays when they sign, and the quote shows it as its own line.
- Sales and Marketing goes through the list and photos: asks for one photo or one room again, marks the outlets a licensed electrician must change first, and saves the call at once when a photo shows a burnt or broken outlet.
- The price guide: the journey's six smart devices and prices. The tangible products team keeps it. A quote has only smart devices from the guide, at the guide's prices. For anything else the sales specialist asks Product and Services, and never guesses.
- The quote: suggested from the customer's list, checked with three questions, and emailed as "Your price is ready". It is valid for 30 days, and a sent quote is never changed. **A quote above $5,000 is not sent until the sales manager has checked it, and never by the person who wrote it.** The service refuses it, and so does the database. Exactly $5,000 needs no check.
- The customer's price: the total, every smart device, what an electrician must do first, how long it is valid, and half when they sign and half after they tested everything. They can ask a question about it, or say no.
- Follow-ups: when the photos never come, a reminder on day 3, a call on day 7, and the request is closed on day 30. A quote that takes more than two working days is shown to the sales manager, and the customer gets an email.
- New pages: Sales and Marketing has "Quotes to check" (where the sales manager's portal opens) and the price guide; Product and Services has the home-check guide, the price guide and "Questions from Sales"; Operations has "Visits" and "Open days"; Finance has "Payments", to read.

**Part 4, signing, paying and picking a day** (step 5 of the customer's journey).

- "Yes, go ahead": on their own page the customer picks a day for the installation, reads the agreement, signs it and pays the first half. **All three are saved together, or none is.** The database refuses an agreement without a payment that worked and a day.
- The day: only a working day when Operations has room, at least five working days away, because the smart devices have to arrive first. The day is checked and taken in one step in the database, so two customers never get the last place on a day.
- The agreement: its first lines say what the customer gets, what it costs, when they pay and how they can cancel. Below them are the terms of Legal and Compliance, the version that is valid that day. The full text is saved as it was signed, and is never changed, also when the terms change later. The street address is asked for again if we still don't have it.
- The signature: drawn with a finger or a mouse, or "Type my name to sign", which works with a keyboard and a screen reader. It is saved as a small picture or as the typed name.
- The first payment: half the price, less the $199 if the customer paid for a visit. The payment is pretend. When it fails nothing is signed or ordered, the day is kept for 24 hours, and the customer can try again.
- Then the status is "Signed and paid", Project Management has the request, and the customer gets "Thank you, Maya. We'll see you on January 26." with the signed agreement and the receipt, which open as pages to print.
- "It costs too much": the customer asks for fewer rooms, and a sales specialist writes a new quote. The old one stays as it was. Only the newest quote can be signed, and not after its 30 days.
- No answer to a quote: a reminder on day 3, a call on day 7, and the request is closed on day 30.
- "Cancel my installation": before the customer confirms, the page says what they get back. Two working days or more before the day, the refund policy approves the whole first payment. Later, the customer support manager decides: an amount or a refusal, with a reason, and never for a refund they asked for themselves. An accounting role in Finance pays what was approved, once. A refund is never more than what was paid.
- New pages: Legal and Compliance has "The agreement's terms" (every version, and a new version for the Legal team); Project Management opens on "New projects"; Customer Service has "Refunds to decide"; Finance's "Payments" shows the refunds to pay and the refunds paid; "Open days" shows the installations picked; the customer's record shows the day, the agreement with its signature, the payments and the refund.
- Legal and Compliance has no account on the sign-in page yet, so its page can't be opened from the sign-in page. The tests cover it.

**Part 5, the project, the order and the installation** (step 6 of the customer's journey).

- The project: a project specialist takes a request from "New projects", and runs it to the last test. Another project specialist, or the chief project officer, can take it over. The project page shows the plan (the order, the arrival, the team, the day, the email to the customer), the people and their roles, and the risks and problems: open or solved, and what we do.
- The order: the project specialist presses "Order smart devices", and the order goes to Supply Chain. A supply chain role places the order from the quote's lines, with a switch cover with a button for each sensor. Maya's order is 20, 2, 40, 12, 12 and 1. The status is "Ordered", and the supplier's bill goes to Finance, where an accounting role marks it as paid. Supply Chain ticks off how many of each smart device arrived. **Only when every smart device has arrived is the request "Ready to install".** The database refuses it earlier.
- When the order is late, or a smart device is missing, the project specialist tells the customer, who picks a new day for free on their own page.
- The team: four crews of ten, each led by an installation specialist, under one installation manager. When everything has arrived the status is "Smart devices arrived". The project specialist presses "Schedule the installation", and the job goes to the installation manager's "Installations to schedule", which shows who is free that day and how full each person's week is. **Only the installation manager or the chief operating officer chooses the team:** an installation specialist and one more installer, **only people who are not away that day and not in another home that day.** The database refuses the others. The first team makes the request "Ready to install". Two working days before the installation, a missing team is late: the project gets a problem, and the list marks it. A day away is entered in three fields, by People or by the installation manager.
- The day before, the customer gets "Dana and one more team member will be with you tomorrow, between 9 and 9:30 am.", with the installation specialist's picture. The picture is a drawing made from three numbers, never a photo. The follow-ups send it once, on the working day before.
- Installation day: the "Jobs" pages are made for a phone. The installation specialist starts the installation in the home ("Installing"), marks the hub first, and then each smart device in its room with what it controls. The page reminds them what we never do: no electrical wiring, never ask for the customer's password, and sensors only notice movement. "Finish the installation" works only when every smart device is marked or taken out. Then the status is "Testing", and the customer has their list of things to try, built from what they asked for.
- What can go wrong: the installer is sick (the installation manager sends someone else; if nobody is free, the customer picks a new day for free or gets their money back through the refund policy); nobody is home (the call and the 15-minute wait are recorded, and the customer picks a new day); the customer forgot something (an extra from the price guide, **added to the last payment only when the customer says yes in writing on their own page**); an outlet is loose or hot (we don't use it, the customer is told to call a licensed electrician, and the plug comes off the last payment); a room is too far from the hub (the hub is moved, and a note says so).
- Only the installation specialist of a job marks its smart devices. Another one is refused, and the refusal is in the history. A double click, or two people at once, never orders or installs anything twice.
- New pages: Project Management has "My projects" and the project page; Operations has "Jobs", "Orders", "Installations to schedule" and "Calendar" (with the days away); Finance has "Supplier bills"; People has "Days away"; the customer's own page shows who is coming, what has arrived, a new day to pick when we ask, extras to say yes or no to, and at "Testing" the list; the customer's record shows the project, the order, the team, each installed smart device by room, and the extras.
- People has no account on the sign-in page yet, so its page can't be opened from the sign-in page. The installation manager enters days away for the crews on the calendar. The tests cover both.

**Part 6, the test list, the fixes and the last payment** (step 7 of the customer's journey).

- The test list is on the customer's own page: one line for each thing they asked for on the first call, with what they try. They answer every line with Yes or No, and a No needs their own words. Each time they send the list is a round, and every round is kept.
- **The check: the page lets the customer sign and pay only when every answer of the newest round is Yes.** We don't decide that it works. They do. While an answer is No, they don't pay, and nobody asks them to. The database refuses a signed list with a No on it, and a last payment without a signed list.
- A No: the status is "Something to fix", the installation specialist has it, and it waits for Operations. On "Jobs" the installation specialist sees the list with the No, calls the customer (saved as a call), plans a time (the day, the time and who goes), and after the fix writes what was done. Then the status is "Testing" again, and it waits for the customer. **A fix costs the customer nothing.**
- Signing and paying: the customer signs with the same signature as the agreement, and pays the last payment with the pretend button. The amount is the second half, with the extras they said yes to, and less the smart devices taken out ($1,500 for Maya). The signature and the payment are saved together, or neither is.
- Then the status is "Finished": Customer Service has the request, and it waits for nobody. The customer gets an email with the signed list and the receipt, which open as pages to print. **The first 30 days of help are free, and everything we installed has a 12-month warranty. Both start the moment the customer signs**, and both dates are saved and shown on their page and on the record. Finance sees both payments, the project specialist closes the project, and Customer Service has the customer on "Customers", with what is in their home and where.
- What can go wrong: the customer doesn't try the list (a reminder on day 3, a call that is due on "Jobs" on day 7, and then the installation specialist offers to go through it on the phone and types the answers, which are marked as entered with the customer; the customer still signs and pays themselves); a smart device is broken (replaced for free); we can't make something work (the smart devices are taken out, their price comes off the last payment, and that line of the list no longer needs a Yes); the customer wants something new (a new request for the same customer and home, which starts at Sales and doesn't hold up this one); the last payment fails (the list is still signed and the request is still "Finished", the help and the warranty go on, a reminder on day 3, Finance's call on day 7, and on day 30 Finance agrees on a way to pay in equal parts, which the customer pays one by one on their own page).
- No money is counted twice: a double click never signs or pays twice, the database refuses a last payment above what is still open, and what is paid is never more than what is owed.
- A typed signature must be the customer's own name, for the agreement, for an extra and for the test list: at least two letters, the same name whatever the capitals and the spaces. An amount in cents that is not a whole number is refused, never rounded.
- New pages: the customer's own page at "Testing", "Something to fix" and "Finished" (the list, the planned fix, the signature and the payment, the dates of the free help and the warranty, every smart device by room, the signed list); "Jobs" lists the customers with something to fix first, and the job page has the call, the answers on the phone, the plan and the fix; Finance's "Payments" has "Last payments" with "Payments we're waiting for"; "My projects" has "Projects to close"; Customer Service has "Customers"; the customer's record shows the test list round by round, the fixes, the signed list and both payments.

**Part 7, tickets, refunds and "Are you happy with your home?"** (steps 8 and 9 of the customer's journey).

- Help is on the customer's own page once their home is finished. They write in their own words, and it becomes a ticket on their record. The page answers "Thank you, Maya. A team member will answer you on the next working day." A ticket has its own statuses, and none of them is ever changed: "New" (nobody has it yet, and it waits for Customer Service), "Answered" (a customer support specialist has it, and it waits for the customer) and "Solved". The request stays "Finished".
- **The check: a ticket is solved only when the customer says so**, with the button "This solved it" and their own words if they like. If they never write back, we ask once more on day 3, and on day 7 the ticket is "Closed: no answer". Writing in it opens it again.
- Customer Service's portal opens on "Tickets": what waits for us first, and there a customer with the Care package before the others, then the oldest. A customer support specialist takes a ticket, and its page shows the rest of the customer's record beside it: which smart device is in which room, how it was set up, and what was fixed. From there they answer (the customer gets an email), save a call ("I'll call you"), hand a problem to Operations, give money back, and tell Operations and Product and Services what the ticket taught us. Both departments read that on "What we learned" on their own portals, without the customer's name, and say when they have taken it up.
- A problem handed to Operations is a fix on "Jobs", as in step 7: the installation specialist calls, plans a time and goes back. **A smart device that stops working within 12 months is replaced for free.** After the warranty it is a new quote, which the customer asks for with "I want something new".
- A question from the contact form is a ticket with no customer. It is answered by email, and whoever asked reads the answers on a page that opens only with the secret link from that email. **If someone asks about a customer's home, we tell them nothing**: such a ticket never shows or links any customer's record, and its page reminds the specialist of the rule. The safety answers (a burning smell or a hot outlet; the internet at home is down) are ready to insert, in the journey's words.
- Support packages: no package, Plus for $12 a month, or Care for $25 a month, kept by Product and Services. The first 30 days of help are free for everyone. After them, a customer without a package who asks for personal help is shown the help articles and the packages, and can still report a problem with something we installed while the warranty runs. A customer takes or stops a package on their own page and pays month by month with the pretend button. They don't have to. Care customers get a review call once a year, which shows on "Packages" when it is due.
- Refunds from a ticket: **a customer support specialist approves up to $100 for one customer in all**: every refund that customer has had counts, on every ticket and every request. Above that, the refund waits on "Refunds to decide" for the customer support manager. Nobody decides a refund they asked for, and a refund is never more than the customer paid. Finance pays, and the customer gets an email. The service refuses the rest, and so does the database.
- "Are you happy with your home?": on the next working day after the 30 days of free help end, the follow-ups send the email with the one question, once, and what comes next. The customer answers on their own page, yes or no, in their own words, once. **A "No" opens a ticket at once**, and the customer support manager has it. Executive Leadership's portal has "What customers say": this week's answers, newest first, with a first name and how long the journey took. Customer Service reads the same, with a link to the record.
- Help articles: the Customer experience team adds, changes and takes out articles on "Help articles", and the public help center shows the result at once.
- The customer's "Emails from us" list now shows a new email as soon as something they do sends one, without loading the page again.
- New pages: the customer's own page has "Are you happy with your home?", "Help" with their tickets, the page of one ticket, and "Your support package"; the public page of a contact-form question; Customer Service has "Tickets", the ticket page, "Packages", "What customers say" and "Help articles"; Operations and Product and Services have "What we learned", and Product and Services has "Support packages"; Executive Leadership has "What customers say"; the customer's record shows each ticket with its statuses (who has it, who it waits for, and how long), its messages, calls, visits and refunds, the package, and the answer.
- Not built: deleting a customer's details when they ask ("Closed: details deleted"), and taking back hardware that was never opened.

**Part 8, the simple pages for People and Security, and the weekly results.**

- The company has 100 people: the 14 named people of the demo, the installers, and 47 more with made-up names, so every department has the headcount of the company document (Executive Leadership 2, Legal and Compliance 3, People 5, Finance 6, Product and Services 5, Sales and Marketing 12, Operations 47, Customer Service 7, Technology 6, Project Management 5, Security 2). Only the 13 demo accounts can sign in.
- People's portal opens on "The company": every department, its teams and roles, and who fills each role today. A role nobody fills is shown as open. "Changes to roles and pay" lists what waits for a decision and what was decided, and "Days away" is in the same menu.
- A person's page shows their name, work email, every role they had (a promotion is a new line), and their training. **A person's name, roles, department and work email are for everyone in the company. Their address, phone and emergency contact are for People and for that person. Their pay is for People, Finance and that person.** The backend keeps this: each private part has its own address, and a refusal is written in the history.
- "Who is who" is in every department's menu, and "My page" is in the header for everyone who works here: their own record, whole. A manager also sees the days away of their team, a chief of their department, and the founder and the chief executive officer of the company.
- **Nobody approves their own work.** A role, the end of a role, a promotion along the ladder (associate, analyst, specialist, manager, chief) and a raise are proposed by People on the person's page, and decided by someone else on "My page": the chief of the role's department, or the chief executive officer or the founder; for a chief's role only those two; for a raise the chief people officer or the chief financial officer. Never whoever proposed it, and never the person it is about. The change happens on the day it is approved: a promotion ends one line of `role_assignments` and starts the next, and a raise ends one line of `employment` and starts the next, so nothing is overwritten.
- The database keeps its own rules: a person has one employment at a time, a contract always has an end date, and nobody is paid less than the lowest pay in `employment_rules`.
- Security's pages: "Accounts" (close and reopen an account, which signs its owner out at once; send a customer a new link to choose a password; an account of the sign-in page stays open), "Who may do what" (every role with its permissions, read only, with a search), "Who is signed in" (and signing someone out), "History" (by person, role, action and day; what was refused is marked; read only, 25 lines a page) and "Incidents" (what happened, when, and what we did).
- **Five wrong passwords in a row pause sign-in for that account for 15 minutes**, and the history says so. The buttons of the sign-in page keep working.
- Executive Leadership's portal opens on "The week's results" for the founder and the chief executive officer: how many people asked, got a price, signed, got a finished home and were closed (and why), beside the week before; the money (sales signed, payments received, refunds paid, supplier bills paid); the goals, each beside the week's number; and the last eight weeks. Nothing is kept for this page: every number is counted from the other departments' data.
- **How long customers wait, and for whom.** Every status was kept with its time, so the days are added up by who we waited for: Homeification, the day the customer picked, the supplier, and the customer. For Maya: 16 days in all; Homeification almost 6 days, the day she picked almost 5, the supplier just over 3, and Maya just over 2. The page names our longest wait: the weekend between signing and the order. One customer's breakdown is on their record too.
- Tables without pages yet, each with its rules and a small seed: payroll (`hours_worked`, `pay_runs`, `payslips`), `budgets`, `policies`, `responsibilities`, `role_skills`, `training`, `licenses` and `insurance`.
- New pages: People has "The company", "Changes to roles and pay" and "Days away"; every department has "Who is who", the page of one person, and "My page"; Security has "Accounts", "Who may do what", "Who is signed in", "History" and "Incidents"; Executive Leadership has "The week's results"; the customer's record shows "How long it took, and who we waited for" once a request is finished.
- Not built: pages for payroll, budgets, hiring, training, licenses and insurance; a one-line summary from each chief. None of the 13 accounts fills a People role, so "The company", "Changes to roles and pay" and proposing a change are covered by the tests, and can't be opened in the demo.

**Part 9, backups, watching and safety.** The whole platform runs here as one package, the way a cloud would run it.

- **Backups.** The `backup` service makes a backup of the database every day in the folder `backups/`, checks that it can be read back, and keeps the newest 14. A restore never writes over a database that exists. **A restore was proved**: a backup of the running database came back into a scratch database with every table, row and rule. `docs/backups.md` has the proof and the steps.
- **Watching.** The health check says only UP or DOWN. Every request has a number, which is in the logs and in the answer. An error nobody expected shows the visitor one sentence and that number, never the error. The `watch` service asks the health check every 30 seconds. **When the website is down, it writes an alert** in `alerts/alerts.log` and enters an incident that Security sees on "Incidents". Every service starts again by itself. `docs/watching.md`.
- **Safety.**
  - Every answer carries the safety headers: a Content-Security-Policy that lets a page load only our own files, no framing, no referrer, and no camera, microphone, place or payment.
  - Ready for an encrypted connection: behind an HTTPS load balancer, two settings make the cookies HTTPS-only, send `Strict-Transport-Security`, and count each visitor's own address. On this computer the website still works over plain http.
  - Limits for one address: 20 wrong sign-ins in 10 minutes, beside the pause of one account after five wrong passwords; the buttons of the sign-in page; the chatbot; the contact form; the private links. A request body is 1 MB at most.
  - No secrets in the code or in the package. The package runs as its own user, not as root, and holds no compiler.
- **The night.** Every night at 3:00 the demo starts over as brand new, and the sessions that ended are removed. The history stays.
- **"Sign out" always signs out.** Before, two requests at the same moment could refuse each other, and now and then "Sign out" failed without saying so: the next person at the same computer was still signed in. The token that protects against forged requests now stays the same for a browser, and the page says "signed out" only when the backend confirmed it.
- **Test results.** Technology, and the admin, have "Test results": each whole run of the browser tests adds a line with the version and how many passed and failed. A line is never changed.
- **Every page, checked.** A test opens every page of every account, in a fresh browser window. **Each opens in under a second** (`docs/speed.md` has the table), has no serious accessibility finding at 1280 and 390 pixels, and fits a phone's screen. The same test measures how long each page is (`docs/page-lengths.md` has the table). Another test walks Maya's whole journey in one go, and a third does the main steps with the keyboard only.
- **Short pages.** No page of a portal is longer than three screens at 1280 x 800, and the customer's own page is at most two and a half (five on a phone).
  - A big page has tabs, and shows one part at a time. The customer's page: "Your home", "Help", "Support package" and "Emails". A customer's record: "Overview", "Request", "Installation", "Money", "Help", "Emails" and "History"; a tab with nothing in it is not shown. The week's results: "The week", "How long customers wait", "Goals" and "The last eight weeks". The address keeps the open tab (`?tab=help`).
  - A page opens on what to do now. A finished step is one line with its title, its date and one fact, and a click opens it. Emails are a list, the newest first and open. A signed agreement's words are behind "Read the agreement … signed".
  - A long list shows 20 rows at a time, with "Showing 1 to 20 of 100", Previous, Next and the page numbers. A search goes back to page 1. The history shows 25 lines.
  - The top of a portal page is one line: the department. On the installer's phone, a job shows one room open at a time.
- An address that doesn't exist shows the website's own "This page doesn't exist", and the website's files are sent compressed and kept by the browser.
- `docs/running-as-a-cloud-would.md` lists every setting the package reads. It is the input for planning AWS.
- Not built: sending an alert outside this computer (an email, a phone); a second copy of the package running at the same time (the limits and the schedules are kept in one copy's memory); writing the backend's and the pages' test runs on "Test results" by themselves (the address takes them; only the browser tests send theirs).

## The demo's clock and its states

Every rule that needs the time asks the company's clock (`CompanyClock`), never the computer. A fresh database starts in the state `brand-new`: nobody has asked for anything, and it is Tuesday, January 12, 2027.

`DemoStateService` holds the named states, and the admin chooses one under "Start the demo over". Each state after `brand-new` replays Maya's journey with the same services the pages use, at the journey's own days and times (`MayasJourney`):

| State | Where the company is |
|---|---|
| `brand-new` | Tuesday, January 12, 7:42 pm. No customers yet |
| `new-request` | Wednesday, January 13, 9:00 am. Maya asked last night, and her row is on the list |
| `waiting-for-photos` | Thursday, January 14, 12:45 pm. Maya said yes to her requirements, and has the link |
| `photos-received` | Friday, January 15, 9:00 am. Maya sent her list and three photos on Thursday at 9:30 pm: 50 outlets, 45 inside and 5 outside |
| `quote-sent` | Friday, January 15, 11:00 am. Maya has her price: $3,000, six lines, and the sentence about the electrician |
| `signed-and-paid` | Friday, January 15, 9:20 pm. Maya said "Yes, go ahead", picked Tuesday, January 26, signed, and paid $1,500. Project Management has her request |
| `ordered` | Monday, January 18, 9:00 am. Elena took the project, and Omar placed Maya's order: 20, 2, 40, 12, 12 and 1. The supplier's bill waits for Finance |
| `ready-to-install` | Thursday, January 21, 3:00 pm. Everything arrived at 2:00 pm, the bill is paid, the project specialist scheduled the installation, and the installation manager chose the team: Dana and one more |
| `installing` | Tuesday, January 26, 9:00 am. On Monday Maya was told who is coming. Dana is in her home, and nothing is marked yet |
| `testing` | Tuesday, January 26, 3:00 pm. All 87 smart devices are marked in their rooms, "Goodnight" is set up, and Maya has her list of things to try |
| `something-to-fix` | Tuesday, January 26, 10:00 pm. Maya sent her list with one No: "Not in one of the kids' rooms." Dana has it, and it waits for Operations |
| `testing-again` | Thursday, January 28, 5:30 pm. Dana called on Wednesday morning, came back on Thursday, and put the sensor on another wall. Maya tries her list again |
| `finished` | Thursday, January 28, 9:30 pm. Every answer is Yes. Maya signed her list and paid the last $1,500, and Elena closed the project. Customer Service has Maya |
| `needs-help` | Tuesday, February 9, 8:40 pm. Maya wrote under Help: "The living room light goes off while I'm reading." The ticket is "New", and nobody has it yet |
| `ticket-solved` | Thursday, February 11, 9:00 am. Sam answered on Wednesday at 9:05 am, Maya wrote "It works. Thank you." at 9:00 pm, and Sam told Operations and Product and Services what happened |
| `no-more-rounds` | Monday, March 1, 10:00 pm. Maya's free help ended on Saturday. We asked on Monday morning, and she answered: "Yes. I don't walk around at night anymore." |
| `a-busy-week` | Friday, March 5, 4:00 pm. Maya is finished and happy, and 14 more invented customers are at different steps: three more homes are finished, and others just asked, wait for a price, signed, were cancelled and refunded, or were closed. The weekly results have something to count |

`a-busy-week` is played by `BusyWeek`, which runs Maya's journey and the other customers' steps in the order of their times.

The history tables refuse every update and delete. Starting the demo over is the one way through: it uses `TRUNCATE`, which those triggers do not see, and writes "Started the demo over" in the history, which is never emptied.

The browser tests start each spec by starting the demo over as the admin (`web/e2e/demo.ts`), so they can run again and again. They sign in as the admin with the button, so they need no password.

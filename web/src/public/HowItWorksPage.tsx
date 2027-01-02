import { Link } from 'react-router-dom';
import { PublicPage } from '../shared/PublicPage';
import { ChatLauncher } from './ChatLauncher';

/** Each step: its name, what happens, what it costs, and whether you pay at this step. */
const STEPS: { name: string; text: string; cost: string; pays?: boolean }[] = [
  { name: 'Find us', text: 'See what a smart home can do.', cost: 'Free' },
  { name: 'Ask for help', text: 'Pick what you need in the chatbot, and leave your details.', cost: 'Free' },
  {
    name: 'Get a call',
    text: 'A sales specialist calls you, usually within two working days, and asks about your home and what you want.',
    cost: 'Free',
  },
  {
    name: 'Get a price',
    text: 'You check your home with our guide, or an installation specialist does it for you. Then we send one fixed price, with every smart device listed.',
    cost: 'Free with our guide, or $199 for a visit, taken off the price',
  },
  {
    name: 'Say yes',
    text: 'Pick a day, sign the agreement and pay the first half.',
    cost: 'Half the price, less the $199 if we made a visit',
    pays: true,
  },
  { name: 'Get the installation', text: 'We install every smart device and help you set up the app.', cost: 'Nothing more yet' },
  {
    name: 'Test everything',
    text: "You try everything at home, with your family around. If something doesn't work, we come back and fix it.",
    cost: 'The other half, when every answer is Yes',
    pays: true,
  },
  { name: 'Get help', text: 'Ask us anything for the first 30 days.', cost: 'Included' },
  {
    name: 'Live with it',
    text: 'Your home looks after itself. You can add a support package if you want one.',
    cost: 'Optional',
  },
];

export function HowItWorksPage() {
  return (
    <PublicPage
      eyebrow="From your first look to your last test"
      title="How it works"
      lede="Nine steps, from your first look to a home that looks after itself. You pay nothing before you sign, unless you ask us to check your home for you."
      after={<ChatLauncher />}
    >
      <section className="band">
        <div className="wrap">
          <ol className="steps">
            {STEPS.map((step, index) => (
              <li key={step.name}>
                <span className="step-number" aria-hidden="true">
                  {index + 1}
                </span>
                <div>
                  <h2>{step.name}</h2>
                  <p>{step.text}</p>
                </div>
                <span className={step.pays ? 'cost cost-pays' : 'cost'}>{step.cost}</span>
              </li>
            ))}
          </ol>
        </div>
      </section>

      <section className="band band-paper">
        <div className="wrap">
          <h2>What you ask for is what we test</h2>
          <p className="lede">
            Everything you ask for goes on a list. When we've installed it, you try each one yourself.
          </p>
          <div className="card table-wrap">
            <table>
              <thead>
                <tr>
                  <th scope="col">You ask for</th>
                  <th scope="col">We set up</th>
                  <th scope="col">You test</th>
                </tr>
              </thead>
              <tbody>
                <tr>
                  <th scope="row">"Lights go off when a room is empty"</th>
                  <td>Smart bulbs, and sensors that notice movement</td>
                  <td>Leave the room, wait ten minutes, and the lights are off</td>
                </tr>
                <tr>
                  <th scope="row">"Switch everything off at bedtime"</th>
                  <td>Smart plugs, smart bulbs and a Goodnight button</td>
                  <td>Press Goodnight. The TV and the lamps go off, and the fridge stays on</td>
                </tr>
                <tr>
                  <th scope="row">"Switch things on and off from my phone"</th>
                  <td>A hub, and the app on your phone</td>
                  <td>Switch a lamp off from the sofa, and on again</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </section>

      <section className="band">
        <div className="wrap">
          <h2>What we do, and what we don't</h2>
          <p className="lede">
            We start after the outlet. A smart plug goes into the outlet you have, and a smart bulb into the light
            you have. We do no electrical wiring.
          </p>
          <div className="two">
            <div className="card">
              <h3>We do</h3>
              <ul className="ticks">
                <li>Bring smart plugs, smart bulbs, sensors and a hub</li>
                <li>Put covers with a button over your light switches</li>
                <li>Help you set up the app on your phone</li>
                <li>Work in homes you own or rent</li>
                <li>Come back if something doesn't work</li>
              </ul>
            </div>
            <div className="card">
              <h3>We don't</h3>
              <ul className="crosses">
                <li>Do electrical wiring, or explain how to do it</li>
                <li>Install thermostats, door locks or alarms</li>
                <li>Make any devices ourselves</li>
                <li>Watch homes, or answer emergencies</li>
                <li>Promise a figure for energy savings</li>
              </ul>
            </div>
          </div>
          <p className="next-links">
            <Link className="button" to="/pricing">
              See what it costs
            </Link>
            <Link to="/check-your-home">Read the guide: Check your home yourself</Link>
          </p>
        </div>
      </section>
    </PublicPage>
  );
}

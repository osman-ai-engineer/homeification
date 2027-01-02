import { Link } from 'react-router-dom';
import { PublicPage } from '../shared/PublicPage';
import { ChatLauncher } from './ChatLauncher';

/** The quote of the customer in our journey: every smart device, how many, and what each one costs. */
const TYPICAL_HOME: { what: string; howMany: string; each: string; total: string }[] = [
  { what: 'Smart plugs, inside', howMany: '20', each: '$25', total: '$500' },
  { what: 'Smart plugs, outside (weatherproof)', howMany: '2', each: '$50', total: '$100' },
  { what: 'Smart bulbs', howMany: '40', each: '$20', total: '$800' },
  { what: 'Sensors that turn off the lights', howMany: '12 rooms', each: '$50', total: '$600' },
  { what: 'Hub', howMany: '1', each: '$200', total: '$200' },
  { what: 'Installation, app, set-up and switch covers', howMany: '1', each: '$800', total: '$800' },
];

const PAYMENTS: [string, string][] = [
  ['Your first call', 'Free'],
  ['Checking your home with our guide, and your quote', 'Free'],
  ['A home visit, if you ask for one', '$199, taken off the price'],
  ['When you sign', 'Half the price, less the $199 if we made a visit'],
  ['After you have tested everything', 'The other half'],
];

const REFUNDS: [string, string][] = [
  ['Visit cancelled at least one day before', 'We refund the $199'],
  ['Visit cancelled later than that', 'No refund'],
  ['Nothing you want is possible', 'We refund the $199'],
  ['Project cancelled at least two working days before installation', 'Full refund, less the $199 if we made a visit'],
  ['Project cancelled later than that', 'The customer support manager decides'],
  ["We can't make a smart device work", 'We take it out, and take its price off your last payment'],
  ['Unopened hardware returned within 30 days of your last payment', 'Full refund, once we receive it'],
  ['Faulty hardware we supplied, within the 12-month warranty', 'Free replacement'],
];

const PACKAGES: [string, string, string, string][] = [
  ['Help articles', 'Yes', 'Yes', 'Yes'],
  ['12-month warranty', 'Yes', 'Yes', 'Yes'],
  ['Personal help from a customer support specialist', 'No', 'Yes', 'Yes, answered first'],
  ['Help changing a routine', 'No', 'On your page or by phone', 'On your page or by phone'],
  ['Yearly review call', 'No', 'No', 'Yes'],
];

export function PricingPage() {
  return (
    <PublicPage
      eyebrow="One fixed price, with every smart device listed"
      title="Pricing"
      lede="Every home is different, so we have no fixed packages. A typical home costs $3,000. Most cost between $1,500 and $5,000, with the hardware, the installation, the app and a 12-month warranty."
      after={<ChatLauncher />}
    >
      <section className="band">
        <div className="wrap">
          <h2>A typical home: $3,000</h2>
          <p className="lede">
            This is the quote of one customer: a home with four bedrooms, and 22 things she wanted to control from her
            phone. Your quote lists your own smart devices.
          </p>
          <div className="card table-wrap">
            <table className="price-table">
              <thead>
                <tr>
                  <th scope="col">What you get</th>
                  <th scope="col">How many</th>
                  <th scope="col">Price for each</th>
                  <th scope="col">Total</th>
                </tr>
              </thead>
              <tbody>
                {TYPICAL_HOME.map((line) => (
                  <tr key={line.what}>
                    <th scope="row">{line.what}</th>
                    <td>{line.howMany}</td>
                    <td>{line.each}</td>
                    <td>{line.total}</td>
                  </tr>
                ))}
              </tbody>
              <tfoot>
                <tr>
                  <th scope="row" colSpan={3}>
                    Total
                  </th>
                  <td>$3,000</td>
                </tr>
              </tfoot>
            </table>
          </div>
          <p className="quiet">
            A quote is a fixed price, not a guess. It is valid for 30 days. After you sign, the price changes only if
            you agree in writing.
          </p>
        </div>
      </section>

      <section className="band band-paper">
        <div className="wrap">
          <h2>Two ways to get your price</h2>
          <div className="two">
            <div className="card">
              <span className="cost">Free</span>
              <h3>Check your home yourself</h3>
              <p>
                Our guide shows you how to count your outlets and lights, and take a few photos. It's safe: you don't
                open or unscrew anything.
              </p>
              <Link to="/check-your-home">Read the guide</Link>
            </div>
            <div className="card">
              <span className="cost cost-pays">$199</span>
              <h3>We check it for you</h3>
              <p>
                An installation specialist visits, and does the check for you. If you go ahead, we take the $199 off
                the price.
              </p>
              <Link to="/help/home-visit">Read about the visit</Link>
            </div>
          </div>
        </div>
      </section>

      <section className="band">
        <div className="wrap">
          <h2>What you pay, and when</h2>
          <p className="lede">
            You pay half when you sign, and half after you have tested everything. Nobody pays the second half until
            every answer on the test list is Yes.
          </p>
          <div className="card table-wrap">
            <table>
              <thead>
                <tr>
                  <th scope="col">Step</th>
                  <th scope="col">You pay</th>
                </tr>
              </thead>
              <tbody>
                {PAYMENTS.map(([step, pays]) => (
                  <tr key={step}>
                    <th scope="row">{step}</th>
                    <td>{pays}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <p className="quiet">For a typical home, that is $1,500 when you sign and $1,500 after your last test.</p>
        </div>
      </section>

      <section className="band band-paper">
        <div className="wrap">
          <h2>Cancelling and refunds</h2>
          <div className="card table-wrap">
            <table>
              <thead>
                <tr>
                  <th scope="col">What happened</th>
                  <th scope="col">What we do</th>
                </tr>
              </thead>
              <tbody>
                {REFUNDS.map(([what, weDo]) => (
                  <tr key={what}>
                    <th scope="row">{what}</th>
                    <td>{weDo}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      </section>

      <section className="band">
        <div className="wrap">
          <h2>After your project</h2>
          <div className="two">
            <div className="card">
              <h3>30 days of free help</h3>
              <p>For the first 30 days, a customer support specialist answers your questions. It's included.</p>
            </div>
            <div className="card">
              <h3>A 12-month warranty</h3>
              <p>
                It covers our installation and the hardware we supplied. If a smart device stops working, we replace it for
                free.
              </p>
            </div>
          </div>

          <h3 className="table-title">Support packages, if you want one</h3>
          <div className="card table-wrap">
            <table>
              <thead>
                <tr>
                  <th scope="col">
                    <span className="visually-hidden">What you get</span>
                  </th>
                  <th scope="col">No package</th>
                  <th scope="col">Plus, $12 a month</th>
                  <th scope="col">Care, $25 a month</th>
                </tr>
              </thead>
              <tbody>
                {PACKAGES.map(([what, none, plus, care]) => (
                  <tr key={what}>
                    <th scope="row">{what}</th>
                    <td>{none}</td>
                    <td>{plus}</td>
                    <td>{care}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <p className="quiet">Without a package, you can always reach a person about a warranty problem.</p>
        </div>
      </section>

      <section className="band band-night">
        <div className="wrap">
          <h2>We start after the outlet</h2>
          <p>
            A smart plug goes into the outlet you have. We do no electrical wiring, and we never explain how to do it.
            If an outlet isn't safe, or a plug won't fit it, a licensed electrician has to fix that first. We tell you
            which ones, and that work isn't in our price.
          </p>
          <Link className="button button-on-dark" to="/how-it-works">
            See how it works
          </Link>
        </div>
      </section>
    </PublicPage>
  );
}

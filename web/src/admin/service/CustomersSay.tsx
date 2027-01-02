import { Link } from 'react-router-dom';
import { api, type AnswersOfTheWeek, type CustomerSaid } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { day, when } from '../../shared/words';

/**
 * "What customers say": the answers to "Are you happy with your home?", this week's first. Executive
 * Leadership reads a first name, the customer's own words and how long the journey took. Customer
 * Service reads the same, and may open the record.
 */
export function CustomersSay({ portalKey, forLeadership }: { portalKey: string; forLeadership: boolean }) {
  const [answers, again] = useLoaded<AnswersOfTheWeek>(() => (forLeadership ? api.whatCustomersSay() : api.happyAnswers()), [forLeadership]);

  return (
    <section className="card" aria-labelledby="customers-say">
      <div className="card-top">
        <h2 id="customers-say">What customers say</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        On the next working day after a customer's 30 days of free help end, we ask one question: "Are you happy with
        your home?" They answer yes or no, in their own words. A "No" opens a ticket at once, and the customer support
        manager has it.
      </p>
      <Answer loaded={answers} again={again} loading="Loading the answers…">
        {(week) => (
          <>
            <dl className="facts">
              <div>
                <dt>This week</dt>
                <dd>
                  {day(week.weekStarts)} to {day(week.weekEnds)}
                </dd>
              </div>
              <div>
                <dt>Customers we asked, in all</dt>
                <dd>{week.asked}</dd>
              </div>
              <div>
                <dt>Haven't answered yet</dt>
                <dd>{week.notAnswered}</dd>
              </div>
            </dl>
            <h3 className="work-title">This week's answers</h3>
            {week.thisWeek.length === 0 ? (
              <p className="empty">No customer has answered this week.</p>
            ) : (
              <Said answers={week.thisWeek} portalKey={portalKey} label="This week's answers" />
            )}
            {week.earlier.length > 0 && (
              <>
                <h3 className="work-title">Earlier</h3>
                <Said answers={week.earlier} portalKey={portalKey} label="Earlier answers" />
              </>
            )}
          </>
        )}
      </Answer>
    </section>
  );
}

function Said({ answers, portalKey, label }: { answers: CustomerSaid[]; portalKey: string; label: string }) {
  return (
    <Paged rows={answers} label={`Pages of ${label.toLowerCase()}`}>
      {(shown) => (
        <ul className="plain-list" aria-label={label}>
          {shown.map((said, index) => (
            <li key={index} className="long-words">
              <span className={said.happy ? 'tag' : 'tag tag-late'}>{said.happy ? 'Yes' : 'No'}</span>{' '}
              <strong>
                {said.customerId !== null ? <Link to={`/portal/${portalKey}/customers/${said.customerId}`}>{said.firstName}</Link> : said.firstName}
              </strong>
              {said.words ? `: "${said.words}"` : ', without words.'}{' '}
              <span className="by">
                {when(said.answeredAt)}. From the first request to the signed list: {said.journeyDays} {said.journeyDays === 1 ? 'day' : 'days'}.
              </span>
            </li>
          ))}
        </ul>
      )}
    </Paged>
  );
}

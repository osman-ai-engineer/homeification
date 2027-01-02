import type { Requirements } from './api';
import { when } from './words';

/**
 * The confirmed requirements, read-only. Everyone who works for the customer reads the same words,
 * and the customer reads them on their own page.
 */
export function RequirementsView({ requirements: r, name, yours = false }: { requirements: Requirements; name: string; yours?: boolean }) {
  const who = yours ? 'you' : name;
  return (
    <>
      <p className="quiet">
        {yours ? 'You said yes to this' : `${name} said yes to this`} on {when(r.confirmedAt)}. {r.confirmedBy} wrote it
        down.
        {yours && ' These are our notes from the call, in the words of the person who wrote them, so they talk about you.'}
      </p>
      <dl className="readback">
        <Line question={yours ? 'What you asked for' : 'What do they want?'} answer={r.ownWords} />
        {r.whatElse && <Line question={yours ? 'What else you asked for' : 'What else?'} answer={r.whatElse} />}
        <Line
          question={yours ? 'Which of your plugs go off by themselves' : 'Which plugs go off by themselves?'}
          answer={`${r.plugsOff ?? 'None named yet'}\nNever: ${r.neverOff ?? 'none named yet'}`}
        />
        <Line question={yours ? 'Your home' : 'What kind of home is it?'} answer={`${r.kind ?? ''}${r.ownsOrRents ? ` (${r.ownsOrRents.toLowerCase()})` : ''}`} />
        <Line
          question={yours ? 'Your street address' : 'Street address'}
          answer={r.address ?? (yours ? 'Not given yet. We ask you when you sign.' : 'Not given yet. We ask again when it is time to sign.')}
        />
        <Line question={yours ? 'Your rooms inside' : 'Rooms inside'} answer={r.roomsInside.join(', ')} />
        <Line question="Outside" answer={r.outside.length > 0 ? r.outside.join(', ') : 'Nothing outside'} />
        <Line question={yours ? 'Your outlets and lights' : 'How many outlets and lights?'} answer={r.counts ?? 'Not counted yet'} />
        <Line
          question={yours ? 'Who checks your home first' : 'Who does the first check?'}
          answer={r.firstCheck === 'Customer' ? `${yours ? 'You' : name}, with our guide` : 'Our visit, for $199'}
        />
        {!yours && <Line question="How did they hear about us?" answer={r.heardFrom ?? 'Not asked'} />}
        <div>
          <dt>What {who} asked for, and how {yours ? 'you' : 'they'} try it at the end</dt>
          <dd>
            <ol>
              {r.wants.map((want) => (
                <li key={want.what}>
                  {want.what}. To try it: {want.howToTry}
                </li>
              ))}
            </ol>
          </dd>
        </div>
      </dl>
    </>
  );
}

function Line({ question, answer }: { question: string; answer: string }) {
  return (
    <div>
      <dt>{question}</dt>
      <dd>{answer}</dd>
    </div>
  );
}

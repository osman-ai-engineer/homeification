import { useState, type FormEvent } from 'react';
import { api, type PriceQuestion, type Session } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useWork } from '../../shared/useWork';
import { when } from '../../shared/words';

export const ANSWER_QUESTIONS = 'product.questions.answer';

/** A question from Sales and Marketing, with its answer once Product and Services gave one. */
export function PriceQuestionCard({ question, children }: { question: PriceQuestion; children?: React.ReactNode }) {
  return (
    <article className="email" aria-label={`Question about ${question.customer}`}>
      <h4 className="long-words">{question.question}</h4>
      <p className="email-when">
        {question.askedBy} asked on {when(question.askedAt)}, for {question.customer}
      </p>
      {question.answer ? (
        <p className="long-words">
          <strong>Answer:</strong> {question.answer}{' '}
          <span className="by">
            {question.answeredBy}
            {question.answeredAt && `, ${when(question.answeredAt)}`}
          </span>
        </p>
      ) : (
        (children ?? <p className="by-line">Product and Services hasn't answered yet.</p>)
      )}
    </article>
  );
}

/**
 * Questions from Sales: something a customer needs isn't in the price guide. A sales specialist
 * never guesses a price, so the question waits here for Product and Services.
 */
export function PriceQuestionsPage({ session }: { session: Session }) {
  const [questions, again, show] = useLoaded(() => api.priceQuestions());
  const mayAnswer = session.permissions.includes(ANSWER_QUESTIONS);
  const [done, setDone] = useState<string | null>(null);

  return (
    <section className="card" aria-labelledby="questions-from-sales">
      <div className="card-top">
        <h2 id="questions-from-sales">Questions from Sales</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        When something isn't in the price guide, the sales specialist asks here and never guesses. The quote waits for
        the answer. If the answer is a new smart device, add it to the price guide too.
      </p>
      <p role="status" className={done ? 'done-note' : undefined}>
        {done}
      </p>
      <Answer loaded={questions} again={again} loading="Loading the questions…">
        {(list) => {
          const open = list.filter((q) => q.answer === null);
          const answered = list.filter((q) => q.answer !== null);
          return list.length === 0 ? (
            <p className="empty">Sales and Marketing has no questions right now.</p>
          ) : (
            <>
              <h3 className="work-title">Waiting for an answer</h3>
              {open.length === 0 && <p className="empty">Every question is answered.</p>}
              {open.map((question) => (
                <PriceQuestionCard key={question.id} question={question}>
                  {mayAnswer ? (
                    <AnswerForm
                      question={question}
                      onTry={() => setDone(null)}
                      onAnswered={(after) => {
                        show(after);
                        setDone(`Answered. ${question.askedBy} sees it on the customer's record.`);
                      }}
                    />
                  ) : (
                    <p className="by-line">
                      Only the tangible products manager and specialists, and the chief product officer, answer.
                    </p>
                  )}
                </PriceQuestionCard>
              ))}
              {answered.length > 0 && (
                <>
                  <h3 className="work-title">Answered</h3>
                  <Paged rows={answered} label="Pages of the questions that are answered">
                    {(shown) => shown.map((question) => <PriceQuestionCard key={question.id} question={question} />)}
                  </Paged>
                </>
              )}
            </>
          );
        }}
      </Answer>
    </section>
  );
}

function AnswerForm({
  question,
  onTry,
  onAnswered,
}: {
  question: PriceQuestion;
  onTry: () => void;
  onAnswered: (after: PriceQuestion[]) => void;
}) {
  const [text, setText] = useState('');
  const { busy, error, run } = useWork();

  function submit(event: FormEvent) {
    event.preventDefault();
    onTry();
    void run(async () => onAnswered(await api.answerPriceQuestion(question.id, text)));
  }

  return (
    <form className="plain-form" onSubmit={submit} noValidate aria-label={`Answer the question about ${question.customer}`}>
      <label>
        Your answer
        <textarea rows={3} value={text} maxLength={1000} onChange={(e) => setText(e.target.value)} />
      </label>
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button button-small" disabled={busy}>
          {busy ? 'Sending…' : 'Send the answer'}
        </button>
      </div>
    </form>
  );
}

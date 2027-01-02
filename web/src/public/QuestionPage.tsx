import { useLocation } from 'react-router-dom';
import { api } from '../shared/api';
import { ConversationView } from '../shared/Conversation';
import { PublicPage } from '../shared/PublicPage';
import { Answer, useLoaded } from '../shared/useLoaded';

/**
 * The page of a question someone sent with the contact form. Our email has its link, and the secret
 * part comes after the "#", so it stays out of the address the browser sends. It shows the question
 * and our answers, and never anything about a customer or a home.
 */
export function QuestionPage() {
  const link = useLocation().hash.replace(/^#/, '');
  const [question, again, show] = useLoaded(() => api.question(link), [link]);

  return (
    <PublicPage eyebrow="Contact" title="Your question, and our answers" lede="Only someone with the link from our email can open this page.">
      <section className="band">
        <div className="wrap wrap-narrow">
          <div className="card">
            <Answer loaded={question} again={again} loading="Looking for your question…">
              {(conversation) => (
                <ConversationView
                  conversation={conversation}
                  write={(seen, text) => api.writeInQuestion(link, seen, text)}
                  solved={(seen, text) => api.questionIsSolved(link, seen, text)}
                  onChanged={show}
                />
              )}
            </Answer>
          </div>
        </div>
      </section>
    </PublicPage>
  );
}

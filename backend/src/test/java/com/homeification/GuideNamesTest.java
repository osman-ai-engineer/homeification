package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** Two people give a line of the outlet guide or the price guide the same name at the same moment. */
class GuideNamesTest extends TestBase {

    @Autowired
    private TransactionTemplate transaction;

    private Browser specialist;

    @BeforeEach
    void theJourneysGuides() throws Exception {
        startOver();
        specialist = asPerson("Tess", "Proudfoot", "tangible-products-specialist");
    }

    /** Someone else's new name is not saved yet when the specialist asks for the same one. */
    private Answer whileSomeoneElse(String renames, String path, String body) throws Exception {
        ExecutorService other = Executors.newSingleThreadExecutor();
        try {
            Future<Answer> asked = transaction.execute(open -> {
                jdbc.sql(renames).update();
                Future<Answer> answer = other.submit(() -> specialist.post(path, body));
                assertThatCode(() -> untilItWaits(answer)).doesNotThrowAnyException();
                return answer;
            });
            return asked.get();
        } finally {
            other.shutdownNow();
        }
    }

    private void untilItWaits(Future<Answer> work) throws Exception {
        while (!work.isDone() && jdbc.sql("select count(*) from pg_locks where not granted").query(Long.class).single() == 0) {
            Thread.sleep(20);
        }
    }

    @Test
    void theSecondOneIsToldThatTheOutletGuideHasThisMachine() throws Exception {
        int lamps = jdbc.sql("select id from outlet_guide where name = 'Lamps'").query(Integer.class).single();

        Answer second = whileSomeoneElse("update outlet_guide set name = 'Screen' where name = 'TV'",
                "/api/product/outlet-guide/" + lamps, "{\"name\": \"Screen\", \"behaviour\": \"Always on\"}");

        assertThat(second.status()).isEqualTo(400);
        assertThat(second.json()).containsEntry("message", "\"Screen\" is in the guide already.");
        assertThat(count("outlet_guide where name = 'Lamps'")).isEqualTo(1);
    }

    @Test
    void theSecondOneIsToldThatThePriceGuideHasThisSmartDevice() throws Exception {
        int bulb = jdbc.sql("select id from price_guide where key = 'bulb'").query(Integer.class).single();

        Answer second = whileSomeoneElse("update price_guide set name = 'Smart lights' where key = 'sensor'",
                "/api/product/price-guide/" + bulb,
                "{\"name\": \"Smart lights\", \"unit\": \"each\", \"priceCents\": 2000}");

        assertThat(second.status()).isEqualTo(400);
        assertThat(second.json()).containsEntry("message", "\"Smart lights\" is in the price guide already.");
        assertThat(count("price_guide where name = 'Smart bulbs'")).isEqualTo(1);
    }
}

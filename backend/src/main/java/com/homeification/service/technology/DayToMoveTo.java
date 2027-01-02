package com.homeification.service.technology;

/**
 * A day the demo controls can move the company to with one click, and the words for it: in the
 * history, and when the move is refused. Which day it is today, DemoStateService.next says.
 */
public enum DayToMoveTo {

    INSTALLATION_DAY("the installation day",
            "No installation is planned after today.",
            "The next installation day has changed. Please look at the clock again.",
            "the installation day is no longer planned"),

    /** The first working day after a finished home's 30 days of free help: the day we ask "Are you happy?". */
    END_OF_FREE_HELP("the end of the free help",
            "No free help ends after today.",
            "The day the free help ends next has changed. Please look at the clock again.",
            "the free help no longer ends then"),

    /** The first working day after a finished home's warranty: from then on, a repair is a new job. */
    END_OF_WARRANTY("the end of the warranty",
            "No warranty ends after today.",
            "The day the warranty ends next has changed. Please look at the clock again.",
            "the warranty no longer ends then");

    private final String words;
    private final String none;
    private final String changed;
    private final String stopped;

    DayToMoveTo(String words, String none, String changed, String stopped) {
        this.words = words;
        this.none = none;
        this.changed = changed;
        this.stopped = stopped;
    }

    /** "the installation day", as the history and the refusals in it say it. */
    public String inWords() {
        return words;
    }

    /** The refusal when there is no such day after today. */
    public String none() {
        return none;
    }

    /** The refusal when the page asked for a day that is not the next one any more. */
    public String changed() {
        return changed;
    }

    /** Why the company stopped on the way, for the history. */
    public String stopped() {
        return stopped;
    }
}

package es.vecino;

/** Tick-based, measured only while playing. A reminder never opens a question. */
final class Pacing {
    enum Prompt { NONE, REVIEW, EXAMPLE }
    private int safe, sinceAny, sinceReview, sinceExample;
    private static final int LIMIT=20*60*60*24;
    private static int plus(int n){return Math.min(LIMIT,n+1);}

    // Preserve an action just before the cooldown ends. Never start the next topic early.
    static boolean canQueue(int elapsed,int interval){
        return interval>0 && elapsed>=interval-Math.min(300,interval/4);
    }
    void captionShown(){
        safe=sinceAny=0;
    }

    Prompt tick(boolean quiet,boolean busy,boolean pending,boolean due,boolean familiar,
                int reviewInterval,int exampleInterval){
        if(quiet){
            safe=sinceAny=sinceReview=sinceExample=0;
            return Prompt.NONE;
        }
        sinceAny=plus(sinceAny);
        sinceReview=plus(sinceReview);
        sinceExample=plus(sinceExample);
        safe=busy?0:plus(safe);
        if(safe<100 || sinceAny<1200 || pending) return Prompt.NONE;
        if(reviewInterval>0 && sinceReview>=reviewInterval && due){
            sinceReview=sinceAny=0;
            return Prompt.REVIEW;
        }
        if(exampleInterval>0 && sinceExample>=exampleInterval && familiar){
            sinceExample=sinceAny=0;
            return Prompt.EXAMPLE;
        }
        return Prompt.NONE;
    }
}

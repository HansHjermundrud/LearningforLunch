package es.vecino;

/** Tick-based, measured only while playing. A reminder never opens a question. */
final class Pacing {
    enum Prompt { NONE, REVIEW, EXAMPLE, INVITATION }
    private int safe, sinceAny, sinceReview, sinceExample;
    private static final int LIMIT=20*60*60*24;
    private static int plus(int n){return Math.min(LIMIT,n+1);}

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
        if(exampleInterval>0 && sinceExample>=exampleInterval &&
                (familiar || sinceExample>=2L*exampleInterval)){
            sinceExample=sinceAny=0;
            return familiar?Prompt.EXAMPLE:Prompt.INVITATION;
        }
        return Prompt.NONE;
    }
}

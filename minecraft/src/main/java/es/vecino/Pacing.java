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
    // Compare only actions that actually happened. Never queue a backlog.
    static int relevance(String level,int tier,int mastery,int priority,boolean due,int elapsed,int interval){
        int learner=switch(level){case "challenge" -> 2; case "steady" -> 1; default -> 0;};
        // A new harvest of a word still being learnt is useful even before
        // its first grade. Preserve it in the ordinary end-of-interval window.
        // Antonio checks the full global interval again before showing it.
        if(tier>learner || !canQueue(elapsed,interval))return -1;
        if(mastery>=2 && !due && priority<0 && elapsed<2L*interval)return -1;
        int base=10+tier*3+(mastery==0?2:0);
        return base+(due?100:0)+(priority<0?0:60-Math.min(priority,40));
    }

    // Keep playing after the last milestone. Cycle through the bank and
    // interleave repairs, without letting a single held tool monopolize it.
    private final java.util.Set<String> offered=new java.util.HashSet<>();
    private int rounds;
    private String lastReview="";
    private boolean reviewedLast;
    String review(java.util.List<String> due,java.util.function.Predicate<String> eligible){
        int start=due.indexOf(lastReview)+1;
        for(int i=0;i<due.size();i++){
            String id=due.get((start+i)%due.size());
            if(eligible.test(id))return id;
        }
        return "";
    }
    void reviewed(String id){lastReview=id;}

    static boolean reveals(String text,String answer){
        if(answer==null || answer.isBlank())return false;
        String term=answer.toLowerCase(java.util.Locale.ROOT).replaceFirst("^(el|la|los|las|un|una|unos|unas) +","");
        return java.util.regex.Pattern.compile("(?<!\\p{L})"+java.util.regex.Pattern.quote(term)+"(?:es|s)?(?!\\p{L})")
                .matcher(text.toLowerCase(java.util.Locale.ROOT)).find();
    }
    String topic(java.util.Collection<String> bank, java.util.List<String> priorities,
                 String held, java.util.function.Predicate<String> eligible){
        if(bank.isEmpty())return "";
        for(int pass=0;pass<2;pass++){
            String chosen="";
            if(rounds%3==0 && bank.contains(held) && !offered.contains(held) && eligible.test(held))
                chosen=held;
            if(chosen.isEmpty() && rounds%2==0){
                for(String id:priorities)
                    if(bank.contains(id) && !offered.contains(id) && eligible.test(id)){chosen=id;break;}
            }
            if(chosen.isEmpty()){
                for(String id:bank)
                    if(!offered.contains(id) && eligible.test(id)){chosen=id;break;}
            }
            if(!chosen.isEmpty()){
                offered.add(chosen);
                rounds++;
                return chosen;
            }
            offered.clear();
        }
        return "";
    }

    void captionShown(){
        safe=sinceAny=0;
    }

    Prompt tick(boolean quiet,boolean busy,boolean due,boolean familiar,
                int reviewInterval,int exampleInterval){
        if(quiet){
            safe=sinceAny=sinceReview=sinceExample=0;
            return Prompt.NONE;
        }
        sinceAny=plus(sinceAny);
        sinceReview=plus(sinceReview);
        sinceExample=plus(sinceExample);
        safe=busy?0:plus(safe);
        if(safe<100 || sinceAny<1200) return Prompt.NONE;
        boolean exampleReady=exampleInterval>0 && sinceExample>=(familiar?exampleInterval:Math.max(2400L,2L*exampleInterval));
        if(reviewInterval>0 && sinceReview>=reviewInterval && due && !(reviewedLast && exampleReady)){
            reviewedLast=true;
            sinceReview=sinceAny=0;
            return Prompt.REVIEW;
        }
        if(exampleReady){
            reviewedLast=false;
            sinceExample=sinceAny=0;
            return Prompt.EXAMPLE;
        }
        return Prompt.NONE;
    }
}

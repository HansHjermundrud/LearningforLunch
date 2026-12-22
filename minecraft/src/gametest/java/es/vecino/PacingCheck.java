package es.vecino;

/** No game classes required. Run with Java assertions enabled. */
public final class PacingCheck {
    public static void main(String[] args){
        var history = new ActivityHistory();
        int[] totals = new int[ActivityHistory.Action.values().length];
        totals[0] = 50;
        assert history.sample(1, totals.clone(), false, false).isEmpty();
        assert history.recent(1).isEmpty();
        for (int i=1; i<=10; i++) {
            totals[0]++;
            assert history.sample(i*10, totals.clone(), false, false).equals("log");
        }
        assert history.recent(100).equals(java.util.List.of("log:10"));
        totals[0] = 0;
        assert history.sample(110, totals.clone(), true, true).isEmpty();
        assert history.recent(110).equals(java.util.List.of("log:10","rain:1","night:1"));
        for (int i=0; i<20; i++) history.sample(120+i, totals.clone(), i%2==0, false);
        assert history.recent(150).size() == 8;
        assert history.recent(3000).isEmpty();
        history.reset();
        totals[1]++;
        assert history.sample(1, totals, false, false).isEmpty();
        assert history.recent(1).isEmpty();

        var clock=new Pacing();
        assert !Pacing.canQueue(99999,0);
        assert !Pacing.canQueue(1499,1800);
        assert Pacing.canQueue(1500,1800);
        assert !Pacing.canQueue(449,600);
        assert Pacing.canQueue(450,600);
        var spaced=new Pacing();
        for(int i=0;i<1199;i++)spaced.tick(false,false,false,true,true,1200,1200);
        spaced.captionShown();
        for(int i=0;i<1199;i++)
            assert spaced.tick(false,false,false,true,true,1200,1200)==Pacing.Prompt.NONE;
        assert spaced.tick(false,false,false,true,true,1200,1200)==Pacing.Prompt.REVIEW;
        int reminders=0,reviews=0;
        for(int i=0;i<72000;i++){
            boolean mining=i%400<280;
            var p=clock.tick(false,mining,false,true,true,12000,6000);
            if(p!=Pacing.Prompt.NONE){
                assert !mining && i%400>=379;
                reminders++;
                if(p==Pacing.Prompt.REVIEW)reviews++;
            }
        }
        assert reminders>0 && reminders<=18 && reviews>=4;
        for(int i=0;i<72000;i++)
            assert clock.tick(false,false,true,true,true,1200,1200)==Pacing.Prompt.NONE;
        for(int i=0;i<72000;i++)
            assert clock.tick(true,false,false,true,true,1200,1200)==Pacing.Prompt.NONE;
        for(int i=0;i<72000;i++)
            assert clock.tick(false,false,false,true,true,0,0)==Pacing.Prompt.NONE;
        System.out.println("One simulated mining hour: "+reminders+" reminders including "+reviews+" reviews");
    }
}

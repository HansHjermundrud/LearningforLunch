package es.vecino;

/** No game classes required. Run with Java assertions enabled. */
public final class PacingCheck {
    private static void reactions(){
        for(String id:new String[]{"log","stone","torch","bread","chest","mine_copper",
                "mine_pumpkin","place_melon_seeds","eat_cake","place_planks","place_stairs"})
            assert Personality.action(id,0,true,"playful","gentle")==null;
        for(String id:new String[]{"use_cookie","mine_redstone","use_spyglass","sleep","mine_diamond"}){
            assert Personality.action(id,0,false,"playful","steady")==null;
            assert Personality.action(id,0,true,"calm","steady")==null;
            var bit=Personality.action(id,0,true,"playful","steady");
            assert !bit.es().isBlank() && !bit.en().isBlank();
            assert !bit.es().equals(bit.en());
        }
        assert Personality.action("bread",1,true,"playful","gentle").pose().equals("pout");
        assert Personality.action("bread",2,true,"playful","gentle")==null;
        var first=Personality.respawn(0,"friendly","steady");
        assert first.pose().equals("tease") && first.es().contains("Taxi") && first.en().contains("Free taxi");
        assert Personality.frame("tease",1,true,"playful").equals("laugh");
        assert Personality.frame("tease",2,true,"playful").equals("laugh");
        assert Personality.frame("tease",5,true,"playful").equals("listen");
        assert Personality.frame("tease",1,false,"playful").equals("ready");
        assert Personality.frame("sad",1,true,"friendly").equals("sorry");
        assert Personality.frame("angry",1,true,"friendly").equals("annoyed");
        assert Personality.tone("tease").equals("laugh");
        var jokes=new java.util.HashSet<String>();
        for(int i=1;i<=15;i++){
            var line=Personality.respawn(i,"playful","gentle");
            assert jokes.add(line.es()) && !line.en().isBlank();
            assert Personality.respawn(i,"playful","gentle").equals(line);
            assert Personality.praise(i,true,"playful","gentle",true).pose().equals("hint");
        }
        assert Personality.praise(10,false,"playful","steady",true).pose().equals("cheer");
        var tones=new java.util.HashSet<String>();
        for(String mood:new String[]{"laugh","sad","angry","panic","proud","sleep","side_eye","relief","wink","facepalm"}){
            assert tones.add(Personality.tone(mood)) && !tones.contains("neutral");
        }
        assert Personality.tone("explain").equals("neutral");
        assert Personality.frame("unknown",0,true,"playful").equals("ready");
        for(String mood:new String[]{"hint","explain","typing","waiting"}){
            for(double t=0;t<8;t+=.1){
                String frame=Personality.frame(mood,t,true,"playful");
                assert java.util.Set.of("think","listen","hint","explain","talk","ready").contains(frame);
                assert Personality.lift(mood,t,"calm")==0;
            }
        }
        System.out.println("Bilingual reactions, gestures, safety and opt-outs passed");
    }

    private static void repeatHarvest(){
        var history=new ActivityHistory();
        int[] stats=new int[ActivityHistory.Action.values().length];
        int log=ActivityHistory.Action.LOG.ordinal();
        stats[log]=12;
        assert history.sample(1,stats.clone(),false,false).isEmpty();
        stats[log]++;
        assert history.sample(10,stats.clone(),false,false).equals("log");
        assert Pacing.relevance("gentle",0,0,-1,false,100000,3600)>=0;
        // A burst gets one lesson. Time passing without a new harvest
        // must never manufacture another log event.
        stats[log]+=3;
        assert history.sample(20,stats.clone(),false,false).equals("log");
        assert Pacing.relevance("gentle",0,0,-1,false,10,3600)<0;
        assert history.sample(3300,stats.clone(),false,false).isEmpty();
        stats[log]++;
        assert history.sample(3310,stats.clone(),false,false).equals("log");
        assert Pacing.relevance("gentle",0,0,-1,false,3300,3600)>=0;
        assert history.sample(3610,stats.clone(),false,false).isEmpty();
        stats[log]++;
        assert history.sample(3620,stats.clone(),false,false).equals("log");
        for(int interval:new int[]{600,1200,1800,3600,6000,12000}){
            assert Pacing.relevance("gentle",0,0,-1,false,interval,interval)>=0;
            assert Pacing.relevance("steady",0,1,-1,false,interval,interval)>=0;
            assert Pacing.relevance("steady",0,2,-1,false,interval,interval)<0;
            assert Pacing.relevance("steady",0,2,-1,true,interval,interval)>=0;
            assert Pacing.relevance("steady",0,2,0,false,interval,interval)>=0;
            assert Pacing.relevance("steady",0,2,-1,false,2*interval,interval)>=0;
        }
    }

    public static void main(String[] args){
        reactions();
        repeatHarvest();
        var rotation=new Pacing();
        var dueWords=java.util.List.of("torch","bread","wood");
        for(int i=0;i<10;i++){
            String next=rotation.review(dueWords,id->!id.equals("bread"));
            assert next.equals(i%2==0?"torch":"wood");
            rotation.reviewed(next);
        }
        assert rotation.review(dueWords,id->false).isEmpty();
        assert rotation.review(java.util.List.of(),id->true).isEmpty();
        assert rotation.topic(dueWords,dueWords,"torch",id->id.equals("wood")).equals("wood");
        assert rotation.topic(dueWords,dueWords,"torch",id->false).isEmpty();
        assert Pacing.reveals("¡Pan!","el pan");
        assert Pacing.reveals("Mis antorchas.","una antorcha");
        assert Pacing.reveals("Un bloque de madera.","madera");
        assert !Pacing.reveals("Mi pantalla.","pan");
        assert !Pacing.reveals("La espalda.","pala");
        int rotatingReviews=0, rotatingExamples=0;
        for(int i=0;i<12000;i++){
            switch(rotation.tick(false,false,true,true,1200,1200)){
                case REVIEW -> rotatingReviews++;
                case EXAMPLE -> rotatingExamples++;
                default -> {}
            }
        }
        assert rotatingExamples==5 && rotatingReviews==5;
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

        assert Pacing.relevance("gentle",1,0,-1,false,5000,1200)<0;
        assert Pacing.relevance("steady",1,0,-1,false,5000,1200)>0;
        assert Pacing.relevance("steady",2,0,-1,false,5000,1200)<0;
        int fresh=Pacing.relevance("challenge",2,0,-1,false,5000,1200);
        int repair=Pacing.relevance("challenge",0,1,1,false,5000,1200);
        int due=Pacing.relevance("challenge",0,2,0,true,5000,1200);
        assert fresh>0 && repair>fresh && due>repair;
        assert Pacing.relevance("challenge",0,2,-1,false,2399,1200)<0;
        assert Pacing.relevance("steady",0,1,-1,false,1500,1200)>=0;
        var longGame=new Pacing();
        var bank=java.util.List.of("torch","bread","wood","apple","stone");
        for(int cycle=0;cycle<500;cycle++){
            var seen=new java.util.HashSet<String>();
            for(int i=0;i<4;i++){
                String target=longGame.topic(bank,java.util.List.of("torch","apple"),"bread",id->!id.equals("wood"));
                assert !target.equals("wood") && bank.contains(target) && seen.add(target);
            }
        }
        int afterDragon=0;
        for(int i=0;i<72000;i++)
            if(longGame.tick(false,false,false,false,0,1800)==Pacing.Prompt.EXAMPLE)afterDragon++;
        assert afterDragon==20;
        var clock=new Pacing();
        assert !Pacing.canQueue(99999,0);
        assert !Pacing.canQueue(1499,1800);
        assert Pacing.canQueue(1500,1800);
        assert !Pacing.canQueue(449,600);
        assert Pacing.canQueue(450,600);
        var spaced=new Pacing();
        for(int i=0;i<1199;i++)spaced.tick(false,false,true,true,1200,1200);
        spaced.captionShown();
        for(int i=0;i<1199;i++)
            assert spaced.tick(false,false,true,true,1200,1200)==Pacing.Prompt.NONE;
        assert spaced.tick(false,false,true,true,1200,1200)==Pacing.Prompt.REVIEW;
        int reminders=0,reviews=0;
        for(int i=0;i<72000;i++){
            boolean mining=i%400<280;
            var p=clock.tick(false,mining,true,true,12000,6000);
            if(p!=Pacing.Prompt.NONE){
                assert !mining && i%400>=379;
                reminders++;
                if(p==Pacing.Prompt.REVIEW)reviews++;
            }
        }
        assert reminders>0 && reminders<=18 && reviews>=4;
        for(int i=0;i<72000;i++)
            assert clock.tick(false,true,true,true,1200,1200)==Pacing.Prompt.NONE;
        for(int i=0;i<72000;i++)
            assert clock.tick(true,false,true,true,1200,1200)==Pacing.Prompt.NONE;
        for(int i=0;i<72000;i++)
            assert clock.tick(false,false,true,true,0,0)==Pacing.Prompt.NONE;
        System.out.println("One simulated mining hour: "+reminders+" reminders including "+reviews+" reviews");
    }
}

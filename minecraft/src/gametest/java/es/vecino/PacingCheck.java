package es.vecino;

/** No game classes required. Run with Java assertions enabled. */
public final class PacingCheck {
    public static void main(String[] args){
        var clock=new Pacing();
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

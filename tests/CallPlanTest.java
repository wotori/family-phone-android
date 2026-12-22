package io.wotori.family;

import static io.wotori.family.CallPlan.*;
import static io.wotori.family.CallPlan.Mode.*;
import static io.wotori.family.CallPlan.Provider.*;

public final class CallPlanTest {
    public static void main(String[] args) {
        for(String phone:new String[]{"+12025550111","+12025550112"}){
            for(Provider provider:Provider.values()){
                for(Mode mode:Mode.values()){
                    for(int bits=0;bits<8;bits++){
                        boolean voice=(bits&1)!=0, video=(bits&2)!=0, kiosk=(bits&4)!=0;
                        CallPlan plan=new CallPlan(mode,phone,provider,voice,video,kiosk);
                        assert plan.live==(!kiosk && (mode==AUDIO?voice:video));
                        assert plan.provider==(mode==VIDEO?TELEGRAM:provider);
                        assert phone.equals(plan.number);
                        if(plan.live && plan.provider==TELEGRAM){
                            String format=mode==VIDEO?"video":"audio";
                            assert plan.telegramUri().equals("tg://call?phone="+phone.substring(1)+"&format="+format);
                        }else{
                            try{plan.telegramUri();throw new AssertionError("unexpected handoff");}
                            catch(IllegalStateException expected){}
                        }
                    }
                }
            }
        }
        for(String bad:new String[]{null,"","+0123456789","112","+12025550111&name=test","+1234567890123456"}){
            assert !new CallPlan(AUDIO,bad,SIM,true,true,false).live;
            assert !new CallPlan(VIDEO,bad,SIM,true,true,false).live;
        }
        System.out.println("Call routing OK");
    }
}

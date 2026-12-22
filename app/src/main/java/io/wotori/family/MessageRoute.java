package io.wotori.family;

import java.io.File;

/** Routing is explicit. Neither saved credentials nor connection failures change the mode. */
enum MessageRoute {
    DIRECT, BOT, RELAY, LOCAL;

    static MessageRoute read(String value){
        if(value==null)return DIRECT;
        try{return valueOf(value);}catch(IllegalArgumentException ignored){return LOCAL;}
    }

    File folder(File root,String profile,int parent){
        if(parent!=0 && parent!=1)throw new IllegalArgumentException();
        if(this==LOCAL)return new File(root,"notes-"+parent); // 0.4 archive is local only
        if(!profile.matches("[a-zA-Z0-9-]+"))throw new IllegalArgumentException();
        return new File(root,"notes-"+name()+"-"+profile+"-"+parent);
    }

    static final class Family {
        final long mom,dad,group;
        Family(long mom,long dad,long group){
            long limit=1L<<52;
            if(mom<=0 || dad<=0 || mom==dad || group>0 ||
                    mom>=limit || dad>=limit || group<=-limit)throw new IllegalArgumentException();
            this.mom=mom;
            this.dad=dad;
            this.group=group;
        }
        boolean shared(){return group!=0;}
        long destination(int parent){
            if(parent!=0 && parent!=1)throw new IllegalArgumentException();
            return shared()?group:parent==0?mom:dad;
        }
        int author(long chat,String type,long sender){
            int parent=sender==mom?0:sender==dad?1:-1;
            if(parent<0)return -1;
            if(shared())return chat==group && ("group".equals(type)||"supergroup".equals(type))?parent:-1;
            return chat==sender && "private".equals(type)?parent:-1;
        }
    }
}

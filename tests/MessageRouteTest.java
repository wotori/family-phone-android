package io.wotori.family;

import java.io.File;
import static io.wotori.family.MessageRoute.*;

public final class MessageRouteTest {
    public static void main(String[] args){
        assert read("unknown")==LOCAL;
        File root=new File("files");
        for(MessageRoute a:values()){
            assert read(a.name())==a;
            assert !a.folder(root,"x",0).equals(a.folder(root,"x",1));
            for(MessageRoute b:values()){
                if(a!=b)assert !a.folder(root,"x",1).equals(b.folder(root,"x",1));
            }
        }
        assert !BOT.folder(root,"p1",0).equals(BOT.folder(root,"p2",0));
        Family privateChats=new Family(101,102,0);
        Family group=new Family(101,102,-901);
        assert privateChats.destination(0)==101 && privateChats.destination(1)==102;
        for(int i=0;i<2;i++){
            assert group.destination(i)==-901;
            assert group.author(-901,"supergroup",101+i)==i;
            assert group.author(-901,"group",101+i)==i;
            assert group.author(-902,"group",101+i)==-1;
            assert group.author(101+i,"private",101+i)==-1;
            assert privateChats.author(-901,"group",101+i)==-1;
            assert privateChats.author(101+i,"private",101+i)==i;
        }
        assert group.author(-901,"group",103)==-1;
        assert privateChats.author(101,"private",102)==-1;
        for(long[] ids:new long[][]{{1,1,0},{1,0,0},{-4,3,0},{3,4,5}}){
            try{new Family(ids[0],ids[1],ids[2]);throw new AssertionError();}
            catch(IllegalArgumentException expected){}
        }
        System.out.println("Private chats, family group and message isolation OK");
    }
}

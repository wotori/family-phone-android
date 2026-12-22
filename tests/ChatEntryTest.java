package io.wotori.family;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

public class ChatEntryTest {
    static File sample(File dir,String name,long time)throws IOException{
        File f=new File(dir,name);
        if(!f.createNewFile() || !f.setLastModified(time))throw new IOException();
        return f;
    }
    public static void main(String[] args)throws IOException{
        File root=Files.createTempDirectory("family-history").toFile();
        File mom=new File(root,"mom"), dad=new File(root,"dad"), chat=new File(root,"chat");
        try{
            assert ChatEntry.read(mom,dad).isEmpty();
            for(File dir:List.of(mom,dad,chat))assert dir.mkdir();
            sample(mom,"in-0-11.ogg",10000);
            sample(mom,"incoming.part",50000);
            sample(dad,"local-xyz.m4a",20000);
            File newest=sample(dad,"in-42.mp4",30000);
            List<ChatEntry> list=ChatEntry.read(mom,dad);
            assert list.size()==3;
            assert list.get(0).file.equals(newest) && list.get(0).incoming && list.get(0).video;
            assert list.get(0).matches(1) && !list.get(0).matches(0);
            assert !list.get(1).incoming && list.get(1).matches(1);
            assert list.get(2).matches(0) && !list.get(2).video;
            sample(chat,"in-1-101.mp4",20000);
            sample(chat,"in-0-100.ogg",10000);
            sample(chat,"local-xyz.mp4",30000);
            sample(chat,"in-unknown.mp4",40000);
            list=ChatEntry.read(chat,chat);
            assert list.size()==3;
            assert list.get(0).matches(ChatEntry.ALL) && !list.get(0).matches(0) && !list.get(0).matches(1);
            assert list.get(1).incoming && list.get(1).matches(1);
            assert list.get(2).incoming && list.get(2).matches(0);
            System.out.println("Chat history OK");
        }finally{
            for(File dir:List.of(mom,dad,chat)){
                File[] files=dir.listFiles();
                if(files!=null)for(File f:files)Files.delete(f.toPath());
                Files.deleteIfExists(dir.toPath());
            }
            Files.delete(root.toPath());
        }
    }
}

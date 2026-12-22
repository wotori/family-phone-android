package io.wotori.family;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** A view of the active profile. Never move files between conversations. */
final class ChatEntry {
    static final int ALL=-1;
    final File file;
    final long time;
    final int parent;
    final boolean incoming,video,group;

    private ChatEntry(File file,int parent,boolean incoming,boolean group){
        this.file=file;
        this.time=file.lastModified();
        this.parent=parent;
        this.incoming=incoming;
        this.video=file.getName().endsWith(".mp4");
        this.group=group;
    }

    static List<ChatEntry> read(File mom,File dad){
        List<ChatEntry> entries=new ArrayList<>();
        boolean shared=mom.equals(dad);
        collect(entries,mom,0,shared);
        if(!shared)collect(entries,dad,1,false);
        entries.sort(Comparator.comparingLong((ChatEntry e)->e.time).reversed()
                .thenComparing(e->e.file.getName()));
        return entries;
    }

    private static void collect(List<ChatEntry> entries,File dir,int owner,boolean shared){
        File[] files=dir.listFiles();
        if(files==null)return;
        for(File file:files){
            String name=file.getName();
            if(!(name.endsWith(".mp4") || name.endsWith(".m4a") || name.endsWith(".ogg")) || !file.isFile())continue;
            boolean incoming=name.startsWith("in-");
            int parent=owner;
            if(shared && incoming){
                if(name.startsWith("in-1-"))parent=1;
                else if(!name.startsWith("in-0-"))continue;
            }
            entries.add(new ChatEntry(file,parent,incoming,shared));
        }
    }

    boolean matches(int filter){
        return filter==ALL || (incoming || !group) && parent==filter;
    }
}

package io.wotori.family;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;

/** No contact or relay identifiers here. Only finalized captures appear in the album. */
final class CameraRoll {
    private final File folder;

    CameraRoll(Context context) {
        folder=new File(context.getFilesDir(),"camera");
        folder.mkdirs();
        File[] incomplete=folder.listFiles((dir,name)->name.endsWith(".part"));
        if(incomplete!=null)for(File file:incomplete)file.delete();
    }

    File draft() throws IOException {
        return File.createTempFile("capture-", ".part", folder);
    }

    boolean save(File file,boolean movie) {
        if(file==null || file.length()==0)return false;
        String name=file.getName().replace(".part",movie?".mp4":".jpg");
        return file.renameTo(new File(folder,name));
    }

    File[] list(){
        File[] files=folder.listFiles((dir,name)->name.endsWith(".jpg") || name.endsWith(".mp4"));
        if(files==null)return new File[0];
        Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());
        return files;
    }
}

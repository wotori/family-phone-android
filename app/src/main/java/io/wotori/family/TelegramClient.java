package io.wotori.family;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

final class TelegramClient {
    static Intent find(Context context,Uri uri){
        for(String pkg:new String[]{"org.telegram.messenger","org.telegram.messenger.web"}){
            Intent intent=new Intent(Intent.ACTION_VIEW,uri).setPackage(pkg);
            if(intent.resolveActivity(context.getPackageManager())!=null)return intent;
        }
        return null;
    }
}

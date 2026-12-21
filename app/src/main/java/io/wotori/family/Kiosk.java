package io.wotori.family;

import android.app.ActivityManager;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;

final class Kiosk {
    private final MainActivity a;
    private final DevicePolicyManager policy;
    private final ComponentName admin, home;
    private final android.content.SharedPreferences prefs;

    Kiosk(MainActivity a) {
        this.a=a;
        policy=a.getSystemService(DevicePolicyManager.class);
        admin=new ComponentName(a,FamilyAdmin.class);
        home=new ComponentName(a,a.getPackageName()+".FamilyHome");
        prefs=a.getSharedPreferences("parent",0);
    }

    boolean owner() {return policy!=null && policy.isDeviceOwnerApp(a.getPackageName());}
    boolean enabled() {return owner() && prefs.getBoolean("kiosk",false);}
    boolean locked() {
        return a.getSystemService(ActivityManager.class).getLockTaskModeState()==ActivityManager.LOCK_TASK_MODE_LOCKED;
    }

    void enter(){
        if(!owner() || !prefs.contains("pin"))return;
        try{
            String pkg=a.getPackageName();
            policy.setLockTaskPackages(admin,new String[]{pkg});
            policy.setLockTaskFeatures(admin,DevicePolicyManager.LOCK_TASK_FEATURE_NONE);
            IntentFilter f=new IntentFilter(Intent.ACTION_MAIN);
            f.addCategory(Intent.CATEGORY_HOME);
            f.addCategory(Intent.CATEGORY_DEFAULT);
            a.getPackageManager().setComponentEnabledSetting(home,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,PackageManager.DONT_KILL_APP);
            policy.addPersistentPreferredActivity(admin,f,home);
            prefs.edit().putBoolean("kiosk",true).apply();
            restore();
        }catch(RuntimeException e){
            exit();
            a.toast(a.getString(R.string.kiosk_failed));
        }
    }

    void restore() {
        if(!enabled() || locked() || !policy.isLockTaskPermitted(a.getPackageName()))return;
        if(a.getSystemService(android.app.KeyguardManager.class).isKeyguardLocked())return;
        try{a.startLockTask();}catch(RuntimeException e){a.toast(a.getString(R.string.check_kiosk));}
    }

    void exit() {
        if(!owner())return;
        prefs.edit().putBoolean("kiosk",false).apply();
        if(locked()) {
            try { a.stopLockTask(); } catch(IllegalStateException ignored){}
        }
        policy.setLockTaskPackages(admin,new String[0]);
        policy.clearPackagePersistentPreferredActivities(admin,a.getPackageName());
        a.getPackageManager().setComponentEnabledSetting(home,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,PackageManager.DONT_KILL_APP);
    }
}

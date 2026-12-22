package io.wotori.family;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

final class Vpn {
    static Network active(Context context){
        ConnectivityManager cm=context.getSystemService(ConnectivityManager.class);
        Network network=cm.getActiveNetwork();
        NetworkCapabilities caps=cm.getNetworkCapabilities(network);
        return caps!=null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)?network:null;
    }
}

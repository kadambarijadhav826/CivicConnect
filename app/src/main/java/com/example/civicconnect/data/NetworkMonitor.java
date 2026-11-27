package com.example.civicconnect.data;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

public final class NetworkMonitor {
    private NetworkMonitor() { }
    public static boolean hasInternet(Context context) {
        ConnectivityManager manager=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if(manager==null)return false;
        Network active=manager.getActiveNetwork();
        if(active==null)return false;
        NetworkCapabilities caps=manager.getNetworkCapabilities(active);
        return caps!=null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }
}

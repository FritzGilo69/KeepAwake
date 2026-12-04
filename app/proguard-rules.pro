# Keep Android component entry points referenced from the manifest.
-keep class com.ng.keepawake.** extends android.app.Service { *; }
-keep class com.ng.keepawake.** extends android.service.quicksettings.TileService { *; }
-keep class com.ng.keepawake.** extends android.content.BroadcastReceiver { *; }

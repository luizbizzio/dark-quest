package com.luizbizzio.darkquest;

import android.annotation.SuppressLint;
import android.os.IBinder;
import java.lang.reflect.Method;

/** Shell-only fallback. Invoked with app_process after user-authorized ADB. */
@SuppressLint({"PrivateApi", "SoonBlockedPrivateApi", "BlockedPrivateApi"})
public final class DisplayPowerHelper {
    private static Class<?> surface;
    private static Method power;
    private static IBinder token;

    private static void init() throws Exception {
        surface = Class.forName("android.view.SurfaceControl");
        power = surface.getDeclaredMethod("setDisplayPowerMode", IBinder.class, int.class);
        power.setAccessible(true);
        // Prefer the internal display, never change external displays.
        try {
            token = (IBinder) surface.getDeclaredMethod("getInternalDisplayToken").invoke(null);
        } catch (ReflectiveOperationException ignored) {
            Class<?> source = surface;
            try {
                source.getDeclaredMethod("getPhysicalDisplayIds");
            } catch (NoSuchMethodException absent) {
                String classpath = System.getenv("SYSTEMSERVERCLASSPATH");
                if (classpath == null || classpath.isEmpty()) throw absent;
                Class<?> factory = Class.forName("com.android.internal.os.ClassLoaderFactory");
                Method create = factory.getDeclaredMethod("createClassLoader", String.class, String.class, String.class,
                    ClassLoader.class, int.class, boolean.class, String.class);
                ClassLoader loader = (ClassLoader) create.invoke(null, classpath, null, null,
                    ClassLoader.getSystemClassLoader(), 0, true, null);
                source = loader.loadClass("com.android.server.display.DisplayControl");
                Method load = Runtime.class.getDeclaredMethod("loadLibrary0", Class.class, String.class);
                load.setAccessible(true);
                load.invoke(Runtime.getRuntime(), source, "android_servers");
            }
            long[] ids = (long[]) source.getDeclaredMethod("getPhysicalDisplayIds").invoke(null);
            if (ids == null || ids.length != 1) throw new IllegalStateException("Cannot uniquely identify the internal panel");
            token = (IBinder) source.getDeclaredMethod("getPhysicalDisplayToken", long.class).invoke(null, ids[0]);
        }
        if (token == null) throw new IllegalStateException("No internal display token");
    }

    private static void set(int mode) throws Exception {
        power.invoke(null, token, mode);
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Expected one fixed operation");
        String action = args[0];
        init();
        if ("probe".equals(action)) {
            set(2);
            System.out.println("PROBE_OK");
        } else if ("on".equals(action)) {
            set(2);
            System.out.println("RESTORE_REQUEST_OK");
        } else if ("off".equals(action)) {
            set(0);
            System.out.println("OFF_REQUEST_OK");
        } else throw new IllegalArgumentException("Unknown operation");
    }
}

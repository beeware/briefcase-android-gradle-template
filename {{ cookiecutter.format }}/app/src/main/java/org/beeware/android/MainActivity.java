package org.beeware.android;

import android.os.Bundle;
import android.system.ErrnoException;
import android.system.Os;
import android.util.Log;

import com.chaquo.python.Kwarg;
import com.chaquo.python.PyException;
import com.chaquo.python.PyObject;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.libsdl.app.SDLActivity;

import java.io.File;
import java.util.Iterator;
import java.util.List;

import {{ cookiecutter.package_name }}.{{ cookiecutter.module_name }}.R;

/**
 * The main activity of a pygame app.
 *
 * pygame uses SDL, and on Android, SDL must be run by its own activity
 * (SDLActivity): SDL's Java classes provide the window surface, input,
 * audio and game controller support, and SDL's native library talks to them
 * through JNI. SDLActivity loads SDL's native library, and runs the app by
 * calling SDL_main() (in libmain.so, built from src/main/cpp) on a dedicated
 * "SDL thread"; SDL_main() calls runPythonApp() to run the app's main module.
 *
 * SDL's native library is part of the pygame wheel, so it has to be loaded
 * from where Chaquopy installed pygame, rather than from the APK's native
 * library directory. Python is started (and pygame is imported) before
 * SDLActivity loads its libraries, so that the library can be located.
 */
public class MainActivity extends SDLActivity {

    // To profile app launch, use `adb -s MainActivity`; look for "onCreate() start" and "onResume() completed".
    private static final String TAG = "MainActivity";

    /**
     * We store the MainActivity instance on the *class* so that we can easily
     * access it from Python.
     */
    public static MainActivity singletonThis;

    // The directory containing pygame's native libraries (SDL etc), as
    // installed by Chaquopy.
    private static String sdlLibraryDir;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Log.d(TAG, "onCreate() start");
        // Change away from the splash screen theme to the pygame app theme.
        setTheme(R.style.AppTheme);
        singletonThis = this;

        String environStr = getIntent().getStringExtra("org.beeware.ENVIRON");
        if (environStr != null) {
            try {
                JSONObject environJson = new JSONObject(environStr);
                for (Iterator<String> it = environJson.keys(); it.hasNext(); ) {
                    String key = it.next();
                    String value = environJson.getString(key);
                    Os.setenv(key, value, true);
                }
            } catch (JSONException e) {
                throw new RuntimeException(e);
            } catch (ErrnoException e) {
                throw new RuntimeException(e);
            }
        }

        startPython();

        // SDLActivity.onCreate() loads the native libraries (getLibraries()),
        // creates the SDL surface, and starts the SDL thread once the surface
        // is ready.
        super.onCreate(savedInstanceState);
        Log.d(TAG, "onCreate() complete");
    }

    private void startPython() {
        Python py;
        if (Python.isStarted()) {
            Log.d(TAG, "Python already started");
            py = Python.getInstance();
        } else {
            Log.d(TAG, "Starting Python");
            AndroidPlatform platform = new AndroidPlatform(this);
            platform.redirectStdioToLogcat();
            Python.start(platform);
            py = Python.getInstance();

            String argvStr = getIntent().getStringExtra("org.beeware.ARGV");
            if (argvStr != null) {
                try {
                    JSONArray argvJson = new JSONArray(argvStr);
                    List<PyObject> sysArgv = py.getModule("sys").get("argv").asList();
                    for (int i = 0; i < argvJson.length(); i++) {
                        sysArgv.add(PyObject.fromJava(argvJson.getString(i)));
                    }
                } catch (JSONException e) {
                    throw new RuntimeException(e);
                }
            }
        }

        // Importing pygame makes Chaquopy extract pygame's native modules,
        // and the libraries they depend on (pygame_ce.libs); find SDL there.
        // The import loads SDL with dlopen(), which doesn't call JNI_OnLoad;
        // loadLibraries() loads it again with System.load(), which does.
        if (sdlLibraryDir == null) {
            Log.d(TAG, "Importing pygame");
            PyObject pygameBase = py.getModule("pygame.base");
            File pygameDir = new File(pygameBase.get("__file__").toString()).getParentFile();
            sdlLibraryDir = new File(pygameDir.getParentFile(), "pygame_ce.libs").getPath();
        }
    }

    /**
     * Load SDL's native library from the pygame wheel, then libmain.so (from
     * the APK) which provides SDL_main().
     */
    @Override
    public void loadLibraries() {
        File[] libs = new File(sdlLibraryDir).listFiles();
        File sdlLib = null;
        if (libs != null) {
            for (File lib : libs) {
                // auditwheel renames vendored libraries, e.g. libSDL2-18fa528c.so
                if (lib.getName().startsWith("libSDL2-") && lib.getName().endsWith(".so")) {
                    sdlLib = lib;
                }
            }
        }
        if (sdlLib == null) {
            throw new UnsatisfiedLinkError("Could not find libSDL2 in " + sdlLibraryDir);
        }
        Log.d(TAG, "Loading " + sdlLib);
        System.load(sdlLib.getPath());
        System.loadLibrary("main");
    }

    @Override
    protected String getMainSharedObject() {
        return "libmain.so";
    }

    /**
     * Run the app's main module. This is called by SDL_main(), on the SDL
     * thread; it returns when the app's main module returns.
     */
    @SuppressWarnings("unused")
    public static int runPythonApp() {
        Python py = Python.getInstance();
        String mainModule = singletonThis.getString(R.string.main_module);
        Log.d(TAG, "Running main module " + mainModule);
        try {
            py.getModule("runpy").callAttr(
                "run_module",
                mainModule,
                new Kwarg("run_name", "__main__"),
                new Kwarg("alter_sys", true)
            );
        } catch (PyException e) {
            if (e.getMessage().startsWith("SystemExit")) {
                Log.d(TAG, "App exited: " + e.getMessage());
                return 0;
            }
            Log.e(TAG, "Application quit abnormally!", e);
            return 1;
        }
        Log.d(TAG, "Main module " + mainModule + " finished");
        return 0;
    }
}

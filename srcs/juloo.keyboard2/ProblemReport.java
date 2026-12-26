package juloo.keyboard2;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Build.VERSION;
import android.provider.Settings;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/** What happened to the keyboard recently, to be sent by the user when it
    doesn't work. It stays on the device until the user shares it and never
    contains what is typed or in which app. */
public final class ProblemReport
{
  static final int MAX_EVENTS = 60;
  static final int MAX_CRASH = 6000;
  static final ArrayDeque<String> _events = new ArrayDeque<String>();
  static boolean _installed = false;

  /** Remember crashes. Can be called several times. */
  public static void install(Context ctx)
  {
    if (_installed)
      return;
    _installed = true;
    final File f = crash_file(ctx);
    final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
    Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
      public void uncaughtException(Thread t, Throwable e)
      {
        try { write(f, describe(e)); }
        catch (Throwable _e) {}
        if (prev != null)
          prev.uncaughtException(t, e);
      }
    });
  }

  public static synchronized void event(String e)
  {
    if (_events.size() >= MAX_EVENTS)
      _events.removeFirst();
    _events.addLast(time(System.currentTimeMillis()) + " " + e);
  }

  /** Keep the events after the process is stopped. */
  public static void save_events(Context ctx)
  {
    event("restarted by the user");
    try { write(crash_file(ctx), describe(null)); }
    catch (Exception _e) {}
  }

  /** The message of the exceptions isn't included, it might contain text. */
  static String describe(Throwable e)
  {
    StringBuilder b = new StringBuilder(time(System.currentTimeMillis())).append("\n");
    for (int depth = 0; e != null && depth < 5; e = e.getCause(), depth++)
    {
      b.append(depth == 0 ? "" : "Caused by ").append(e.getClass().getName()).append("\n");
      for (StackTraceElement s : e.getStackTrace())
        b.append("  ").append(s).append("\n");
    }
    synchronized (ProblemReport.class)
    {
      for (String s : _events)
        b.append(s).append("\n");
    }
    return b.length() > MAX_CRASH ? b.substring(0, MAX_CRASH) : b.toString();
  }

  public static String make(Context ctx)
  {
    StringBuilder b = new StringBuilder();
    try
    {
      b.append("App: ").append(ctx.getPackageManager()
          .getPackageInfo(ctx.getPackageName(), 0).versionName).append("\n");
      b.append("Installed: ").append(time(ctx.getPackageManager()
            .getPackageInfo(ctx.getPackageName(), 0).lastUpdateTime)).append("\n");
    }
    catch (Exception _e) {}
    b.append("Device: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL)
      .append(", Android ").append(VERSION.RELEASE).append(" (").append(Build.DISPLAY).append(")\n");
    String ime = Settings.Secure.getString(ctx.getContentResolver(),
        Settings.Secure.DEFAULT_INPUT_METHOD);
    b.append("Selected: ").append(ime != null && ime.startsWith(ctx.getPackageName() + "/")).append("\n");
    Configuration c = ctx.getResources().getConfiguration();
    b.append("Physical keyboard: ").append(c.keyboard).append("/")
      .append(c.hardKeyboardHidden).append("\n");
    b.append("Now: ").append(time(System.currentTimeMillis())).append("\n\nEvents:\n");
    synchronized (ProblemReport.class)
    {
      for (String s : _events)
        b.append(s).append("\n");
    }
    if (VERSION.SDK_INT >= 30)
      exits(ctx, b);
    String crash = read(crash_file(ctx));
    if (crash != null)
      b.append("\nLast crash or restart: ").append(crash);
    return b.toString();
  }

  /** Why the app was stopped the last times. */
  @android.annotation.TargetApi(30)
  static void exits(Context ctx, StringBuilder b)
  {
    b.append("\nStopped:\n");
    try
    {
      ActivityManager am = (ActivityManager)ctx.getSystemService(Context.ACTIVITY_SERVICE);
      boolean trace = false;
      for (ApplicationExitInfo i : am.getHistoricalProcessExitReasons(null, 0, 8))
      {
        b.append(time(i.getTimestamp())).append(" reason ").append(i.getReason())
          .append(" importance ").append(i.getImportance())
          .append(" memory ").append(i.getPss() / 1024).append("MB\n");
        if (i.getReason() == ApplicationExitInfo.REASON_ANR && !trace)
        {
          trace = true;
          main_thread(i.getTraceInputStream(), b);
        }
      }
    }
    catch (Exception _e) {}
  }

  /** The part of the trace that tells where the keyboard was stuck. */
  static void main_thread(InputStream in, StringBuilder b) throws java.io.IOException
  {
    if (in == null)
      return;
    BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
    try
    {
      String l;
      int n = -1;
      while ((l = r.readLine()) != null && n < 40)
      {
        if (n < 0 && l.startsWith("\"main\""))
          n = 0;
        else if (n >= 0 && l.trim().equals(""))
          break;
        if (n >= 0 && (n++ == 0 || l.trim().startsWith("at ") || l.trim().startsWith("- ")))
          b.append("  ").append(l.trim()).append("\n");
      }
    }
    finally { r.close(); }
  }

  /** Readable before the device is unlocked. */
  static File crash_file(Context ctx)
  {
    if (VERSION.SDK_INT >= 24)
      ctx = ctx.createDeviceProtectedStorageContext();
    return new File(ctx.getFilesDir(), "last_crash.txt");
  }

  static void write(File f, String s) throws java.io.IOException
  {
    FileOutputStream o = new FileOutputStream(f);
    try { o.write(s.getBytes("UTF-8")); }
    finally { o.close(); }
  }

  static String read(File f)
  {
    if (!f.exists())
      return null;
    try
    {
      byte[] d = new byte[(int)Math.min(f.length(), 32768)];
      FileInputStream in = new FileInputStream(f);
      int n;
      try { n = in.read(d); }
      finally { in.close(); }
      return n <= 0 ? null : new String(d, 0, n, "UTF-8");
    }
    catch (Exception _e) { return null; }
  }

  static String time(long t)
  {
    return new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(new Date(t));
  }
}

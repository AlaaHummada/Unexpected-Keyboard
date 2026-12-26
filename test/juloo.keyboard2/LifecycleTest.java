package juloo.keyboard2;

import android.view.inputmethod.EditorInfo;
import java.lang.ref.WeakReference;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import android.os.Looper;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
public class LifecycleTest
{
  void cycles() throws Exception
  {
    LauncherActivity act = Robolectric.buildActivity(LauncherActivity.class).setup().get();
    List<WeakReference<Keyboard2>> refs = new ArrayList<>();
    for (int i = 0; i < 25; i++)
    {
      org.robolectric.android.controller.ServiceController<Keyboard2> c = Robolectric.buildService(Keyboard2.class).create();
      Keyboard2 k = c.get();
      EditorInfo e = new EditorInfo(); e.packageName = "com.instagram.android"; e.inputType = 1; e.fieldId = 3;
      for (int j = 0; j < 3; j++) {
        k.onStartInput(e, j > 0); k.onStartInputView(e, j > 0);
        shadowOf(Looper.getMainLooper()).idle();
        k.onFinishInputView(true); k.onFinishInput(); }
      if (i % 2 == 0) k.onStartInputView(e, false); // Switched while it's open
      c.destroy();
      shadowOf(Looper.getMainLooper()).idle();
      // The settings are changed while there's no keyboard
      Config_change(act, i);
      refs.add(new WeakReference<>(k)); k = null; c = null;
    }
    for (int i = 0; i < 5; i++) { System.gc(); Thread.sleep(100); }
    int alive = 0; for (WeakReference<Keyboard2> r : refs) if (r.get() != null) alive++;
    System.out.println("ALIVE sdk" + android.os.Build.VERSION.SDK_INT + " " + alive + "/25");
    assertTrue("ALIVE " + alive + "/25", alive <= 2);
    String rep = ProblemReport.make(act); System.out.println("REPORT " + rep.replace("\n", " | ").substring(0, 700));
    assertTrue(rep.contains("destroy") && !rep.contains("instagram"));
    try { throw new RuntimeException("secret text", new IllegalStateException("abc")); }
    catch (RuntimeException x) { String d = ProblemReport.describe(x); assertTrue(d.contains("LifecycleTest") && d.contains("Caused by") && !d.contains("secret"));
      ProblemReport.write(ProblemReport.crash_file(act), d); assertTrue(ProblemReport.make(act).contains("Last crash")); }
    ProblemReport.save_events(act); assertTrue(ProblemReport.make(act).split("restarted by the user").length == 3);
    StringBuilder b = new StringBuilder();
    ProblemReport.main_thread(new java.io.ByteArrayInputStream("x\n\"main\" prio=5\n  | group\n  at a.b(C.java)\n  - waiting\n\n\"other\"\n  at z\n".getBytes()), b);
    assertEquals("  \"main\" prio=5\n  at a.b(C.java)\n  - waiting\n", b.toString());
    act.launch_problem(null); shadowOf(Looper.getMainLooper()).idle();
    android.app.AlertDialog dl = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog(); assertTrue(dl.isShowing());
    juloo.keyboard2.designer.DesignerUiTest.shot(act.findViewById(android.R.id.content), "l_launcher");
    juloo.keyboard2.designer.DesignerUiTest.shot(dl.getWindow().getDecorView(), "l_dialog");
    dl.getButton(-3).performClick(); shadowOf(Looper.getMainLooper()).idle();
    assertEquals(android.content.Intent.ACTION_CHOOSER, shadowOf(act).getNextStartedActivity().getAction());
  }
  static void Config_change(android.content.Context c, int i) { DirectBootAwarePreferences.get_shared_preferences(c).edit().putInt("character_size_x", i).commit(); shadowOf(Looper.getMainLooper()).idle(); }

  @Test @Config(sdk = 34, qualifiers = "w411dp-h891dp-night-xhdpi") public void sdk34() throws Exception { cycles(); }
  @Test @Config(sdk = 35, qualifiers = "w411dp-h891dp-night-xhdpi") public void sdk35() throws Exception { cycles(); }
}

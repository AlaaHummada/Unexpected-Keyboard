package juloo.keyboard2.prefs;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ListView;
import juloo.keyboard2.R;
import juloo.keyboard2.designer.DesignerUiTest;
import juloo.keyboard2.designer.LayoutDesigner;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w411dp-h891dp-night-xhdpi")
public class LayoutsPreferenceUiTest
{
  LayoutsPreference.Layout got;
  int calls = 0;

  Button button(View v, String text)
  {
    if (v instanceof Button && ((Button)v).getText().toString().contains(text)) return (Button)v;
    if (v instanceof ViewGroup)
      for (int i = 0; i < ((ViewGroup)v).getChildCount(); i++)
      { Button b = button(((ViewGroup)v).getChildAt(i), text); if (b != null) return b; }
    return null;
  }
  View latest() { shadowOf(Looper.getMainLooper()).idle(); return ShadowDialog.getLatestDialog().getWindow().getDecorView(); }

  @Test public void flows() throws Exception
  {
    Activity act = Robolectric.buildActivity(Activity.class).create().start().resume().visible().get();
    act.setTheme(R.style.appTheme);
    LayoutsPreference p = new LayoutsPreference(act, null);
    ListGroupPreference.SelectionCallback<LayoutsPreference.Layout> cb =
      new ListGroupPreference.SelectionCallback<LayoutsPreference.Layout>() {
        public void select(LayoutsPreference.Layout l) { got = l; calls++; }
        public boolean allow_remove() { return true; }
      };
    // A bundled layout: customise a copy
    p.select(cb, new LayoutsPreference.NamedLayout("latn_qwerty_en_tr"));
    DesignerUiTest.shot(latest(), "9_list");
    button(latest(), "English Turkish").performClick();
    latest();
    assertTrue(ShadowDialog.getLatestDialog() instanceof LayoutDesigner);
    java.lang.reflect.Method save = LayoutDesigner.class.getDeclaredMethod("save");
    save.setAccessible(true);
    save.invoke(ShadowDialog.getLatestDialog());
    latest();
    assertEquals(1, calls);
    LayoutsPreference.CustomLayout c = (LayoutsPreference.CustomLayout)got;
    assertEquals("English Turkish (mine)", c.parsed.name);
    // Open it again
    p.select(cb, c);
    latest();
    assertTrue(ShadowDialog.getLatestDialog() instanceof LayoutDesigner);
    ShadowDialog.getLatestDialog().dismiss();
    // New from blank
    p.select(cb, null);
    assertNull(button(latest(), "Customise"));
    button(latest(), "Design").performClick();
    DesignerUiTest.shot(latest(), "10_start_from");
    button(latest(), "Blank").performClick();
    latest();
    assertTrue(ShadowDialog.getLatestDialog() instanceof LayoutDesigner);
    ShadowDialog.getLatestDialog().dismiss();
    // Broken text layouts still open as text
    p.select(cb, LayoutsPreference.CustomLayout.parse("<keyboard><oops"));
    latest();
    assertFalse(ShadowDialog.getLatestDialog() instanceof LayoutDesigner);
    ShadowDialog.getLatestDialog().dismiss();
    // Picking from the list still works
    p.select(cb, null);
    ListView l = (ListView)((ViewGroup)button(latest(), "Design").getParent()).getChildAt(2);
    l.performItemClick(null, 0, 0);
    assertEquals(2, calls);
    assertTrue(got instanceof LayoutsPreference.SystemLayout);
  }

  @Test public void sections()
  {
    Activity act = Robolectric.buildActivity(Activity.class).create().get();
    android.content.res.Resources r = act.getResources();
    java.util.List<String> ids = LayoutsPreference.get_layout_names(r);
    LayoutListAdapter a = new LayoutListAdapter(act, ids, r.getStringArray(R.array.pref_layout_entries), r.getStringArray(R.array.pref_layout_groups), true, "phnx_phoenician");
    int titles = 0, first = -1, last = -1;
    for (int i = 0; i < a.getCount(); i++) if (a._lines.get(i).layout < 0) { titles++; if (first < 0) first = i; last = i; }
    assertEquals(9, titles);
    assertEquals(2 + 9 + 7 + 14, a.getCount()); // Two sections are open
    int n = a.getCount();
    assertNull(a.click(first)); assertEquals(n - 7, a.getCount());
    assertNull(a.click(first)); assertEquals(n, a.getCount());
    a.search("ancient orkhon"); assertEquals(2, a.getCount());
    assertEquals("orkh_old_turkic", a.click(1));
    a.search("turk"); assertTrue(a.getCount() >= 4);
    a.search("zzz"); assertEquals(0, a.getCount());
    a.search(""); assertEquals(n, a.getCount());
    a = new LayoutListAdapter(act, ids, r.getStringArray(R.array.pref_layout_entries), r.getStringArray(R.array.pref_layout_groups), false, null);
    assertEquals(9 + 7, a.getCount());
  }
}

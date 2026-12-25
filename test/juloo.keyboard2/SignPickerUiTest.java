package juloo.keyboard2;
import org.junit.Test; import org.junit.runner.RunWith;
import org.robolectric.*; import org.robolectric.annotation.GraphicsMode;
import android.os.Looper; import android.view.*; import java.util.*;
import static org.junit.Assert.*; import static org.robolectric.Shadows.shadowOf;
@RunWith(RobolectricTestRunner.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
@org.robolectric.annotation.Config(sdk = 34, qualifiers = "w411dp-h891dp-night-xhdpi")
public class SignPickerUiTest
{
  static void wait_worker() throws Exception
  {
    SignPickerView._worker.submit(new Runnable() { public void run() {} }).get();
    shadowOf(Looper.getMainLooper()).idle();
  }
  static void shot(View v, String n) throws Exception
  {
    v.measure(View.MeasureSpec.makeMeasureSpec(822, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1400, View.MeasureSpec.AT_MOST));
    v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
    v.measure(View.MeasureSpec.makeMeasureSpec(822, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1400, View.MeasureSpec.AT_MOST));
    v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
    juloo.keyboard2.designer.DesignerUiTest.shot(v, n);
  }
  static void key(SignPickerView p, String... ks) { for (String k : ks) assertTrue(k, p.handle_key(KeyValue.getKeyByName(k))); }

  @Test public void picker() throws Exception
  {
    Keyboard2 k = Robolectric.buildService(Keyboard2.class).create().get();
    shadowOf(Looper.getMainLooper()).idle();
    java.lang.reflect.Field f = Keyboard2.class.getDeclaredField("_keyboard_container_view"); f.setAccessible(true);
    ViewGroup c = (ViewGroup)f.get(k);
    java.lang.reflect.Field h = Keyboard2.class.getDeclaredField("_keyeventhandler"); h.setAccessible(true);
    KeyEventHandler handler = (KeyEventHandler)h.get(k);
    ((Keyboard2View)c.findViewById(R.id.keyboard_view)).setKeyboard(LayoutModifier.modify_layout(juloo.keyboard2.prefs.LayoutsPreference.layout_of_string(k.getResources(), "latn_qwerty_en_tr")));
    SignPickerView p = k.sign_picker();
    assertFalse(p.is_open());
    assertFalse(p.handle_key(KeyValue.getKeyByName("a")));
    // Opened with its key
    handler.key_up(KeyValue.getKeyByName("sign_picker"), Pointers.Modifiers.EMPTY);
    assertTrue(p.is_open());
    wait_worker();
    assertTrue("" + p._shown.size(), p._shown.size() > 1000);
    assertEquals(19, p._tabs.getChildCount());
    shot(c, "s_cuneiform");
    // Typing searches, through the keyboard's handler
    for (String s : new String[]{ "m", "i", "z", "u" }) handler.key_up(KeyValue.getKeyByName(s), Pointers.Modifiers.EMPTY);
    wait_worker();
    assertEquals("mizu", p._query.toString());
    assertTrue(p._shown.subList(0, 8).contains("水"));
    shot(c, "s_mizu");
    final List<String> typed = new ArrayList<String>();
    p.close();
    p.open(new SignPickerView.Callback() { public void insert_sign(String s) { typed.add(s); } });
    key(p, "k", "i", "n", "g");
    wait_worker();
    assertTrue(p._shown.contains("𒈗"));
    int pos = p._shown.indexOf("𒈗");
    p._grid.performItemClick(null, pos, pos);
    assertEquals("[𒈗]", typed.toString());
    // Backspace edits the search, then goes to the app
    key(p, "backspace", "backspace", "backspace", "backspace");
    assertFalse(p.handle_key(KeyValue.getKeyByName("backspace")));
    assertFalse(p.handle_key(KeyValue.getKeyByName("space")));
    assertFalse(p.handle_key(KeyValue.getKeyByName("enter")));
    // Two words, enter inserts the first result
    key(p, "y", "i", "n", "space", "y", "a", "n", "g");
    wait_worker();
    key(p, "enter");
    assertEquals("☯", typed.get(1));
    // Every section has signs
    key(p, "esc"); assertFalse(p.is_open());
    p.open(p._callback); wait_worker();
    StringBuilder sizes = new StringBuilder();
    for (int i = 0; i < p._tabs.getChildCount(); i++)
    {
      p._tabs.getChildAt(i).performClick(); wait_worker();
      sizes.append(p._tabs.getChildAt(i).getTag()).append(' ').append(p._shown.size()).append(", ");
      assertTrue(sizes.toString(), p._shown.size() > 0);
      if (i == 0) assertEquals("[☯, 𒈗]", p._shown.toString());
      if (i == 2 || i == 3 || i == 7 || i == 8) shot(c, "s_tab" + i);
    }
    System.out.println("SIZES " + sizes);
    new java.io.FileWriter("build/shots/sizes.txt").append(sizes).close();
    // Reopens on the last section
    p.close(); p.open(p._callback); wait_worker();
    assertEquals("Radicals", p._section);
  }
}
